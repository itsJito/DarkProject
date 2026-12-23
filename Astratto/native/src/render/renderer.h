// Astratto Engine - the renderer (2.0): the hybrid global-illumination renderer, native. Every GPU resource it uses, the
// meshing of the engine's world on the engine's workers, the voxel volume and the irradiance probes traced through it,
// the shadow cascades, the G-buffer, light culling, ambient occlusion, reflections, the lighting, the volumetric fog, the
// forward pass for glass, water, see-through models and particles, temporal anti-aliasing, bloom, exposure and tone
// mapping, and a 2D layer for interfaces.
//
// It is the Java renderer that Absentialis grew (absentialis.render.HybridRenderer and its WorldRenderer, ProbeField and
// VoxelVolume) moved across pass for pass: the same programs (the engine's shader files), the same targets, the same
// order and the same uniforms, so that the same frame description draws the same picture. What the game used to do with
// GL calls of its own, it now says in a frame's render commands.
#pragma once

#include <cstdint>
#include <limits>
#include <memory>
#include <string>
#include <unordered_map>
#include <vector>

#include "astratto/astratto.h"
#include "render/chunk_mesher.h"
#include "render/gl.h"
#include "render/math.h"

namespace astratto {

class Engine;
class VoxelWorld;

/** A compiled GLSL program with its uniform locations cached. */
class Program {
    using GLint = gl::GLint;
public:
    Program() = default;
    bool build(const gl::Api& g, const std::string& vs, const std::string& fs, std::string& error);
    bool build(const gl::Api& g, const std::string& cs, std::string& error);
    void destroy(const gl::Api& g);
    void use() const;
    GLint loc(const char* name);
    void f1(const char* n, float v) { g_->Uniform1f(loc(n), v); }
    void f2(const char* n, float a, float b) { g_->Uniform2f(loc(n), a, b); }
    void f3(const char* n, float a, float b, float c) { g_->Uniform3f(loc(n), a, b, c); }
    void f4(const char* n, float a, float b, float c, float d) { g_->Uniform4f(loc(n), a, b, c, d); }
    void i1(const char* n, int v) { g_->Uniform1i(loc(n), v); }
    void i2(const char* n, int a, int b) { g_->Uniform2i(loc(n), a, b); }
    void fv(const char* n, const float* v, int count) { g_->Uniform1fv(loc(n), count, v); }
    void iv2(const char* n, const int* v, int count) { g_->Uniform2iv(loc(n), count, v); }
    void uiv(const char* n, const uint32_t* v, int count) { g_->Uniform1uiv(loc(n), count, v); }
    void mat3(const char* n, const float* m) { g_->UniformMatrix3fv(loc(n), 1, gl::FALSE_, m); }
    void mat4(const char* n, const float* m) { g_->UniformMatrix4fv(loc(n), 1, gl::FALSE_, m); }
    void mat4v(const char* n, const float* m, int count) { g_->UniformMatrix4fv(loc(n), count, gl::FALSE_, m); }
    void tex(const char* n, int unit, gl::GLenum target, gl::GLuint t);
    gl::GLuint id() const { return id_; }

private:
    const gl::Api* g_ = nullptr;
    gl::GLuint id_ = 0;
    std::unordered_map<std::string, GLint> locs_;
};

class Renderer {
public:
    Renderer() = default;
    ~Renderer();

    /** Loads GL, compiles every program from the shader sources given by name; false with error() on failure. */
    bool create(const astratto_renderer_desc& d, const std::unordered_map<std::string, std::string>& sources);
    const char* error() const { return error_.c_str(); }
    void fail(const std::string& e) { error_ = e; }

