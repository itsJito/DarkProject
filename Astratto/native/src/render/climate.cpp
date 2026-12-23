// Optional world-coordinate atmosphere for a client supplying regional climate and terrain fields.
#include "render/renderer.h"
#include <cmath>
#include <cstring>

namespace astratto {
using namespace gl;

namespace {
constexpr int NOISE = 96;
constexpr int SHADOW_W = 192, SHADOW_H = 168;
constexpr GLenum UPDATE_BARRIER = 0x00000100; // GL_TEXTURE_UPDATE_BARRIER_BIT
}

bool Renderer::climatePrograms() {
    if (cloudNoise_) return true;
    auto sources = [&](const char* name) -> const std::string& {
        static const std::string missing;
        auto it = sources_.find(name);
        return it == sources_.end() ? missing : it->second;
    };
    // The Java bridge resolves shader includes before handing over the program sources.
    if (!cloudNoiseCs_.id() && !cloudNoiseCs_.build(g_, sources("cloud_noise.comp"), error_)) {
        error_ = "cloud_noise.comp: " + error_; return false;
    }
    if (!cloudShadowCs_.id() && !cloudShadowCs_.build(g_, sources("cloud_shadow.comp"), error_)) {
        error_ = "cloud_shadow.comp: " + error_; return false;
    }
    if (!climateFog_.id() && !climateFog_.build(g_, sources("fullscreen.vert"), sources("regional_fog.frag"), error_)) {
        error_ = "regional_fog.frag: " + error_; return false;
    }
    g_.GenTextures(1, &cloudNoise_);
    g_.BindTexture(TEXTURE_3D, cloudNoise_);
    g_.TexStorage3D(TEXTURE_3D, 7, RGBA8, NOISE, NOISE, NOISE);
    g_.TexParameteri(TEXTURE_3D, TEXTURE_MIN_FILTER, static_cast<GLint>(LINEAR_MIPMAP_LINEAR));
    g_.TexParameteri(TEXTURE_3D, TEXTURE_MAG_FILTER, static_cast<GLint>(LINEAR));
    for (auto axis : {TEXTURE_WRAP_S, TEXTURE_WRAP_T, TEXTURE_WRAP_R})
        g_.TexParameteri(TEXTURE_3D, axis, static_cast<GLint>(REPEAT));
    cloudNoiseCs_.use();
    g_.BindImageTexture(0, cloudNoise_, 0, TRUE_, 0, WRITE_ONLY, RGBA8);
    g_.DispatchCompute(NOISE/4, NOISE/4, NOISE/4);
    g_.MemoryBarrier(TEXTURE_FETCH_BARRIER_BIT | SHADER_IMAGE_ACCESS_BARRIER_BIT | UPDATE_BARRIER);
    g_.GenerateMipmap(TEXTURE_3D);
    cloudShadow_ = tex2D(RGBA8, SHADOW_W, SHADOW_H, LINEAR, 1);
    return true;
}

bool Renderer::readClimate(const uint8_t* data, uint32_t bytes) {
    static_assert(sizeof(astratto_rcmd_climate)==72, "climate command layout");
    if (climate_.width || bytes < sizeof climate_) { error_ = "short or repeated climate record"; return false; }
    std::memcpy(&climate_, data, sizeof climate_);
    const auto& c = climate_;
    if (!c.width || c.width>512 || !c.depth || c.depth>512 || c.roof_size>256 ||
        c.reserved || c.field[2]<=0 || c.field[3]<=0 || c.peak<=0 || c.rainbow<0 || c.rainbow>1 ||
        (c.roof_size && c.roof[2]<=0) || (!c.roof_size && c.roof[2]!=0) ||
        !std::isfinite(c.field[0]+c.field[1]+c.field[2]+c.field[3]+c.drift_x+c.drift_z+c.peak+c.rainbow+
                       c.roof[0]+c.roof[1]+c.roof[2])) { error_ = "invalid climate domain"; return false; }
    const size_t plane = static_cast<size_t>(c.width)*c.depth*4;
    const size_t roof = static_cast<size_t>(c.roof_size)*c.roof_size*sizeof(float);
    if (bytes != sizeof c + 2*plane + roof) { error_ = "invalid climate size"; return false; }
    const uint8_t* maps = data+sizeof c;
    const uint8_t* heights = maps+2*plane;
    if (!climatePrograms()) return false;
    if (c.width!=climateWidth_ || c.depth!=climateDepth_) {
        if (climateMap_) g_.DeleteTextures(1,&climateMap_);
        if (climateTerrain_) g_.DeleteTextures(1,&climateTerrain_);
        climateWidth_=c.width; climateDepth_=c.depth;
        climateMap_=tex2D(RGBA8,static_cast<int>(c.width),static_cast<int>(c.depth),LINEAR,1);
        climateTerrain_=tex2D(RGBA8,static_cast<int>(c.width),static_cast<int>(c.depth),LINEAR,1);
        climatePixels_.clear();
    }
    if (climatePixels_.empty() || std::memcmp(climatePixels_.data(),maps,plane*2)!=0) {
        climatePixels_.assign(maps,heights);
        for (int i=0;i<2;i++) {
            g_.BindTexture(TEXTURE_2D,i==0 ? climateMap_ : climateTerrain_);
            g_.TexSubImage2D(TEXTURE_2D,0,0,0,static_cast<GLsizei>(c.width),static_cast<GLsizei>(c.depth),
                             RGBA,UNSIGNED_BYTE,maps+i*plane);
        }
    }
    if (roof && (roofSpan_!=c.roof_size || std::memcmp(climateRoofPixels_.data(),heights,roof)!=0)) {
        for (size_t i=0;i<roof;i+=sizeof(float)) {
            float v;
            std::memcpy(&v,heights+i,sizeof v);
            if (!std::isfinite(v)) { error_="invalid precipitation height"; return false; }
        }
        const int n=static_cast<int>(c.roof_size);
        if (roofSpan_!=c.roof_size) {
            if (climateRoof_) g_.DeleteTextures(1,&climateRoof_);
            climateRoof_=tex2D(R32F,n,n,LINEAR,1);
            roofSpan_=c.roof_size;
        }
        climateRoofPixels_.assign(heights,heights+roof);
        g_.BindTexture(TEXTURE_2D,climateRoof_);
        g_.TexSubImage2D(TEXTURE_2D,0,0,0,n,n,RED,FLOAT,heights);
    }
    return true;
}

void Renderer::climateUniforms(Program& p) {
    const auto& c=climate_;
    p.i1("uClimateOn",c.width ? 1 : 0);
    p.i1("uVolumeOn",c.width && q_.volumetrics ? 1 : 0);
    if (!c.width) return;
    p.f4("uClimateField",c.field[0],c.field[1],c.field[2],c.field[3]);
    p.f2("uClimateDrift",c.drift_x,c.drift_z);
    p.f1("uClimatePeak",c.peak);
    p.f1("uRainbow",c.rainbow);
    if (p.loc("uCanopyWind")>=0)
        p.f4("uCanopyWind",foliage_.wind_x,foliage_.wind_z,foliage_.time,foliage_.gust);
    // The legacy world and model forward programs own their scene colour, depth and probe units.
    if (&p==&fWorld_ || &p==&fModel_) return;
    if (p.loc("uClimateMap")>=0) p.tex("uClimateMap",6,TEXTURE_2D,climateMap_);
    if (p.loc("uClimateTerrain")>=0) p.tex("uClimateTerrain",7,TEXTURE_2D,climateTerrain_);
    if (p.loc("uCloudNoise")>=0) p.tex("uCloudNoise",8,TEXTURE_3D,cloudNoise_);
    if (p.loc("uCloudShadow")>=0) p.tex("uCloudShadow",14,TEXTURE_2D,cloudShadow_);
    if (p.loc("uClimateFog")>=0) p.tex("uClimateFog",5,TEXTURE_2D,fogTex_);
}

void Renderer::climateShadows() {
    auto& s=cloudShadowCs_;
    s.use();
    climateUniforms(s);
    s.f3("uSunDir",sunDir_[0],sunDir_[1],sunDir_[2]);
    s.i1("uLayerCount",presetLevel_<=1 ? 12 : 20);
    g_.BindImageTexture(0,cloudShadow_,0,FALSE_,0,WRITE_ONLY,RGBA8);
    g_.DispatchCompute(SHADOW_W/8,SHADOW_H/8,1);
    g_.MemoryBarrier(SHADER_IMAGE_ACCESS_BARRIER_BIT | TEXTURE_FETCH_BARRIER_BIT);
}

void Renderer::drawClimate() {
    g_.BindFramebuffer(FRAMEBUFFER,fogFbo_);
    g_.Viewport(0,0,fogW_,fogH_);
    auto& p=climateFog_;
    p.use();
    skyUniforms(p);
    p.tex("uDepth",0,TEXTURE_2D,gDepth_);
    p.mat4("uInvPV",invPVJ_.m);
    p.f3("uCam",cam_.x,cam_.y,cam_.z);
    p.f1("uFrame",q_.taa ? static_cast<float>(frameNo_&15) : 0.0f);
    p.i1("uTier",presetLevel_);
    fullscreen();
}
} // namespace astratto
