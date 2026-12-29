// Astratto Engine - UltraAudio, native: sounds, voices, the mixer and its effects, and the device it plays on.
#pragma once

#include <atomic>
#include <memory>
#include <mutex>
#include <thread>
#include <unordered_map>
#include <vector>

#include "core/engine.h"

namespace astratto {

/**
 * 2.3: the ring behind a streamed sound. One writer (the caller, any one thread) and one reader (the mixer): each side
 * owns its own counter and only reads the other's, so neither ever waits.
 */
struct StreamRing {
    std::vector<float> buf;                 // capacity * channels
    uint32_t channels = 2, capacity = 0;
    std::atomic<uint64_t> written{0}, read{0};
    std::atomic<bool> ended{false};
    std::atomic<uint32_t> underruns{0};
};

/** A decoded sound at the mixer's rate, mono or stereo. Shared with the mixer thread, never changed once made. A streamed one has a ring instead of data. */
struct Sound {
    std::vector<float> data;   // frames * channels
    uint32_t channels = 1;
    uint32_t frames = 0;
    std::shared_ptr<StreamRing> ring;
};

/**
 * The shared late field: a feedback delay network of eight mutually prime lines through a lossless Householder matrix,
 * damped per pass, behind a pre-delay and four all-passes; its parameters glide. Simon: it was four lines and two
 * all-passes, and for the first tenth of a second you could count the echoes.
 */
class LateReverb {
public:
    explicit LateReverb(int rate);
    void target(float decay, float wet, float damp, float predelay);
    void process(const float* in, float* outL, float* outR, int n);
    float decay() const { return decay_; }
    float wet() const { return wet_; }

private:
    void gains();
    int rate_;
    static constexpr int LINES = 8, SMEAR = 4;
    std::vector<float> line_[LINES], ap_[SMEAR], pre_;
    int len_[LINES] = {487, 601, 743, 919, 1123, 1373, 1669, 2017}, at_[LINES] = {}, apAt_[SMEAR] = {}, preAt_ = 0;
    float lp_[LINES] = {}, g_[LINES] = {};
    float decay_ = 1.1f, wet_ = 0.22f, damp_ = 0.45f, predelay_ = 0.02f, tDecay_ = 1.1f, tWet_ = 0.22f, tDamp_ = 0.45f, tPre_ = 0.02f;
};

/** Everything the audio thread touches. The frame thread hands it changes under its lock; it mixes without it. */
class Mixer {
public:
    explicit Mixer(int rate);

    struct Voice {
        uint64_t id = 0;
        std::shared_ptr<const Sound> sound;
        double pos = 0;
        float pitch = 1;
        float gl = 0, gr = 0, tgl = 0, tgr = 0;         // gains now and wanted (smoothed per block)
        float lp = 0, tlp = 0, lpL = 0, lpR = 0;        // low-pass coefficient now and wanted, and its state
        float send = 0, tsend = 0;                       // into the reverb
        float fade = 1, fadeTarget = 1, fadeSpeed = 0;
        uint32_t bus = 0;
        bool loop = false, stopped = false, ended = false, primed = false;
        double wait = 0;                                 // samples before it starts: how long a far-off shot takes to get here
        bool loud = false;                               // a gun: what everything else makes room for
    };
    struct Change {
        enum Kind { PLAY, SET, STOP } kind;
        Voice v;                                         // PLAY: the voice; SET: new targets (gains, lp, send, pitch); STOP: id and fade in fadeSpeed
        uint32_t what = 0;
        float fadeTo = 1, fadeTime = 0;
    };

    void post(const Change& c);
    void levels(float master, bool muted, const float* bus, uint32_t busMuted);
    /** 2.3: buses whose voices are held where they are. */
    void pause(uint32_t busPaused);
    void room(float decay, float wet, float damp, float predelay);
    /** The first bounce off each wall round the listener: how far behind (samples), and how much of it in each ear. */
    static constexpr int ECHOES = 9, PAST = 16384, AHEAD = 64;
    struct Echo { int late = 0; float l = 0, r = 0; };
    void walls(const Echo* e);
    /** Mixes frames of stereo (interleaved) into out. Audio thread (or the caller's, when there is no device). */
    void mix(float* out, int frames);
    /** Voices that ended since last asked (frame thread). */
    void takeEnded(std::vector<uint64_t>& out);