    int32_t texture(const astratto_texture_desc& d, uint32_t* out);
    int32_t textureUpdate(uint32_t id, const uint8_t* pixels, uint64_t bytes);
    int32_t mesh(const float* vertices, uint32_t count, uint32_t* out);
    int32_t surface(const astratto_surface_desc& d, uint32_t* out);
    int32_t release(uint32_t kind, uint32_t id);
    int32_t worldLook(const astratto_world_look& look);
    int32_t frame(Engine* engine, astratto_render_io& io);
    int32_t readPixels(uint32_t x, uint32_t y, uint32_t w, uint32_t h, uint8_t* out);
    // ---- 2.1: layers (layers.cpp)
    int32_t layerMesh(uint32_t kind, const float* vertices, uint32_t count, uint32_t* out);
    int32_t instances(uint32_t mesh, const float* data, uint32_t count, uint32_t flags);

private:
    struct LayerMesh { uint32_t kind = 0; gl::GLuint vao = 0, vbo = 0, ibo = 0; uint32_t verts = 0, instances = 0, cap = 0, flags = 0; float minX = 0, minZ = 0, maxX = 0, maxZ = 0; };
    void freeLayer(LayerMesh& m);
    struct Surface {
        LayerMesh gpu;
        float minY, maxY;
    };
    std::unordered_map<uint32_t, Surface> surfaces_;
    astratto_rcmd_surfaces fields_{};
    // Regional atmosphere is transient. Only the noise and uploaded field textures survive a frame.
    astratto_rcmd_climate climate_{};
    Program climateFog_, cloudNoiseCs_, cloudShadowCs_;
    gl::GLuint climateMap_ = 0, climateTerrain_ = 0, climateRoof_ = 0, cloudNoise_ = 0, cloudShadow_ = 0;
    uint32_t climateWidth_ = 0, climateDepth_ = 0, roofSpan_ = 0;
    std::vector<uint8_t> climatePixels_, climateRoofPixels_;
    bool readClimate(const uint8_t* data, uint32_t bytes);
    bool climatePrograms();
    void climateUniforms(Program& p);
    void climateShadows();
    void drawClimate();
    std::vector<const Surface*> solidSurfaces_, waterSurfaces_;
    Program surfaceG_, surfaceS_, surfaceWater_;
    bool surfacePrograms();
    bool readSurfaces(const uint8_t* data, uint32_t bytes);
    void drawSurfaces(Program& p, const Mat4& transform, const Frustum& fr, bool shadow, bool water);
    void foliageUniforms(Program& s, const float* pv);
    int drawLayer(uint32_t kind, bool shadowOnly);
    void layersShadow(int cascade);
    void layersGBuffer();
    Program folG_, folS_, propG_, propS_, decal_;
    std::unordered_map<uint32_t, LayerMesh> layerMeshes_;
    bool doFoliage_ = false, doProps_ = false, doDecals_ = false;
    astratto_rcmd_foliage foliage_{};
    astratto_rcmd_lens lens_cfg_{{0, 0}, 0.5f, 0.0f, 6.0f, 12.0f};
    std::vector<float> smoke_;           // 2.4: this frame's smoke volumes, 12 floats each
    astratto_rcmd_props props_{};
    astratto_rcmd_decals decals_{};
    std::vector<float> decalVerts_;
    gl::GLuint decalVao_ = 0, decalVbo_ = 0;
    size_t decalCap_ = 0;
    uint32_t decalQuads_ = 0;

    // ---- scalable settings (the four presets of HybridRenderer.preset)
    struct Quality {
        int shadowRes = 2048, cascades = 4, shadowedLights = 2, probeBudget = 8, probeRays = 32, volumetricSteps = 14, maxLights = 128;
        bool gtao = true, ssr = true, volumetrics = true, taa = true, bloom = true, motionBlur = false, dof = false;
        float renderScale = 1, shadowDistance = 150;
        int fogDiv = 2;                         // 2.5: the haze is marched at 1/fogDiv of the render resolution
    } q_;
    int presetLevel_ = -1;
    // GPU timing: a timestamp after each pass, in a ring of frames read a few frames late (never waited for)
    static constexpr int TIMER_FRAMES = 4, TIMER_STAMPS = ASTRATTO_GPU_PASSES + 1;
    gl::GLuint timerQ_[TIMER_FRAMES][TIMER_STAMPS] = {};
    bool timerUsed_[TIMER_FRAMES][TIMER_STAMPS] = {};
    bool timersMade_ = false;
    float gpuMs_ = 0, passGpuMs_[ASTRATTO_GPU_PASSES] = {};
    void stamp(int i);
    // frame pacing: at most MAX_FRAMES_AHEAD frames queued on the GPU (a deep driver queue stalls the swap later)
    static constexpr int MAX_FRAMES_AHEAD = 3;
    gl::GLsync fences_[MAX_FRAMES_AHEAD + 1] = {};
    void readTimers();
    void preset(int level);

