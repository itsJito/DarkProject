// Astratto Engine - UltraAudio, native. The mixing law, the attenuation, the late reverb and the dynamics are the
// Java engine's (astratto.audio.UltraAudio and astratto.audio.gun.AudioMixer); what is new is that the world they
// listen through is the engine's own.
#include "audio/audio_service.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <unordered_map>

#include "perception/sight.h"
#include "world/raycast.h"

namespace astratto {

namespace {
constexpr float PI = 3.14159265358979f;
inline float clampf(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
float knee(float x) {
    const float a = std::fabs(x);
    if (a <= 0.8f) return x;
    const float y = 0.8f + 0.2f * std::tanh((a - 0.8f) / 0.2f);
    return x < 0 ? -y : y;
}
constexpr float HEADROOM = 0.85f, THRESHOLD = 0.62f, RATIO = 3.2f, CEILING = 0.92f;
constexpr size_t MAX_VOICES = 128;
/** Four points instead of a straight line between two (Catmull-Rom). On the sample itself it's the sample. */
inline float curve(float a, float b, float c, float d, float t) { return b + 0.5f * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a))); }
}  // namespace

// ------------------------------------------------------------------ the late reverb
LateReverb::LateReverb(int rate) : rate_(rate) {
    static const int SMEARS[SMEAR] = {113, 197, 331, 557};
    for (int i = 0; i < LINES; i++) line_[i].assign(static_cast<size_t>(len_[i]), 0);
    for (int i = 0; i < SMEAR; i++) ap_[i].assign(static_cast<size_t>(SMEARS[i]), 0);
    pre_.assign(static_cast<size_t>(rate / 8), 0);
    gains();
}

void LateReverb::target(float decay, float wet, float damp, float predelay) {
    tDecay_ = clampf(decay, 0.15f, 4); tWet_ = clampf(wet, 0, 0.8f); tDamp_ = clampf(damp, 0.05f, 0.9f); tPre_ = clampf(predelay, 0.001f, 0.11f);
}

void LateReverb::gains() { for (int i = 0; i < LINES; i++) g_[i] = std::pow(10.0f, -3.0f * static_cast<float>(len_[i]) / (decay_ * static_cast<float>(rate_))); }

void LateReverb::process(const float* in, float* outL, float* outR, int n) {
    constexpr float LEVEL = 0.7f;   // eight lines come out 3 dB hotter than the four did
    const float k = std::min(1.0f, static_cast<float>(n) / (static_cast<float>(rate_) * 0.25f));
    decay_ += (tDecay_ - decay_) * k; wet_ += (tWet_ - wet_) * k; damp_ += (tDamp_ - damp_) * k; predelay_ += (tPre_ - predelay_) * k;
    gains();
    const int plen = static_cast<int>(pre_.size());
    const int pd = std::max(1, std::min(plen - 1, static_cast<int>(predelay_ * static_cast<float>(rate_))));
    const float wet = wet_ * LEVEL, open = 1 - damp_;
    for (int f = 0; f < n; f++) {
        pre_[static_cast<size_t>(preAt_)] = in[f];
        int rp = preAt_ - pd;
        if (rp < 0) rp += plen;
        float x = pre_[static_cast<size_t>(rp)];
        if (++preAt_ == plen) preAt_ = 0;
        for (int a = 0; a < SMEAR; a++) {
            float& cell = ap_[a][static_cast<size_t>(apAt_[a])];
            const float y = cell - 0.62f * x;
            cell = x + 0.62f * y;
            if (++apAt_[a] == static_cast<int>(ap_[a].size())) apAt_[a] = 0;
            x = y;
        }
        if (std::fabs(x) < 1e-18f) x = 0;
        float s[LINES], sum = 0;
        for (int i = 0; i < LINES; i++) { s[i] = line_[i][static_cast<size_t>(at_[i])]; sum += s[i]; }
        sum *= 2.0f / LINES;
        for (int i = 0; i < LINES; i++) {
            lp_[i] += (s[i] - sum - lp_[i]) * open;
            if (std::fabs(lp_[i]) < 1e-18f) lp_[i] = 0;
            line_[i][static_cast<size_t>(at_[i])] = (i & 1 ? -x : x) + lp_[i] * g_[i];
            if (++at_[i] == len_[i]) at_[i] = 0;
        }
        outL[f] = (s[0] - s[2] + s[4] - s[6]) * wet;
        outR[f] = (s[1] - s[3] + s[5] - s[7]) * wet;
    }
}

// ------------------------------------------------------------------ the mixer
Mixer::Mixer(int rate) : rate_(rate), reverb_(rate), past_(PAST, 0.0f) { std::fill(need_, need_ + AHEAD, 1.0f); std::fill(hold_, hold_ + AHEAD, 1.0f); }

void Mixer::post(const Change& c) { std::lock_guard<std::mutex> g(lock_); inbox_.push_back(c); }

void Mixer::levels(float master, bool muted, const float* bus, uint32_t busMuted) {
    std::lock_guard<std::mutex> g(lock_);
    master_ = master; muted_ = muted; busMuted_ = busMuted;
    for (int i = 0; i < ASTRATTO_BUSES; i++) bus_[i] = bus[i];
}