    std::atomic<uint64_t> framesMixed{0};
    std::atomic<uint32_t> voiceCount{0}, limited{0};
    std::atomic<float> outPeak{0}, mixMs{0};
    float busPeak[ASTRATTO_BUSES] = {};

private:
    void mixStream(Voice& v, StreamRing& r, float lvl, size_t n, float invN, float* peak);
    int rate_;
    std::mutex lock_;
    std::vector<Change> inbox_;
    std::vector<uint64_t> ended_;
    std::vector<Voice> voices_;
    float master_ = 0.8f, bus_[ASTRATTO_BUSES] = {1, 0.55f, 1, 0.7f, 0.8f};
    bool muted_ = false;
    uint32_t busMuted_ = 0, busPaused_ = 0;
    float roomDecay_ = 1.1f, roomWet_ = 0.22f, roomDamp_ = 0.45f, roomPre_ = 0.02f;
    LateReverb reverb_;
    std::vector<float> left_, right_, send_, wetL_, wetR_;
    std::vector<float> topL_, topR_, loud_;               // what never ducks (the loud voices, the interface), and how loud the loud ones are
    Echo wallsNext_[ECHOES] = {}, walls_[ECHOES] = {}, wallsOld_[ECHOES] = {};
    bool wallsNew_ = false;
    float wallsMix_ = 1;
    std::vector<float> past_;
    int pastAt_ = 0;
    float aheadL_[AHEAD] = {}, aheadR_[AHEAD] = {}, need_[AHEAD] = {}, hold_[AHEAD] = {};   // the limiter's look ahead
    int aheadAt_ = 0;
    float comp_ = 1, env_ = 0, lim_ = 1, loudEnv_ = 0, duck_ = 1;
};

/** The system's audio output: a thread that keeps a few blocks queued on the device, mixing each as one comes back. */
class AudioDevice {
public:
    static std::unique_ptr<AudioDevice> open(Mixer* mixer, int rate, int block);
    virtual ~AudioDevice() = default;
    std::atomic<uint32_t> underruns{0};
};

class AudioService : public Service {
public:
    explicit AudioService(const astratto_config& cfg);
    ~AudioService() override;

    int command(Engine& e, uint32_t type, const uint8_t* rec, uint32_t bytes) override;
    void step(Engine& e, float dt) override;
    bool owns(uint32_t kind) const override { return kind == ASTRATTO_KIND_SOUND || kind == ASTRATTO_KIND_VOICE; }
    astratto_handle reserve(uint32_t kind) override;
    bool release(Engine& e, astratto_handle h) override;
    bool snapshot(Engine& e, uint32_t kind, std::vector<uint8_t>& out) override;
    uint32_t live(uint32_t kind) const override;

    int32_t createSound(Engine& e, const astratto_sound_desc& d, astratto_handle* out);
    /** 2.3: a streamed sound, and the writer's side of its ring (any one thread). */
    int32_t createStream(Engine& e, uint32_t channels, uint32_t capacity, astratto_handle* out);
    int32_t writeStream(Engine& e, astratto_handle h, const float* samples, uint32_t frames, uint32_t flags, uint32_t* accepted);
    /** Renders frames when there is no device. False when a device is open (it is the device's to mix). */
    bool render(float* out, uint32_t frames);
    bool hasDevice() const { return device_ != nullptr; }
    int rate() const { return rate_; }

    struct VoiceRec {
        uint64_t id = 0;
        astratto_handle sound = ASTRATTO_NO_HANDLE;
        uint32_t bus = 0, flags = 0;
        float gain = 1, pitch = 1, pan = 0, x = 0, y = 0, z = 0, range = 30;
        float hear = 1;                     // how much of it gets through what stands between (smoothed)
        bool playing = false;
    };

private:
    void place(Engine& e, VoiceRec& v, Mixer::Change& c, float hear);
    float openness(const VoxelWorld& w, float x, float y, float z) const;
    void listenerRoom(Engine& e);

    int rate_, block_;
    Mixer mixer_;
    std::unique_ptr<AudioDevice> device_;
    HandleTable<std::shared_ptr<const Sound>> sounds_{ASTRATTO_KIND_SOUND};
    mutable std::mutex soundsLock_;                       // a stream's writer may look its ring up from another thread
    HandleTable<VoiceRec> voices_{ASTRATTO_KIND_VOICE};
    std::unordered_map<uint64_t, astratto_handle> ids_;   // the mixer's voice ids -> the caller's handles
    uint64_t nextId_ = 1;
    float lx_ = 0, ly_ = 0, lz_ = 0, lyaw_ = 0;
    float roomTimer_ = 0;
    float roomDecay_ = 1.1f, roomWet_ = 0.22f, listenerIndoor_ = 0.3f, muffle_ = 0.0f;
    std::vector<uint64_t> ended_;
    std::vector<astratto_handle> order_;
    std::vector<float> hear_;
};

}  // namespace astratto