    // ---- one frame's description, as the commands gave it
    struct Env {
        float sun[3] = {0.3f, 0.8f, 0.4f}, daylight = 1, time = 0, rain = 0, wet = -1, snow = 0, overcast = -1, lightning = 0;
        float fog[3] = {0.6f, 0.62f, 0.64f}, fogDensity = 1.0f / 200, wallStart = 1e9f, wallEnd = 2e9f, skyHorizon = 0, skyZenith = 0;
        float tint[3] = {1, 1, 1}, ambientFloor = 0.0035f, fogOrigin[3] = {std::numeric_limits<float>::quiet_NaN(), 0, 0}, bloom = 0.05f, edge[4] = {0, 0, 0, 0}, edgeBand = 0;
    };
    struct Camera {
        Mat4 view, proj, vmProj;
        float x = 0, y = 0, z = 0, fx = 0, fy = 0, fz = -1, fovY = 1.2f, aspect = 1.6f, nearP = 0.05f, farP = 900, viewDistance = 260, dt = 1.0f / 60;
        bool reset = false, prepare = false;
    };
    struct Model { uint32_t mesh; uint32_t flags; float m[16]; float par[8]; };
    struct Portrait { float x, y, w, h; std::vector<astratto_portrait_part> parts; };
    struct Quads { uint32_t texture = 0; int portrait = -1; int target = -1; float clear[4] = {0, 0, 0, 0}; std::vector<float> v; };
    struct Grading { float death = 0, hurt = 0, infection = 0, flash = 0, bile = 0; };
    /** API 2.9: the ambient cube and grade an environment preset sets (kept until sent again). */
    struct Atmos { float cube[18] = {}; float exposure = 1, saturation = 1, contrast = 1, tint[3] = {1, 1, 1}; };
    struct ModelMesh { gl::GLuint vao = 0, vbo = 0; uint32_t count = 0; bool translucent = false; float center[3] = {}, extent[3] = {}; };
    struct Texture { gl::GLuint id = 0; gl::GLenum target = 0; uint32_t layers = 1, width = 0, height = 0; gl::GLuint fbo = 0, depth = 0; };

    bool parse(const uint8_t* cmds, uint32_t bytes);
    void bindWorld(Engine* e, astratto_handle h);
    /** Builds again the programs that depend on the world's size and street level. */
    bool buildPrograms(int sx, int sy, int sz);

    // ---- resources
    gl::GLuint tex2D(gl::GLenum format, int w, int h, gl::GLenum filter, int levels);
    gl::GLuint fbo(gl::GLuint color, gl::GLuint depth);
    void resize(int w, int h);
    void disposeTargets();
    void ensureShadowMaps();

    // ---- the world on the GPU
    void meshColumns(Engine* e, VoxelWorld& w, int budget);
    void uploadColumn(int col, const std::vector<uint8_t>& data, bool opaquePass);
    int drawOpaque(Program& p, const Frustum& fr, float cx, float cz, float maxDist, bool nearFirst);
    void drawTranslucent(Program& p, const Frustum& fr, float cx, float cz, float maxDist);
    void voxelSync(VoxelWorld& w, int maxColumns);
    void buildPalette();
    void probesUpdate(int budget, int rays, float camX, float camZ);
    void probesInvalidate(int cx, int cz, bool spread);
    float probesSettledNear(float x, float z, float radius) const;

    // ---- passes
    void environment();
    void skyUniforms(Program& s);
    void probeUniforms(Program& s, int unit);
    void bankUniforms(Program& s);
    void shadowPass(VoxelWorld* w);
    void gbufferPass(VoxelWorld* w);
    void drawModels(Program& s, bool viewmodel, VoxelWorld* w);
    void cullLights();
    void aoPass();
    void ssrPass();
    void lightingPass();
    void fogPass();
    void forwardPass(VoxelWorld* w);
    void resolve(int windowW, int windowH);
    void quadsPass(int windowW, int windowH);
    void portraitPass(const Portrait& portrait, int surfaceH);
    bool visibleModel(const Model& model, const Frustum& frustum) const;
    void fullscreen();

    gl::Api g_;
    std::string error_;
    std::unordered_map<std::string, std::string> sources_;