void Mixer::pause(uint32_t busPaused) { std::lock_guard<std::mutex> g(lock_); busPaused_ = busPaused; }

void Mixer::room(float decay, float wet, float damp, float predelay) {
    std::lock_guard<std::mutex> g(lock_);
    roomDecay_ = decay; roomWet_ = wet; roomDamp_ = damp; roomPre_ = predelay;
}

void Mixer::walls(const Echo* e) {
    std::lock_guard<std::mutex> g(lock_);
    std::copy(e, e + ECHOES, wallsNext_);
    wallsNew_ = true;
}

void Mixer::takeEnded(std::vector<uint64_t>& out) {
    std::lock_guard<std::mutex> g(lock_);
    out.insert(out.end(), ended_.begin(), ended_.end());
    ended_.clear();
}

void Mixer::mixStream(Voice& v, StreamRing& r, float lvl, size_t n, float invN, float* peak) {
    const float dgl = (v.tgl - v.gl) * invN, dgr = (v.tgr - v.gr) * invN;
    uint64_t rd = r.read.load(std::memory_order_relaxed);
    const uint64_t wr = r.written.load(std::memory_order_acquire);
    const bool stereo = r.channels == 2;
    const uint32_t b = v.bus < ASTRATTO_BUSES ? v.bus : 0;
    for (size_t f = 0; f < n; f++) {
        v.gl += dgl; v.gr += dgr;
        if (rd >= wr) {
            if (r.ended.load(std::memory_order_acquire)) { v.stopped = true; break; }
            r.underruns.fetch_add(1, std::memory_order_relaxed);
            break;                                       // dry: silent until the writer catches up
        }
        const size_t at = static_cast<size_t>(rd % r.capacity) * r.channels;
        const float sl = r.buf[at], sr = stereo ? r.buf[at + 1] : sl;
        rd++;
        if (v.fade != v.fadeTarget) {
            v.fade = v.fade < v.fadeTarget ? std::min(v.fadeTarget, v.fade + v.fadeSpeed) : std::max(v.fadeTarget, v.fade - v.fadeSpeed);
            if (v.fade <= 0 && v.fadeTarget <= 0) { v.stopped = true; break; }
        }
        const float k = v.fade * lvl, l = sl * k * v.gl, rr = sr * k * v.gr;
        left_[f] += l; right_[f] += rr;
        const float a = std::max(std::fabs(l), std::fabs(rr));
        if (a > peak[b]) peak[b] = a;
    }
    r.read.store(rd, std::memory_order_release);
}

