// Astratto Engine - the FFT ocean (2.16). Three cascades of a JONSWAP spectrum, transformed on the GPU every frame (choppy
// displacement, slopes, folding foam); a dispersive wake grid (iWave) that hulls drive; a ring mesh round the eye; and
// reflections from the screen, a low-resolution mirror of the near scenery, and the sky.
#include "render/renderer.h"

#include <algorithm>
#include <cmath>
#include <vector>

#include "world/voxel_world.h"

namespace astratto {

using namespace gl;

namespace {
float bessel0(double x) {
    // J0 by its series near 0 and the asymptotic form past it
    if (std::abs(x) < 8.0) {
        double sum = 1, term = 1, q = x * x / 4;
        for (int k = 1; k < 40; k++) { term *= -q / (static_cast<double>(k) * k); sum += term; }
        return static_cast<float>(sum);
    }
    const double ax = std::abs(x), z = 8.0 / ax, y = z * z, xx = ax - 0.785398164;
    const double p = 1.0 + y * (-0.1098628627e-2 + y * (0.2734510407e-4 + y * (-0.2073370639e-5 + y * 0.2093887211e-6)));
    const double q = -0.1562499995e-1 + y * (0.1430488765e-3 + y * (-0.6911147651e-5 + y * (0.7621095161e-6 - y * 0.934935152e-7)));
    return static_cast<float>(std::sqrt(0.636619772 / ax) * (std::cos(xx) * p - z * std::sin(xx) * q));
}
GLuint arrayTex(const Api& g, GLenum fmt, int n, int layers, int levels, bool repeat) {
    GLuint t = 0;
    g.GenTextures(1, &t);
    g.BindTexture(TEXTURE_2D_ARRAY, t);
    g.TexStorage3D(TEXTURE_2D_ARRAY, levels, fmt, n, n, layers);
    g.TexParameteri(TEXTURE_2D_ARRAY, TEXTURE_MIN_FILTER, static_cast<GLint>(levels > 1 ? LINEAR_MIPMAP_LINEAR : LINEAR));
    g.TexParameteri(TEXTURE_2D_ARRAY, TEXTURE_MAG_FILTER, static_cast<GLint>(LINEAR));
    g.TexParameteri(TEXTURE_2D_ARRAY, TEXTURE_WRAP_S, static_cast<GLint>(repeat ? REPEAT : CLAMP_TO_EDGE));
    g.TexParameteri(TEXTURE_2D_ARRAY, TEXTURE_WRAP_T, static_cast<GLint>(repeat ? REPEAT : CLAMP_TO_EDGE));
    if (levels > 1) g.TexParameterf(TEXTURE_2D_ARRAY, TEXTURE_MAX_ANISOTROPY, 8.0f);
    return t;
}
constexpr float CASCADE_L[3] = {487.0f, 89.0f, 13.3f};
constexpr float CASCADE_FAR[3] = {6000.0f, 700.0f, 90.0f};
}  // namespace

bool Renderer::oceanCreate() {
    if (!oceanSpec_.id() || !oceanFft_.id() || !ocean_.id()) return false;
    h0_ = arrayTex(g_, RGBA32F, OCEAN_N, 3, 1, true);
    fftA_ = arrayTex(g_, RGBA32F, OCEAN_N, 3, 1, true);
    fftB_ = arrayTex(g_, RGBA32F, OCEAN_N, 3, 1, true);
    disp_ = arrayTex(g_, RGBA16F, OCEAN_N, 3, 9, true);
    deriv_ = arrayTex(g_, RGBA16F, OCEAN_N, 3, 9, true);
    for (GLuint t : {disp_, deriv_}) g_.ClearTexImage(t, 0, RGBA, FLOAT, nullptr);
    for (int i = 0; i < 2; i++) { wake_[i] = tex2D(RGBA32F, WAKE_N, WAKE_N, LINEAR, 1); g_.ClearTexImage(wake_[i], 0, RGBA, FLOAT, nullptr); }
    // the iWave kernel: G(r) = sum q^2 e^(-q^2) J0(q r), normalised by G(0)
    {
        double g0 = 0;
        const double dq = 0.001;
        for (int n = 1; n <= 10000; n++) { const double q = n * dq; g0 += q * q * std::exp(-q * q) * dq; }
        for (int j = 0; j < 7; j++) for (int i = 0; i < 7; i++) {
            const double r = std::sqrt(static_cast<double>(i * i + j * j));
            double s = 0;
            if (r <= 6.5) for (int n = 1; n <= 10000; n++) { const double q = n * dq; s += q * q * std::exp(-q * q) * bessel0(q * r) * dq; }
            wakeKernel_[j * 7 + i] = static_cast<float>(s / g0);
        }
    }
    // the mesh: 320 rings of 256, each ring's spacing grown with its radius, out to the far plane's reach
    {
        const int SEG = 256, RINGS = 340;
        std::vector<float> v;
        v.reserve((RINGS + 1) * SEG * 2 + 2);
        v.push_back(0); v.push_back(0);
        const float grow = 1.0f + 6.2831853f / SEG;
        float r = 0.35f;
        for (int k = 0; k < RINGS; k++) {
            for (int s = 0; s < SEG; s++) { const float a = 6.2831853f * (s + (k & 1) * 0.5f) / SEG; v.push_back(std::cos(a) * r); v.push_back(std::sin(a) * r); }
            r *= grow;
        }
        // far rings first: drawn without depth writes (it reads the scene's depth), so the near crests land on top
        std::vector<uint32_t> idx;
        for (int k = RINGS - 2; k >= 0; k--) for (int s = 0; s < SEG; s++) {
            const uint32_t a = 1 + k * SEG + s, b = 1 + k * SEG + (s + 1) % SEG, c = 1 + (k + 1) * SEG + s, d = 1 + (k + 1) * SEG + (s + 1) % SEG;
            idx.insert(idx.end(), {a, c, b, b, c, d});
        }
        for (int s = 0; s < SEG; s++) { idx.push_back(0); idx.push_back(1 + s); idx.push_back(1 + (s + 1) % SEG); }
        oceanIndices_ = static_cast<int>(idx.size());
        g_.GenVertexArrays(1, &oceanVao_); g_.GenBuffers(1, &oceanVbo_); g_.GenBuffers(1, &oceanIbo_);
        g_.BindVertexArray(oceanVao_);
        g_.BindBuffer(ARRAY_BUFFER, oceanVbo_);
        g_.BufferData(ARRAY_BUFFER, static_cast<GLsizeiptr>(v.size() * 4), v.data(), STATIC_DRAW);
        g_.VertexAttribPointer(0, 2, FLOAT, FALSE_, 8, nullptr);
        g_.EnableVertexAttribArray(0);
        g_.BindBuffer(ELEMENT_ARRAY_BUFFER, oceanIbo_);
        g_.BufferData(ELEMENT_ARRAY_BUFFER, static_cast<GLsizeiptr>(idx.size() * 4), idx.data(), STATIC_DRAW);
        g_.BindVertexArray(0);
    }
    return true;
}

void Renderer::oceanSimulate() {
    const auto& c = oceanCfg_;
    const float dt = std::clamp(cam_.dt, 0.0f, 0.1f);
    oceanTime_ += dt;
    // the spectrum again only when the sea's character changes (by more than a whisker)
    const float key[6] = {c.wind[0], c.wind[1], c.fetch, c.swell, 0, 0};
    bool rebuild = false;
    for (int i = 0; i < 4; i++) if (std::abs(key[i] - specKey_[i]) > (i < 2 ? 0.25f : i == 2 ? 2000.0f : 0.05f)) rebuild = true;
    const int N = OCEAN_N, groups = N / 8;
    if (rebuild) {
        std::copy(key, key + 6, specKey_);
        oceanSpec_.use();
        oceanSpec_.i1("uN", N);
        oceanSpec_.f4("uCascadeL", CASCADE_L[0], CASCADE_L[1], CASCADE_L[2], 1);
        const float cut01 = 6.2831853f / CASCADE_L[1] * 6.0f, cut12 = 6.2831853f / CASCADE_L[2] * 6.0f;
        oceanSpec_.f4("uCutLow", 0.0f, cut01, cut12, 0);
        oceanSpec_.f4("uCutHigh", cut01, cut12, 1e9f, 0);
        oceanSpec_.f2("uWind", c.wind[0], c.wind[1]);
        oceanSpec_.f1("uFetch", c.fetch);
        oceanSpec_.f1("uSwell", c.swell);
        oceanSpec_.f1("uSeed", 3.0f);
        g_.BindImageTexture(0, h0_, 0, TRUE_, 0, WRITE_ONLY, RGBA32F);
        g_.DispatchCompute(groups, groups, 3);
        g_.MemoryBarrier(SHADER_IMAGE_ACCESS_BARRIER_BIT);
    }
    oceanEvolve_.use();
    oceanEvolve_.i1("uN", N);
    oceanEvolve_.f4("uCascadeL", CASCADE_L[0], CASCADE_L[1], CASCADE_L[2], 1);
    oceanEvolve_.f1("uT", oceanTime_);
    g_.BindImageTexture(0, h0_, 0, TRUE_, 0, READ_ONLY, RGBA32F);
    g_.BindImageTexture(1, fftA_, 0, TRUE_, 0, WRITE_ONLY, RGBA32F);
    g_.BindImageTexture(2, fftB_, 0, TRUE_, 0, WRITE_ONLY, RGBA32F);
    g_.DispatchCompute(groups, groups, 3);
    g_.MemoryBarrier(SHADER_IMAGE_ACCESS_BARRIER_BIT);
    oceanFft_.use();
    g_.BindImageTexture(0, fftA_, 0, TRUE_, 0, READ_WRITE, RGBA32F);
    g_.BindImageTexture(1, fftB_, 0, TRUE_, 0, READ_WRITE, RGBA32F);
    for (int dir = 0; dir < 2; dir++) {
        oceanFft_.i1("uDir", dir);
        g_.DispatchCompute(N, 3, 2);
        g_.MemoryBarrier(SHADER_IMAGE_ACCESS_BARRIER_BIT);
    }
    oceanAssemble_.use();
    oceanAssemble_.i1("uN", N);
    oceanAssemble_.f1("uChop", c.chop);
    oceanAssemble_.f1("uDt", dt);
    oceanAssemble_.f1("uFoamBias", 0.55f + 0.35f * std::clamp(c.foam, 0.0f, 1.0f));
    oceanAssemble_.f1("uFoamGain", 2.5f);
    oceanAssemble_.f1("uFoamDecay", 0.45f);
    g_.BindImageTexture(0, fftA_, 0, TRUE_, 0, READ_ONLY, RGBA32F);
    g_.BindImageTexture(1, fftB_, 0, TRUE_, 0, READ_ONLY, RGBA32F);
    g_.BindImageTexture(2, disp_, 0, TRUE_, 0, READ_WRITE, RGBA16F);
    g_.BindImageTexture(3, deriv_, 0, TRUE_, 0, WRITE_ONLY, RGBA16F);
    g_.DispatchCompute(groups, groups, 3);
    g_.MemoryBarrier(SHADER_IMAGE_ACCESS_BARRIER_BIT | TEXTURE_FETCH_BARRIER_BIT);
    g_.BindTexture(TEXTURE_2D_ARRAY, disp_); g_.GenerateMipmap(TEXTURE_2D_ARRAY);
    g_.BindTexture(TEXTURE_2D_ARRAY, deriv_); g_.GenerateMipmap(TEXTURE_2D_ARRAY);
    // the wakes: the grid follows the eye in whole cells; two steps a frame (stable at the cell's pace)
    const float span = WAKE_N * WAKE_CELL;
    const float ox = std::floor((cam_.x - span * 0.5f) / WAKE_CELL) * WAKE_CELL, oz = std::floor((cam_.z - span * 0.5f) / WAKE_CELL) * WAKE_CELL;
    int sx = 0, sz = 0;
    if (wakePlaced_) { sx = static_cast<int>(std::lround((ox - wakeOrigin_[0]) / WAKE_CELL)); sz = static_cast<int>(std::lround((oz - wakeOrigin_[1]) / WAKE_CELL)); }
    wakeOrigin_[0] = ox; wakeOrigin_[1] = oz; wakePlaced_ = true;
    oceanWake_.use();
    oceanWake_.f2("uOrigin", ox, oz);
    oceanWake_.f1("uCell", WAKE_CELL);
    oceanWake_.f1("uDamp", 0.35f);
    oceanWake_.fv("uKernel", wakeKernel_, 49);
    const int hulls = static_cast<int>(std::min<uint32_t>(c.hull_count, ASTRATTO_OCEAN_MAX_HULLS));
    oceanWake_.i1("uHulls", hulls);
    float ha[32] = {}, hb[32] = {};
    for (int i = 0; i < hulls; i++) for (int k = 0; k < 4; k++) { ha[i * 4 + k] = c.hulls[i * 8 + k]; hb[i * 4 + k] = c.hulls[i * 8 + 4 + k]; }
    g_.Uniform4fv(oceanWake_.loc("uHullA"), 8, ha);
    g_.Uniform4fv(oceanWake_.loc("uHullB"), 8, hb);
    for (int step = 0; step < 2; step++) {
        oceanWake_.i2("uShift", step == 0 ? sx : 0, step == 0 ? sz : 0);
        oceanWake_.f1("uDt", dt * 0.5f);
        g_.BindImageTexture(0, wake_[wakeIdx_], 0, FALSE_, 0, READ_ONLY, RGBA32F);
        g_.BindImageTexture(1, wake_[1 - wakeIdx_], 0, FALSE_, 0, WRITE_ONLY, RGBA32F);
        g_.DispatchCompute(WAKE_N / 8, WAKE_N / 8, 1);
        g_.MemoryBarrier(SHADER_IMAGE_ACCESS_BARRIER_BIT | TEXTURE_FETCH_BARRIER_BIT);
        wakeIdx_ = 1 - wakeIdx_;
    }
}

void Renderer::oceanUniforms(Program& s) {
    const auto& c = oceanCfg_;
    s.tex("uOceanDisp", 11, TEXTURE_2D_ARRAY, disp_);
    s.tex("uOceanDeriv", 12, TEXTURE_2D_ARRAY, deriv_);
    s.tex("uWake", 13, TEXTURE_2D, wake_[wakeIdx_]);
    s.f4("uCascadeL", CASCADE_L[0], CASCADE_L[1], CASCADE_L[2], 1);
    s.f4("uCascadeFar", CASCADE_FAR[0], CASCADE_FAR[1], CASCADE_FAR[2], 1);
    s.f4("uWakeGrid", wakeOrigin_[0], wakeOrigin_[1], WAKE_CELL, static_cast<float>(WAKE_N));
    s.f4("uShelf", c.shelf[0], c.shelf[1], c.shelf[2], c.shelf[3]);
    // the swell's wavenumber from the wind (the spectrum's peak), what the shore squeezes by
    const float U = std::max(0.5f, std::sqrt(c.wind[0] * c.wind[0] + c.wind[1] * c.wind[1]));
    const float wp = 22.0f * std::cbrt(9.81f * 9.81f / (U * std::max(c.fetch, 1000.0f)));
    const float hs = 0.21f * U * U / 9.81f * std::min(1.0f, std::sqrt(std::max(c.fetch, 1000.0f) / 400000.0f) + 0.25f);
    s.f4("uSurf", hs, wp * wp / 9.81f, c.surf, std::max(3.0f, c.surf_period));
    s.f1("uOceanTime", oceanTime_);
}

void Renderer::oceanReflection(VoxelWorld* w) {
    reflValid_ = false;
    if (!w || !q_.ssr || !hasLook_ || !textures_.count(atlasTex_)) return;
    // only near enough the sea to see it
    const float out = std::max(std::max(look_.land[0] - cam_.x, cam_.x - look_.land[2]), std::max(look_.land[1] - cam_.z, cam_.z - look_.land[3]));
    if (out < -320.0f || cam_.y < look_.seaLevel) return;
    const int W = std::max(64, rw_ / 4), H = std::max(36, rh_ / 4);
    if (W != reflW_ || H != reflH_) {
        if (reflTex_) { g_.DeleteTextures(1, &reflTex_); g_.DeleteTextures(1, &reflDepth_); g_.DeleteFramebuffers(1, &reflFbo_); }
        reflTex_ = tex2D(RGBA16F, W, H, LINEAR, 1);
        reflDepth_ = tex2D(DEPTH_COMPONENT24, W, H, NEAREST, 1);
        reflFbo_ = fbo(reflTex_, reflDepth_);
        reflW_ = W; reflH_ = H;
    }
    Mat4 mirror;
    mirror.m[5] = -1; mirror.m[13] = 2 * look_.seaLevel;
    Mat4 pv; pv.set(pvJ_); pv.mul(mirror);
    Frustum fr; fr.update(pv);
    g_.BindFramebuffer(FRAMEBUFFER, reflFbo_);
    g_.Viewport(0, 0, W, H);
    g_.ClearColor(0, 0, 0, 0);
    g_.DepthMask(TRUE_);
    g_.Clear(COLOR_BUFFER_BIT | DEPTH_BUFFER_BIT);
    g_.Enable(DEPTH_TEST); g_.DepthFunc(LEQUAL);
    g_.Disable(BLEND); g_.Disable(CULL_FACE);
    oceanRefl_.use();
    oceanRefl_.mat4("uPV", pv.m);
    oceanRefl_.f1("uTime", env_.time);
    oceanRefl_.f4("uLod", cam_.x, cam_.y, cam_.z, 40.0f);
    oceanRefl_.f4("uWind", foliage_.wind_x, foliage_.wind_z, foliage_.time, foliage_.gust);
    oceanRefl_.tex("uAtlas", 0, TEXTURE_2D_ARRAY, textures_[atlasTex_].id);
    oceanRefl_.tex("uLeaves", 14, TEXTURE_2D_ARRAY, leafTex_);
    oceanRefl_.f3("uCam", cam_.x, cam_.y, cam_.z);
    oceanRefl_.f1("uSeaCut", look_.seaLevel - 0.05f);
    skyUniforms(oceanRefl_);
    drawOpaque(oceanRefl_, fr, cam_.x, cam_.z, 220.0f, true);
    reflValid_ = true;
}

void Renderer::oceanDraw() {
    g_.BindFramebuffer(FRAMEBUFFER, hdrBFbo_);
    g_.Viewport(0, 0, rw_, rh_);
    g_.Enable(DEPTH_TEST); g_.DepthFunc(LEQUAL);
    g_.DepthMask(FALSE_);
    g_.Enable(BLEND); g_.BlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
    g_.Disable(CULL_FACE);
    ocean_.use();
    ocean_.mat4("uPV", pvJ_.m);
    ocean_.mat4("uInvPV", invPVJ_.m);
    ocean_.f3("uCam", cam_.x, cam_.y, cam_.z);
    ocean_.f3("uAmbient", ambient_[0], ambient_[1], ambient_[2]);
    ocean_.tex("uSceneColor", 6, TEXTURE_2D, hdrA_);
    ocean_.tex("uSceneDepth", 7, TEXTURE_2D, gDepth_);
    ocean_.tex("uReflection", 8, TEXTURE_2D, reflValid_ ? reflTex_ : white_);
    ocean_.i1("uHasReflection", reflValid_ ? 1 : 0);
    ocean_.tex("uWaterNoise", 9, TEXTURE_2D, textures_.count(noiseTex_) ? textures_[noiseTex_].id : white_);
    ocean_.tex("uFlowField", 10, TEXTURE_2D, flowField_);
    ocean_.f4("uFlowGrid",flowGrid_[0],flowGrid_[1],flowGrid_[2],flowGrid_[3]);
    ocean_.i1("uWaterDye", waterDye_ ? 1 : 0);
    ocean_.i1("uSSR", q_.ssr ? 1 : 0);
    ocean_.f2("uScreen", static_cast<float>(rw_), static_cast<float>(rh_));
    skyUniforms(ocean_);
    bankUniforms(ocean_);
    oceanUniforms(ocean_);
    g_.BindVertexArray(oceanVao_);
    g_.DrawElements(TRIANGLES, oceanIndices_, UNSIGNED_INT, nullptr);
    g_.BindVertexArray(0);
    g_.DepthMask(FALSE_);
}

}  // namespace astratto