    // programs
    Program leafBake_, chemistryParticles_, waterWaves_;
    gl::GLuint leafTex_ = 0;                // 2.5: the baked leaf cards (64 x 64 x 16, RG: cut, midrib)
    void bakeLeaves();
    Program gWorld_, gModel_, sWorld_, sModel_, lighting_, cull_, gtao_, aoBlur_, ssr_, vol_, fogApply_, fWorld_, fModel_, particle_, taa_,
            bloomDown_, bloomUp_, lum_, exposure_, tonemap_, copy_, ui_, portrait_, probeCs_, lens_, rain_, focus_, precip_;
    // (0.3.8) the rain: the height of the highest solid thing in each column of the world (R16F, x by z), kept with the
    // voxel volume; the rain is drawn only above it
    gl::GLuint roofTex_ = 0;
    std::vector<float> roofCol_;
    void rainPass();
    /** (2.13) This frame's precipitation layers (20 floats each), its wind and clock, drawn after the temporal pass. */
    void precipPass();
    std::vector<float> precipLayers_;
    float precipWind_[2] = {0, 0}, precipTime_ = 0, precipLight_ = 1;

    // targets
    int rw_ = 0, rh_ = 0, winW_ = 0, winH_ = 0;
    float appliedScale_ = 0;
    gl::GLuint gFbo_ = 0, gAlbedo_ = 0, gNormal_ = 0, gMat_ = 0, gDepth_ = 0;
    gl::GLuint hdrAFbo_ = 0, hdrA_ = 0, hdrBFbo_ = 0, hdrBColorFbo_ = 0, hdrB_ = 0;
    gl::GLuint hist_[2] = {}, histFbo_[2] = {};
    // 2.5: the output resolution (the window's) the history, lens, bloom and tone map work at - above the render
    // resolution when upscaling - and this frame's jitter in render texels
    int ow_ = 0, oh_ = 0, fogW_ = 0, fogH_ = 0, appliedFogDiv_ = 0;
    gl::GLuint lensTex_ = 0, lensFbo_ = 0;
    float jitter_[2] = {0, 0};
    // (game 0.5.0) the sun's direction the shadow maps are drawn from, moved on only in steps (SUN_STEP_COS: 0.05 deg)
    float heldSun_[3] = {0, 0, 0};
    static constexpr float SUN_STEP_COS = 0.99999962f;
    int histIdx_ = 0;
    gl::GLuint aoRawFbo_ = 0, aoRaw_ = 0, aoFbo_ = 0, ao_ = 0, ssrFbo_ = 0, ssrTex_ = 0, fogFbo_ = 0, fogTex_ = 0;
    static constexpr int BLOOM_LEVELS = 6;
    gl::GLuint bloomTex_[BLOOM_LEVELS] = {}, bloomFbo_[BLOOM_LEVELS] = {};
    int bloomW_[BLOOM_LEVELS] = {}, bloomH_[BLOOM_LEVELS] = {};
    gl::GLuint lumTex_ = 0, lumFbo_ = 0, expoTex_[2] = {}, expoFbo_[2] = {};
    int expoIdx_ = 0;
    // (0.4.0) the depth of field's autofocus: the distance focused at, eased frame to frame (focus.frag)
    gl::GLuint focusTex_[2] = {}, focusFbo_[2] = {};
    int focusIdx_ = 0;
    gl::GLuint shadowTex_ = 0, shadowFbo_[4] = {};
    int shadowRes_ = 0, shadowLayers_ = 0, cascadeAge_ = -1;
    // (game 0.4.4, gamefixes: shadows wrong once the sun or a light left the view) where each cascade was last drawn round,
    // its radius, and the sun's direction then: a far cascade is redrawn as soon as the view has moved out from under it
    float cascadeAt_[4][4] = {}, cascadeSun_[3] = {};
    gl::GLuint layerMat_ = 0, fsVao_ = 0, lightBuf_ = 0, tileBuf_ = 0, white_ = 0;
    int tilesX_ = 0, tilesY_ = 0;
    static constexpr int TILE = 16, MAX_LIGHTS = 256, MAX_BODIES = 24;
    /** 2.1: how many lights a frame may submit; the budget (MAX_LIGHTS, the quality's maxLights) keeps the ones that matter most. */
    static constexpr int MAX_LIGHT_CANDIDATES = 4096;
    /** 2.1: lights submitted this frame, lights left after the frustum, lights kept by the budget (for the stats). */
    int lightsSubmitted_ = 0, lightsVisible_ = 0;
    void budgetLights();