void Mixer::mix(float* out, int frames) {
    const auto t0 = std::chrono::steady_clock::now();
    std::vector<Change> changes;
    float level[ASTRATTO_BUSES];
    uint32_t paused;
    {
        std::lock_guard<std::mutex> g(lock_);
        changes.swap(inbox_);
        paused = busPaused_;
        for (int b = 0; b < ASTRATTO_BUSES; b++) level[b] = muted_ || (busMuted_ >> b & 1u) ? 0.0f : master_ * bus_[b];
        reverb_.target(roomDecay_, roomWet_, roomDamp_, roomPre_);
        if (wallsNew_ && wallsMix_ >= 1) { std::copy(walls_, walls_ + ECHOES, wallsOld_); std::copy(wallsNext_, wallsNext_ + ECHOES, walls_); wallsMix_ = 0; wallsNew_ = false; }
    }
    for (Change& c : changes) {
        if (c.kind == Change::PLAY) {
            // over the cap the quietest voice that is not looping makes room (a gun counts four times, somebody talking twice): it fades out over 15 ms rather than
            // stopping dead (a click), so a voice already fading does not count against the cap
            size_t live = 0;
            for (const Voice& v : voices_) if (v.fadeTarget > 0) live++;
            if (live >= MAX_VOICES || voices_.size() >= MAX_VOICES + 32) {
                size_t q = voices_.size();
                float ql = 1e9f;
                for (size_t i = 0; i < voices_.size(); i++) { const float l = (voices_[i].tgl + voices_[i].tgr) * (voices_[i].loud ? 4.0f : voices_[i].bus == ASTRATTO_BUS_VOICE ? 2.0f : 1.0f); if (!voices_[i].loop && voices_[i].fadeTarget > 0 && l < ql) { ql = l; q = i; } }
                if (q == voices_.size()) { ended_.push_back(c.v.id); continue; }
                if (voices_.size() >= MAX_VOICES + 32) { ended_.push_back(voices_[q].id); voices_.erase(voices_.begin() + static_cast<std::ptrdiff_t>(q)); }
                else { voices_[q].fadeTarget = 0; voices_[q].fadeSpeed = 1.0f / (0.015f * static_cast<float>(rate_)); }
            }
            voices_.push_back(c.v);
            continue;
        }
        for (Voice& v : voices_) {
            if (v.id != c.v.id) continue;
            if (c.kind == Change::STOP) {
                if (c.fadeTime <= 0) v.stopped = true;
                else { v.fadeTarget = 0; v.fadeSpeed = 1.0f / (c.fadeTime * static_cast<float>(rate_)); }
            } else {
                v.tgl = c.v.tgl; v.tgr = c.v.tgr; v.tlp = c.v.tlp; v.tsend = c.v.tsend;
                if (c.what & ASTRATTO_SET_PITCH) v.pitch = c.v.pitch;
                if (c.what & ASTRATTO_SET_FADE) { v.fadeTarget = c.fadeTo; v.fadeSpeed = c.fadeTime <= 0 ? 1.0f : 1.0f / (c.fadeTime * static_cast<float>(rate_)); }
            }
            break;
        }
    }
    const size_t n = static_cast<size_t>(frames);
    topL_.assign(n, 0); topR_.assign(n, 0); loud_.assign(n, 0);
    left_.assign(n, 0); right_.assign(n, 0); send_.assign(n, 0); wetL_.assign(n, 0); wetR_.assign(n, 0);
    float peak[ASTRATTO_BUSES] = {};
    const float invN = 1.0f / static_cast<float>(frames);
    for (size_t vi = voices_.size(); vi-- > 0;) {
        Voice& v = voices_[vi];
        if (v.stopped) { ended_.push_back(v.id); voices_.erase(voices_.begin() + static_cast<std::ptrdiff_t>(vi)); continue; }
        if (paused >> (v.bus < ASTRATTO_BUSES ? v.bus : 0) & 1u) continue;   // held: not heard, not advanced
        if (!v.primed) { v.gl = v.tgl; v.gr = v.tgr; v.lp = v.tlp; v.send = v.tsend; v.primed = true; }
        const Sound& s = *v.sound;
        if (s.ring) { mixStream(v, *s.ring, level[v.bus < ASTRATTO_BUSES ? v.bus : 0], n, invN, peak); continue; }
        const float* d = s.data.data();
        const bool stereo = s.channels == 2, top = v.loud || v.bus == ASTRATTO_BUS_UI;
        const int64_t len = static_cast<int64_t>(s.frames);
        const float lvl = level[v.bus < ASTRATTO_BUSES ? v.bus : 0];
        const float dgl = (v.tgl - v.gl) * invN, dgr = (v.tgr - v.gr) * invN, dlp = (v.tlp - v.lp) * invN, dsend = (v.tsend - v.send) * invN;
        size_t f0 = 0;
        if (v.wait > 0) { const double w = std::min(v.wait, static_cast<double>(n)); v.wait -= w; f0 = static_cast<size_t>(w); if (f0 >= n) continue; }
        for (size_t f = f0; f < n; f++) {
            int64_t i0 = static_cast<int64_t>(v.pos);
            if (i0 >= len - 1) {
                if (v.loop && len > 1) { v.pos -= static_cast<double>(len - 1); i0 = static_cast<int64_t>(v.pos); }
                else { v.stopped = true; break; }
            }
            const float frac = static_cast<float>(v.pos - static_cast<double>(i0));
            // the neighbours at the ends: a loop's are round the other side, a one-shot's are itself
            const int64_t im = i0 > 0 ? i0 - 1 : v.loop ? len - 2 : 0, i2 = i0 + 2 < len ? i0 + 2 : v.loop ? 1 : len - 1;
            float sl, sr;
            if (stereo) {
                sl = curve(d[im * 2], d[i0 * 2], d[(i0 + 1) * 2], d[i2 * 2], frac);
                sr = curve(d[im * 2 + 1], d[i0 * 2 + 1], d[(i0 + 1) * 2 + 1], d[i2 * 2 + 1], frac);
            } else sl = sr = curve(d[im], d[i0], d[i0 + 1], d[i2], frac);
            v.gl += dgl; v.gr += dgr; v.lp += dlp; v.send += dsend;
            const float keep = v.lp;
            if (keep > 0) { v.lpL += (sl - v.lpL) * (1 - keep); v.lpR += (sr - v.lpR) * (1 - keep); sl = v.lpL; sr = v.lpR; }
            if (v.fade != v.fadeTarget) {
                v.fade = v.fade < v.fadeTarget ? std::min(v.fadeTarget, v.fade + v.fadeSpeed) : std::max(v.fadeTarget, v.fade - v.fadeSpeed);
                if (v.fade <= 0 && v.fadeTarget <= 0) { v.stopped = true; break; }
            }
            const float k = v.fade * lvl;
            const float l = sl * k * v.gl, r = sr * k * v.gr;
            if (top) { topL_[f] += l; topR_[f] += r; if (v.loud) loud_[f] += std::max(std::fabs(l), std::fabs(r)); }
            else { left_[f] += l; right_[f] += r; }
            send_[f] += (l + r) * 0.5f * v.send;
            const float a = std::max(std::fabs(l), std::fabs(r));
            if (a > peak[v.bus]) peak[v.bus] = a;
            v.pos += v.pitch;
        }
    }
    reverb_.process(send_.data(), wetL_.data(), wetR_.data(), frames);
    // the walls answer first, then the room. Walk past a building and they change over a tenth of a second
    const float wallStep = 1.0f / (0.1f * static_cast<float>(rate_));
    for (size_t f = 0; f < n; f++) {
        past_[static_cast<size_t>(pastAt_)] = send_[f];
        for (int i = 0; i < ECHOES; i++) {
            const float now = past_[static_cast<size_t>((pastAt_ - walls_[i].late) & (PAST - 1))] * wallsMix_;
            wetL_[f] += now * walls_[i].l; wetR_[f] += now * walls_[i].r;
            if (wallsMix_ >= 1) continue;
            const float then = past_[static_cast<size_t>((pastAt_ - wallsOld_[i].late) & (PAST - 1))] * (1 - wallsMix_);
            wetL_[f] += then * wallsOld_[i].l; wetR_[f] += then * wallsOld_[i].r;
        }
        wallsMix_ = std::min(1.0f, wallsMix_ + wallStep);
        pastAt_ = (pastAt_ + 1) & (PAST - 1);
    }
    float pk = 0;
    uint32_t lim = 0;
    for (size_t f = 0; f < n; f++) {
        // a gun goes off and the rest of the street drops up to 10 dB, then comes back over about half a second. Far-off
        // guns and suppressed ones are quiet by the time they get here, so they hardly move it
        loudEnv_ += (loud_[f] - loudEnv_) * (loud_[f] > loudEnv_ ? 0.02f : 0.00009f);
        duck_ = loudEnv_ <= 0.08f ? 1.0f : std::max(0.316f, 1.0f / (1.0f + 4.5f * (loudEnv_ - 0.08f)));
        float l = (left_[f] * duck_ + topL_[f] + wetL_[f]) * HEADROOM, r = (right_[f] * duck_ + topR_[f] + wetR_[f]) * HEADROOM;
        // level riding, then a peak limiter, then a soft knee that should never be reached
        const float a = std::max(std::fabs(l), std::fabs(r));
        env_ += (a - env_) * (a > env_ ? 0.0035f : 0.00012f);
        const float want = env_ <= THRESHOLD ? 1.0f : (THRESHOLD + (env_ - THRESHOLD) / RATIO) / env_;
        comp_ += (want - comp_) * (want < comp_ ? 0.004f : 0.00025f);
        l *= comp_; r *= comp_;
        const float raw = std::max(std::fabs(l), std::fabs(r));
        // the peak limiter sees a millisecond and a half ahead, so it's already down when the bang lands instead of chopping the top off it
        need_[aheadAt_] = raw > CEILING ? CEILING / raw : 1.0f;
        if (raw > CEILING) lim++;
        float least = 1;
        for (float v : need_) least = std::min(least, v);
        lim_ = std::min(least, lim_ + (1 - lim_) * 0.0004f);
        hold_[aheadAt_] = lim_;
        float turn = 0;
        for (float v : hold_) turn += v;
        turn /= AHEAD;
        aheadL_[aheadAt_] = l; aheadR_[aheadAt_] = r;
        aheadAt_ = (aheadAt_ + 1) % AHEAD;
        l = aheadL_[aheadAt_] * turn; r = aheadR_[aheadAt_] * turn;
        l = knee(l); r = knee(r);
        if (l != l) l = 0;
        if (r != r) r = 0;
        out[f * 2] = l; out[f * 2 + 1] = r;
        pk = std::max(pk, std::max(std::fabs(l), std::fabs(r)));
    }
    for (int b = 0; b < ASTRATTO_BUSES; b++) busPeak[b] = peak[b];
    outPeak = pk;
    limited += lim;
    voiceCount = static_cast<uint32_t>(voices_.size());
    framesMixed += static_cast<uint64_t>(frames);
    mixMs = std::chrono::duration<float, std::milli>(std::chrono::steady_clock::now() - t0).count();
}

// ------------------------------------------------------------------ the service
AudioService::AudioService(const astratto_config& cfg)
    : rate_(cfg.audio_rate ? static_cast<int>(cfg.audio_rate) : 44100), block_(cfg.audio_block ? static_cast<int>(cfg.audio_block) : 1024), mixer_(rate_) {
    if (cfg.flags & ASTRATTO_CONFIG_AUDIO_DEVICE) device_ = AudioDevice::open(&mixer_, rate_, block_);
}

AudioService::~AudioService() { device_.reset(); }

astratto_handle AudioService::reserve(uint32_t kind) {
    if (kind == ASTRATTO_KIND_VOICE) return voices_.reserve();
    return ASTRATTO_NO_HANDLE;   // sounds are made with astratto_sound_create
}

bool AudioService::release(Engine&, astratto_handle h) {
    if (handleKind(h) == ASTRATTO_KIND_SOUND) { std::lock_guard<std::mutex> g(soundsLock_); return sounds_.release(h); }      // a voice still playing it keeps its own reference
    if (handleKind(h) == ASTRATTO_KIND_VOICE) {
        VoiceRec* v = voices_.get(h);
        if (v && v->playing) { Mixer::Change c{}; c.kind = Mixer::Change::STOP; c.v.id = v->id; mixer_.post(c); ids_.erase(v->id); }
        return voices_.release(h);
    }
    return false;
}

uint32_t AudioService::live(uint32_t kind) const {
    if (kind == ASTRATTO_KIND_SOUND) { std::lock_guard<std::mutex> g(soundsLock_); return sounds_.live(); }
    if (kind == ASTRATTO_KIND_VOICE) return voices_.live();
    return 0;
}