    // the frame
    Camera cam_;
    Env env_;
    Grading grading_;
    Atmos atmos_;
    std::vector<float> lights_;          // 12 floats a light
    int lightCount_ = 0;
    float bodies_[MAX_BODIES * 5] = {};
    int bodyCount_ = 0;
    std::vector<Model> models_;
    std::vector<float> emitters_;
    gl::GLuint chemistryVao_ = 0, chemistryVbo_ = 0, chemistryState_ = 0, chemistrySources_ = 0;
    bool chemistryAlive_ = false;
    float chemistryQuiet_ = 99;
    void advanceChemicalParticles();
    void advanceWater(VoxelWorld*);
    gl::GLuint water_[2] = {}, waterMask_ = 0;
    int waterIndex_ = 0;
    bool hasWater_ = false;
    float waterAccumulator_ = 0, waterClock_ = 0;
    /** The wave grid's corner (world x, z) and cell size: it follows the camera (advanceWater). */
    float waterOrigin_[2] = {0, 0};
    bool waterPlaced_ = false;
    static constexpr float WATER_CELL = 0.2f;
    float cloudClock_ = -1, cloudX_ = 0, cloudZ_ = 0;
    std::vector<uint32_t> waterVersions_;
    std::vector<float> waterMaskData_;
    int waterCells_ = 0;
    std::vector<float> ripples_;
    /** 2.12: the water's motion round the eye (RGBA8, astratto_rcmd_water_field), its corner, cell and size (0 until one is sent). */
    gl::GLuint flowField_ = 0;
    float flowGrid_[4] = {0, 0, 1, 0};
    bool waterDye_ = false;
    std::vector<float> particles_;       // 12 floats a particle
    std::vector<Quads> quads_;
    std::vector<Portrait> portraits_;
    astratto_handle worldHandle_ = ASTRATTO_NO_HANDLE, pendingWorld_ = ASTRATTO_NO_HANDLE;
    uint32_t meshFlags_ = 0;
    bool hasCamera_ = false, hasClear_ = false;
    float clear_[4] = {0, 0, 0, 1};

    // matrices
    Mat4 projJ_, pv_, pvJ_, invPV_, invPVJ_, invProj_, invView_, prevPV_, vmPV_;
    Mat4 shadowVP_[4];
    float shadowVPFlat_[64] = {}, splits_[4] = {}, cascadeTexel_[4] = {}, cascadeDepth_[4] = {1, 1, 1, 1};
    gl::GLuint rawShadowSampler_ = 0;          // 2.4: the shadow maps read as depths (the soft shadows' blocker search)
    Frustum frustum_;
    uint64_t frameNo_ = 0;
    bool historyValid_ = false;
    float sunDir_[3] = {}, moonDir_[3] = {0, 1, 0}, sunCol_[3] = {}, zenith_[3] = {}, horizon_[3] = {}, fogCol_[3] = {}, ambient_[3] = {};
    // 2.15: the caller's sky look (sRGB in, linear once applied); weight 0 = the built-in sky
    struct SkyLook { float zenith[3] = {}, horizon[3] = {}, sun[3] = {1, 1, 1}, cloudLit[3] = {1, 1, 1}, cloudDark[3] = {0.5f, 0.5f, 0.5f}, weight = 0, sunStrength = 1;
        float sea = 0, seaLevel = 0, land[4] = {}, seaShallow[3] = {}, seaDeep[3] = {}; } look_;
    float cloudLit_[3] = {}, cloudDark_[3] = {};
    int lastSunBucket_ = INT32_MIN;

    // resources the caller made
    std::unordered_map<uint32_t, Texture> textures_;
    std::unordered_map<uint32_t, ModelMesh> meshes_;
    uint32_t nextTexture_ = 1, nextMesh_ = 1;
    std::vector<std::pair<uint64_t, ModelMesh>> graveyard_;     // released meshes, deleted a few frames later
    gl::GLuint particleVao_ = 0, particleVbo_ = 0, quadVao_ = 0, quadVbo_ = 0, quadEbo_ = 0;
    size_t particleCap_ = 0, quadCap_ = 0;