int32_t AudioService::createSound(Engine& e, const astratto_sound_desc& d, astratto_handle* out) {
    if (d.samples == nullptr || d.frames < 2 || (d.channels != 1 && d.channels != 2) || d.rate < 1000 || d.rate > 384000) { e.fail("a sound needs 1 or 2 channels, a rate, and at least two frames"); return ASTRATTO_ERR_ARGUMENT; }
    std::shared_ptr<Sound> s(new Sound());
    s->channels = d.channels;
    if (static_cast<int>(d.rate) == rate_) { s->frames = d.frames; s->data.assign(d.samples, d.samples + static_cast<size_t>(d.frames) * d.channels); }
    else {
        // resampled once, through a 32-point windowed sinc. Going down, everything over the new top is cut first, or it folds back in as fizz
        const double ratio = static_cast<double>(d.rate) / rate_, cut = ratio > 1 ? 0.94 / ratio : 1.0;
        const uint32_t n = static_cast<uint32_t>(static_cast<double>(d.frames - 1) / ratio) + 1;
        const int half = static_cast<int>(std::ceil(16 / cut));
        const int64_t last = static_cast<int64_t>(d.frames) - 1;
        s->frames = n;
        s->data.resize(static_cast<size_t>(n) * d.channels);
        for (uint32_t i = 0; i < n; i++) {
            const double p = i * ratio;
            const int64_t mid = static_cast<int64_t>(p);
            double acc[2] = {0, 0}, all = 0;
            for (int64_t q = mid - half + 1; q <= mid + half; q++) {
                const double t = p - static_cast<double>(q), a = 3.14159265358979 * t * cut, u = t / half;
                if (std::fabs(u) >= 1) continue;
                const double w = (std::fabs(a) < 1e-9 ? 1.0 : std::sin(a) / a) * (0.5 + 0.5 * std::cos(3.14159265358979 * u));
                all += w;
                if (q < 0 || q > last) continue;
                for (uint32_t c = 0; c < d.channels; c++) acc[c] += w * d.samples[static_cast<size_t>(q) * d.channels + c];
            }
            for (uint32_t c = 0; c < d.channels; c++) s->data[static_cast<size_t>(i) * d.channels + c] = static_cast<float>(acc[c] / all);
        }
    }
    // one infinity in here and the reverb never comes back from it
    for (float& v : s->data) v = std::isfinite(v) ? clampf(v, -8, 8) : 0.0f;
    std::lock_guard<std::mutex> g(soundsLock_);
    const astratto_handle h = sounds_.reserve();
    sounds_.put(h, std::unique_ptr<std::shared_ptr<const Sound>>(new std::shared_ptr<const Sound>(s)));
    *out = h;
    return ASTRATTO_OK;
}

int32_t AudioService::createStream(Engine& e, uint32_t channels, uint32_t capacity, astratto_handle* out) {
    if ((channels != 1 && channels != 2) || capacity < 1024 || capacity > (1u << 24)) { e.fail("a stream needs 1 or 2 channels and a ring of 1024 to 16M frames"); return ASTRATTO_ERR_ARGUMENT; }
    std::shared_ptr<Sound> s(new Sound());
    s->channels = channels;
    s->frames = capacity;
    s->ring = std::make_shared<StreamRing>();
    s->ring->channels = channels; s->ring->capacity = capacity;
    s->ring->buf.assign(static_cast<size_t>(capacity) * channels, 0.0f);
    std::lock_guard<std::mutex> g(soundsLock_);
    const astratto_handle h = sounds_.reserve();
    sounds_.put(h, std::unique_ptr<std::shared_ptr<const Sound>>(new std::shared_ptr<const Sound>(s)));
    *out = h;
    return ASTRATTO_OK;
}

int32_t AudioService::writeStream(Engine& e, astratto_handle h, const float* samples, uint32_t frames, uint32_t flags, uint32_t* accepted) {
    std::shared_ptr<StreamRing> r;
    {
        std::lock_guard<std::mutex> g(soundsLock_);
        std::shared_ptr<const Sound>* s = sounds_.get(h);
        if (s && *s) r = (*s)->ring;
    }
    if (!r) { e.fail("not a stream"); return ASTRATTO_ERR_HANDLE; }
    const uint64_t wr = r->written.load(std::memory_order_relaxed), rd = r->read.load(std::memory_order_acquire);
    const uint32_t room = static_cast<uint32_t>(r->capacity - (wr - rd));
    const uint32_t n = samples == nullptr ? 0 : std::min(frames, room);
    for (uint32_t i = 0; i < n; i++) {
        const size_t at = static_cast<size_t>((wr + i) % r->capacity) * r->channels;
        for (uint32_t c = 0; c < r->channels; c++) { const float v = samples[static_cast<size_t>(i) * r->channels + c]; r->buf[at + c] = v == v ? v : 0.0f; }
    }
    r->written.store(wr + n, std::memory_order_release);
    if ((flags & ASTRATTO_STREAM_END) && n == frames) r->ended.store(true, std::memory_order_release);
    if (accepted) *accepted = n;
    return ASTRATTO_OK;
}

bool AudioService::render(float* out, uint32_t frames) {
    if (device_) return false;
    const int block = std::max(64, block_);
    uint32_t done = 0;
    while (done < frames) {
        const int n = static_cast<int>(std::min<uint32_t>(static_cast<uint32_t>(block), frames - done));
        mixer_.mix(out + static_cast<size_t>(done) * 2, n);
        done += static_cast<uint32_t>(n);
    }
    return true;
}

float AudioService::openness(const VoxelWorld& w, float x, float y, float z) const {
    // five lines from the source to the ear, a little apart: how many get through is how much of the sound does
    static const float OFF[5][2] = {{0, 0}, {0.45f, 0}, {-0.45f, 0}, {0, 0.45f}, {0, -0.45f}};
    int clear = 0;
    for (const auto& o : OFF) if (sightClear(w, x + o[0], y + o[1], z, lx_, ly_, lz_, false)) clear++;
    return static_cast<float>(clear) / 5.0f;
}

void AudioService::place(Engine&, VoiceRec& v, Mixer::Change& c, float hear) {
    float gl, gr, lp = 0, send = (v.flags & ASTRATTO_VOICE_REVERB) ? 0.6f : 0.0f;
    if (v.flags & ASTRATTO_VOICE_POSITIONAL) {
        const float dx = v.x - lx_, dy = v.y - ly_, dz = v.z - lz_;
        const float d = std::sqrt(dx * dx + dy * dy + dz * dz);
        float att = 0;
        if (d < v.range) {
            att = std::pow(1 - d / v.range, 1.6f) * std::min(1.0f, 6.0f / std::max(1.0f, d * 0.4f + 1));
            att = std::max(att, (1 - d / v.range) * 0.25f);
        }
        att *= hear;
        // listener right for yaw (yaw 0 faces -z): (cos, 0, -sin)
        const float rx = std::cos(lyaw_), rz = -std::sin(lyaw_), l = std::sqrt(dx * dx + dz * dz);
        const float pan = l < 1e-3f ? 0 : (dx * rx + dz * rz) / l * std::min(1.0f, d / 3.0f);
        const float g = v.gain * att, p = clampf(pan, -1, 1);
        gl = g * std::sqrt(0.5f * (1 - p)); gr = g * std::sqrt(0.5f * (1 + p));
        lp = std::max(clampf((d - 12) / std::max(40.0f, v.range * 0.5f), 0, 0.93f), std::min(0.9f, (1 - hear) * 0.95f));
        send = std::max(send, 0.25f + 0.5f * listenerIndoor_);
        // a gun in a small room is mostly the room. Outside this does nothing
        if (v.flags & ASTRATTO_VOICE_LOUD) send *= 1 + 2 * listenerIndoor_;
    } else {
        const float p = clampf(v.pan, -1, 1);
        float g = v.gain;
        // (2.16) the open air heard from indoors: dulled (a one-pole low-pass toward a muffled thud) and lowered
        if (v.flags & ASTRATTO_VOICE_OUTDOOR) { lp = 0.9f * muffle_; g *= 1 - 0.35f * muffle_; send = 0.3f * muffle_; }
        gl = g * std::sqrt(0.5f * (1 - p)); gr = g * std::sqrt(0.5f * (1 + p));
    }
    c.v.tgl = gl; c.v.tgr = gr; c.v.tlp = lp; c.v.tsend = send;
}

void AudioService::listenerRoom(Engine& e) {
    const VoxelWorld* w = e.active();
    if (w == nullptr) { mixer_.room(1.1f, 0.22f, 0.45f, 0.02f); roomDecay_ = 1.1f; roomWet_ = 0.22f; listenerIndoor_ = 0.3f; return; }
    // fourteen directions: a ring of eight, four raised, straight up and straight down
    float fan[14][3];
    for (int i = 0; i < 8; i++) { const float a = static_cast<float>(i) * PI / 4; fan[i][0] = std::cos(a); fan[i][1] = 0; fan[i][2] = std::sin(a); }
    for (int i = 0; i < 4; i++) { const float a = static_cast<float>(i) * PI / 2 + PI / 4; fan[8 + i][0] = std::cos(a) * 0.707f; fan[8 + i][1] = 0.707f; fan[8 + i][2] = std::sin(a) * 0.707f; }
    fan[12][0] = 0; fan[12][1] = 1; fan[12][2] = 0; fan[13][0] = 0; fan[13][1] = -1; fan[13][2] = 0;
    float close = 0, total = 0, roof = 0, sum = 0, absorb = 0;
    int hits = 0;
    Mixer::Echo echo[Mixer::ECHOES] = {};
    for (int k = 0; k < 14; k++) {
        const RayHit h = castRay(*w, lx_, ly_, lz_, fan[k][0], fan[k][1], fan[k][2], 60);
        const float wt = k == 12 ? 3.0f : 1.0f;
        total += wt;
        // the edge of the world stops feet, there is no wall there to hear. Stood on the corner of the map you used to be half indoors
        if (h.t < 0 || (h.y >= 0 && !w->inBounds(h.x, h.y, h.z))) continue;
        if (k != 13) { sum += std::min(h.t, 40.0f); hits++; absorb += static_cast<float>(w->defOf(h.block).absorb) / 255.0f; }
        // out to the wall and back. It's from where the ear is, not from where the gun is, which is close enough when it's yours
        if (k < 8 || k == 12) {
            Mixer::Echo& w1 = echo[k == 12 ? 8 : k];
            const float back = (1 - static_cast<float>(w->defOf(h.block).absorb) / 255.0f) * 0.5f / (1 + h.t / 3);
            const float side = clampf(fan[k][0] * std::cos(lyaw_) - fan[k][2] * std::sin(lyaw_), -1, 1);
            w1.late = std::min(Mixer::PAST - 1, 1 + static_cast<int>(2 * h.t / 343.0f * static_cast<float>(rate_)));
            w1.l = back * std::sqrt(0.5f * (1 - side)); w1.r = back * std::sqrt(0.5f * (1 + side));
        }
        if (h.t < 14) close += wt * (1 - h.t / 28);
        if (k == 12 && h.t < 9) roof = 1;
    }
    const float indoor = clampf(close / std::max(1.0f, total) * 1.25f * (0.45f + 0.55f * roof), 0, 1);
    const float mean = hits == 0 ? 40 : sum / static_cast<float>(hits), soft = hits == 0 ? 0.3f : absorb / static_cast<float>(hits);
    const float inDecay = (0.30f + 0.055f * mean) * (1.25f - soft), outDecay = 1.5f + 0.5f * std::min(1.0f, static_cast<float>(hits) / 10.0f);
    roomDecay_ = inDecay * indoor + outDecay * (1 - indoor);
    roomWet_ = 0.42f * indoor + (0.07f + 0.09f * std::min(1.0f, static_cast<float>(hits) / 10.0f)) * (1 - indoor);
    const float damp = 0.30f + 0.4f * soft + 0.2f * (1 - indoor);
    const float pre = std::min(0.09f, 0.006f + mean / 343.0f);
    listenerIndoor_ = indoor;
    mixer_.room(roomDecay_, roomWet_, damp, pre);
    mixer_.walls(echo);
}