    // what the world looks like
    bool hasLook_ = false;
    uint32_t atlasTex_ = 0, noiseTex_ = 0, layers_ = 0;
    std::vector<astratto_render_block> lookBlocks_;
    std::vector<astratto_shape_def> lookShapes_;
    std::vector<int8_t> lookBoxes_;
    astratto_render_table lookTable_{};
    std::vector<float> palette_;           // 256 * 8
    float groundY_ = 24;
    std::vector<std::unique_ptr<ChunkMesher>> meshers_;

    // the world on the GPU
    VoxelWorld* world_ = nullptr;
    int sizeX_ = 0, sizeY_ = 0, sizeZ_ = 0, CX_ = 0, CZ_ = 0;
    std::vector<gl::GLuint> vaoO_, vboO_, vaoT_, vboT_;
    std::vector<int> quadsO_, quadsT_;
    std::vector<int> pending_;             // columns waiting to be meshed
    std::vector<uint8_t> queued_;
    std::vector<int> voxelDirty_;
    std::vector<uint8_t> voxelQueued_;
    gl::GLuint ebo_ = 0;
    static constexpr int MAX_QUADS = 1 << 20;
    gl::GLuint voxTex_ = 0, paletteTex_ = 0;
    uint32_t opaqueMask_[8] = {}, particleCollision_[8] = {};
    /* 2.8: per block id, its ground rank (four to a word) and its top's texture layer and variants (two to a word:
     * layer in the low 14 bits, variants - 1 above), for the ground blend at cell edges in the world G-buffer pass */
    uint32_t groundRank_[64] = {}, groundLayer_[128] = {};
    bool voxFilled_ = false;
    std::vector<uint8_t> column_;
    std::vector<uint64_t> order_;
    struct ColumnOut { std::vector<uint8_t> o, t; bool ok = false; };
    std::vector<ColumnOut> meshed_;
    uint32_t columnsMeshed_ = 0, columnsDrawn_ = 0, quadsDrawn_ = 0, modelsDrawn_ = 0;
    // probes
    int PX_ = 0, PY_ = 0, PZ_ = 0;
    static constexpr int SPACING = 4, MAX_BATCH = 48, SETTLED = 6;
    gl::GLuint probeR_ = 0, probeG_ = 0, probeB_ = 0, probeVis_ = 0, probeMeta_ = 0;
    std::vector<int> passes_, signature_;
    std::vector<int64_t> lastFrame_;
    std::vector<uint8_t> everLit_;
    std::vector<float> score_;
    int currentSignature_ = 1;
    int64_t probeFrame_ = 0;
    int batch_[MAX_BATCH * 2] = {};
    float blend_[MAX_BATCH] = {};
    float rot_[9] = {};
    uint64_t rng_ = 7;
    int probesUpdated_ = 0, probesUnsettled_ = 0;
    void freeWorld();

    // ---- 2.16: the FFT ocean (ocean.cpp)
    bool oceanCreate();
    void oceanSimulate();
    void oceanReflection(VoxelWorld* w);
    void oceanDraw();
    void oceanUniforms(Program& s);
    Program oceanSpec_, oceanEvolve_, oceanFft_, oceanAssemble_, oceanWake_, ocean_, oceanRefl_;
    astratto_rcmd_ocean oceanCfg_{};
    bool hasOcean_ = false, oceanReady_ = false;
    float specKey_[6] = {-1, -1, -1, -1, -1, -1};
    gl::GLuint h0_ = 0, fftA_ = 0, fftB_ = 0, disp_ = 0, deriv_ = 0, wake_[2] = {}, reflTex_ = 0, reflDepth_ = 0, reflFbo_ = 0;
    gl::GLuint oceanVao_ = 0, oceanVbo_ = 0, oceanIbo_ = 0;
    int oceanIndices_ = 0, wakeIdx_ = 0, reflW_ = 0, reflH_ = 0;
    float oceanTime_ = 0, wakeOrigin_[2] = {0, 0}, wakeKernel_[49] = {};
    bool wakePlaced_ = false, reflValid_ = false;
    static constexpr int OCEAN_N = 256, WAKE_N = 256;
    static constexpr float WAKE_CELL = 0.5f;
};

}  // namespace astratto