int AudioService::command(Engine& e, uint32_t type, const uint8_t* rec, uint32_t bytes) {
    auto& ids = ids_;
    switch (type) {
        case ASTRATTO_CMD_LISTENER: {
            astratto_cmd_listener c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            if (std::isfinite(c.x + c.y + c.z + c.yaw)) { lx_ = c.x; ly_ = c.y; lz_ = c.z; lyaw_ = c.yaw; }
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_VOICE_PLAY: {
            astratto_cmd_voice_play c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            if (!voices_.valid(c.voice)) { e.error(type, ASTRATTO_ERR_HANDLE, c.voice); return ASTRATTO_OK; }
            if (!std::isfinite(c.gain + c.pan + c.x + c.y + c.z + c.range)) { c.gain = 0; c.pan = c.x = c.y = c.z = 0; c.range = 30; }   // nowhere: not heard
            std::shared_ptr<const Sound> snd;
            { std::lock_guard<std::mutex> g(soundsLock_); std::shared_ptr<const Sound>* s = sounds_.get(c.sound); if (s) snd = *s; }
            if (!snd) { e.error(type, ASTRATTO_ERR_HANDLE, c.sound); return ASTRATTO_OK; }
            std::unique_ptr<VoiceRec> v(new VoiceRec());
            v->id = nextId_++;
            v->sound = c.sound; v->bus = c.bus < ASTRATTO_BUSES ? c.bus : 0; v->flags = c.flags;
            v->gain = c.gain; v->pitch = clampf(c.pitch > 0 ? c.pitch : 1, 0.05f, 4); v->pan = c.pan;
            v->x = c.x; v->y = c.y; v->z = c.z; v->range = c.range > 0 ? c.range : 30;
            v->hear = (v->flags & ASTRATTO_VOICE_OCCLUDE) && e.active() ? 0.15f + 0.85f * openness(*e.active(), v->x, v->y, v->z) : 1.0f;
            v->playing = true;
            Mixer::Change ch{};
            ch.kind = Mixer::Change::PLAY;
            ch.v.id = v->id; ch.v.sound = snd; ch.v.pitch = snd->ring ? 1.0f : v->pitch; ch.v.bus = v->bus; ch.v.loop = (c.flags & ASTRATTO_VOICE_LOOP) != 0; ch.v.loud = (c.flags & ASTRATTO_VOICE_LOUD) != 0;
            ch.v.fade = c.fade_in > 0 ? 0.0f : 1.0f; ch.v.fadeTarget = 1; ch.v.fadeSpeed = c.fade_in > 0 ? 1.0f / (c.fade_in * static_cast<float>(rate_)) : 0;
            place(e, *v, ch, v->hear);
            // light first, bang after: a shot 100 metres off gets here 0.29 seconds late
            if (ch.v.loud && (v->flags & ASTRATTO_VOICE_POSITIONAL) && !ch.v.loop) ch.v.wait = static_cast<double>(rate_) / 343.0 * std::sqrt((v->x - lx_) * (v->x - lx_) + (v->y - ly_) * (v->y - ly_) + (v->z - lz_) * (v->z - lz_));
            // a positional one-shot nobody would hear is not played at all (the game's rule)
            if ((v->flags & ASTRATTO_VOICE_POSITIONAL) && !ch.v.loop && ch.v.tgl + ch.v.tgr < 0.012f) {
                voices_.put(c.voice, std::move(v));
                astratto_evt_body ev{}; ev.handle = c.voice; e.emit(ev, ASTRATTO_EVT_VOICE_ENDED);
                voices_.release(c.voice);
                return ASTRATTO_OK;
            }
            ids[v->id] = c.voice;
            mixer_.post(ch);
            voices_.put(c.voice, std::move(v));
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_VOICE_SET: {
            astratto_cmd_voice_set c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            VoiceRec* v = voices_.get(c.voice);
            if (!v) { e.error(type, ASTRATTO_ERR_HANDLE, c.voice); return ASTRATTO_OK; }
            if ((c.what & ASTRATTO_SET_GAIN) && std::isfinite(c.gain)) v->gain = c.gain;
            if ((c.what & ASTRATTO_SET_PITCH) && std::isfinite(c.pitch)) v->pitch = clampf(c.pitch, 0.05f, 4);
            if ((c.what & ASTRATTO_SET_POSITION) && std::isfinite(c.x + c.y + c.z)) { v->x = c.x; v->y = c.y; v->z = c.z; }
            Mixer::Change ch{};
            ch.kind = Mixer::Change::SET; ch.v.id = v->id; ch.what = c.what; ch.v.pitch = v->pitch; ch.fadeTo = c.fade_to; ch.fadeTime = c.fade_time;
            place(e, *v, ch, v->hear);
            mixer_.post(ch);
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_VOICE_STOP: {
            astratto_cmd_voice_stop c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            VoiceRec* v = voices_.get(c.voice);
            if (!v) { e.error(type, ASTRATTO_ERR_HANDLE, c.voice); return ASTRATTO_OK; }
            Mixer::Change ch{};
            ch.kind = Mixer::Change::STOP; ch.v.id = v->id; ch.fadeTime = c.fade;
            mixer_.post(ch);
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AUDIO_MIX: {
            astratto_cmd_audio_mix c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            mixer_.levels(clampf(c.master, 0, 2), c.muted != 0, c.bus, c.bus_muted);
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AUDIO_PAUSE: {
            astratto_cmd_audio_pause c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            mixer_.pause(c.bus_paused);
            return ASTRATTO_OK;
        }
        default: return -1;
    }
}

void AudioService::step(Engine& e, float dt) {
    auto& ids = ids_;
    const VoxelWorld* w = e.active();
    // what stands between each positional sound and the ear, worked out across the workers, then glided toward
    order_.clear();
    voices_.each([&](astratto_handle h, const VoiceRec& v) { if (v.playing && (v.flags & (ASTRATTO_VOICE_POSITIONAL | ASTRATTO_VOICE_OUTDOOR))) order_.push_back(h); });
    // (2.16) how muffled the open air is: the listener's enclosure, eased over about a second
    muffle_ += (clampf((listenerIndoor_ - 0.25f) / 0.5f, 0, 1) - muffle_) * std::min(1.0f, dt * 1.5f);
    hear_.assign(order_.size(), 1.0f);
    if (w != nullptr) e.pool().parallelFor(order_.size(), [&](size_t i, unsigned) {
        const VoiceRec& v = *voices_.get(order_[i]);
        if ((v.flags & ASTRATTO_VOICE_OCCLUDE) && (v.flags & ASTRATTO_VOICE_POSITIONAL)) hear_[i] = 0.15f + 0.85f * openness(*w, v.x, v.y, v.z);
    });
    const float k = std::min(1.0f, dt * 6);
    for (size_t i = 0; i < order_.size(); i++) {
        VoiceRec& v = *voices_.get(order_[i]);
        v.hear += (hear_[i] - v.hear) * k;
        Mixer::Change ch{};
        ch.kind = Mixer::Change::SET; ch.v.id = v.id; ch.v.pitch = v.pitch;
        place(e, v, ch, v.hear);
        mixer_.post(ch);
    }
    roomTimer_ -= dt;
    if (roomTimer_ <= 0) { roomTimer_ = 0.25f; listenerRoom(e); }
    // voices that ended are released by the engine, after their event
    ended_.clear();
    mixer_.takeEnded(ended_);
    for (uint64_t id : ended_) {
        auto it = ids.find(id);
        if (it == ids.end()) continue;
        const astratto_handle h = it->second;
        ids.erase(it);
        if (!voices_.valid(h)) continue;
        astratto_evt_body ev{}; ev.handle = h;
        e.emit(ev, ASTRATTO_EVT_VOICE_ENDED);
        voices_.release(h);
    }
}

bool AudioService::snapshot(Engine&, uint32_t kind, std::vector<uint8_t>& out) {
    if (kind != ASTRATTO_SNAPSHOT_AUDIO) return false;
    astratto_audio_stats s{};
    s.struct_size = sizeof(s);
    s.device = device_ ? 1u : 0u;
    s.voices = mixer_.voiceCount.load(); s.sounds = live(ASTRATTO_KIND_SOUND);
    s.frames_mixed = mixer_.framesMixed.load();
    for (int b = 0; b < ASTRATTO_BUSES; b++) s.peak[b] = mixer_.busPeak[b];
    s.out_peak = mixer_.outPeak.load();
    s.room_decay = roomDecay_; s.room_wet = roomWet_; s.listener_indoor = listenerIndoor_;
    s.limited = mixer_.limited.load(); s.underruns = device_ ? device_->underruns.load() : 0u;
    s.mix_ms = mixer_.mixMs.load();
    out.resize(sizeof(s));
    std::memcpy(out.data(), &s, sizeof(s));
    return true;
}

}  // namespace astratto
