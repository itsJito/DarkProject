// Astratto Engine - UltraAudio's own checks: the mixer rendered with no device, through the public C interface only.
// Like the others it knows nothing of any game. A small yard with one wall in it, and a lot of banging.
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <limits>
#include <vector>

#include "astratto/astratto.h"

void check(const char* what, bool ok);   // selftest.cpp

namespace {

const int SX = 64, SY = 24, SZ = 64, FLOOR = 4;
enum { AIR = 0, STONE = 1 };

struct Cmds {
    std::vector<uint8_t> bytes;
    template <typename T> T& add(uint32_t type) {
        const size_t at = bytes.size();
        // Return naturally aligned C records; the wire format itself only promises four-byte alignment.
        const size_t size = (sizeof(T) + 7) & ~size_t(7);
        bytes.resize(at + size);
        T* rec = reinterpret_cast<T*>(bytes.data() + at);
        std::memset(rec, 0, sizeof(T));
        rec->head.type = type; rec->head.bytes = static_cast<uint32_t>(size);
        return *rec;
    }
    void bare(uint32_t type) { astratto_record r{type, sizeof(astratto_record)}; raw(&r, sizeof r); }
    void raw(const void* p, size_t n) { const size_t at = bytes.size(); bytes.resize(at + n); std::memcpy(bytes.data() + at, p, n); }
    void clear() { bytes.clear(); }
};

struct Events {
    std::vector<uint8_t> copy;
    uint32_t count = 0;
    int32_t status = 0;
    template <typename F> void each(uint32_t type, F f) const {
        uint32_t at = 0;
        while (at + sizeof(astratto_record) <= copy.size()) {
            astratto_record h;
            std::memcpy(&h, copy.data() + at, sizeof h);
            if (h.bytes < sizeof h || h.bytes > copy.size() - at) break;
            if (h.type == type) f(copy.data() + at, h.bytes);
            at += h.bytes;
        }
    }
    int counted(uint32_t type) const { int n = 0; each(type, [&](const uint8_t*, uint32_t) { n++; }); return n; }
};

Events frame(astratto_engine* e, Cmds& c, float dt) {
    astratto_frame_io io{};
    io.struct_size = sizeof io; io.dt = dt;
    io.commands = c.bytes.empty() ? nullptr : c.bytes.data(); io.command_bytes = static_cast<uint32_t>(c.bytes.size());
    Events ev;
    ev.status = astratto_frame(e, &io);
    ev.count = io.event_count;
    if (io.event_bytes) ev.copy.assign(io.events, io.events + io.event_bytes);
    c.clear();
    return ev;
}

astratto_snapshot_io snap(astratto_engine* e, uint32_t kind) {
    astratto_snapshot_io io{};
    io.struct_size = sizeof io; io.kind = kind;
    if (astratto_snapshot(e, &io) != ASTRATTO_OK) { io.data = nullptr; io.bytes = 0; }
    return io;
}

astratto_handle reserve(astratto_engine* e, uint32_t kind) { astratto_handle h = 0; astratto_handles_reserve(e, kind, 1, &h); return h; }

}  // namespace

void audio_checks() {
    astratto_config cfg{};
    cfg.struct_size = sizeof cfg; cfg.api_version = ASTRATTO_API_VERSION; cfg.worker_threads = 2; cfg.flags = ASTRATTO_CONFIG_DETERMINISTIC;
    astratto_engine* e = astratto_create(&cfg);
    check("an engine for the sound is made, without an audio device", e != nullptr);
    if (!e) return;
    astratto_block_def defs[2]{};
    defs[STONE].flags = ASTRATTO_BLOCK_SOLID | ASTRATTO_BLOCK_OPAQUE;
    astratto_block_table table{};
    table.struct_size = sizeof table; table.count = 2; table.defs = defs;
    astratto_world_block_table(e, &table);
    astratto_world_desc wd{};
    wd.struct_size = sizeof wd; wd.size_x = SX; wd.size_y = SY; wd.size_z = SZ; wd.below_floor_block = STONE;
    astratto_handle world = 0;
    astratto_world_create(e, &wd, &world);
    Cmds c;
    {
        // a floor, and a wall right across it at x = 30
        auto& f = c.add<astratto_edit_fill>(ASTRATTO_EDIT_FILL);
        f.x0 = 0; f.y0 = 0; f.z0 = 0; f.x1 = SX - 1; f.y1 = FLOOR - 1; f.z1 = SZ - 1; f.block = STONE | ASTRATTO_SET_RAW;
        auto& w = c.add<astratto_edit_fill>(ASTRATTO_EDIT_FILL);
        w.x0 = 30; w.y0 = FLOOR; w.z0 = 0; w.x1 = 30; w.y1 = FLOOR + 5; w.z1 = SZ - 1; w.block = STONE | ASTRATTO_SET_RAW;
        astratto_world_edit(e, world, c.bytes.data(), static_cast<uint32_t>(c.bytes.size()));
        c.clear();
    }
    c.add<astratto_cmd_handle>(ASTRATTO_CMD_WORLD_ACTIVATE).handle = world;
    frame(e, c, 0);

    const int rate = 44100;
    const double TAU = 6.283185307179586;
    auto make = [&](const std::vector<float>& d, uint32_t r) {
        astratto_sound_desc sd{}; sd.struct_size = sizeof sd; sd.channels = 1; sd.rate = r; sd.frames = static_cast<uint32_t>(d.size()); sd.samples = d.data();
        astratto_handle h = 0; astratto_sound_create(e, &sd, &h); return h;
    };
    auto tone = [&](double hz, float amp, double seconds, int r) { std::vector<float> d(static_cast<size_t>(seconds * r)); for (size_t i = 0; i < d.size(); i++) d[i] = amp * static_cast<float>(std::sin(TAU * hz * static_cast<double>(i) / r)); return d; };
    auto render = [&](int frames) { std::vector<float> o(static_cast<size_t>(frames) * 2); for (int at = 0; at < frames; at += 512) astratto_audio_render(e, o.data() + at * 2, static_cast<uint32_t>(std::min(512, frames - at))); return o; };
    auto ear = [&](float x, float y, float z) { auto& l = c.add<astratto_cmd_listener>(ASTRATTO_CMD_LISTENER); l.x = x; l.y = y; l.z = z; for (int i = 0; i < 40; i++) frame(e, c, 1.0f / 60); render(rate * 5); };
    auto play = [&](astratto_handle snd, uint32_t bus, uint32_t flags, float x, float y, float z, float pitch) {
        const astratto_handle h = reserve(e, ASTRATTO_KIND_VOICE);
        auto& p = c.add<astratto_cmd_voice_play>(ASTRATTO_CMD_VOICE_PLAY); p.voice = h; p.sound = snd; p.bus = bus; p.flags = flags; p.gain = 1; p.pitch = pitch; p.x = x; p.y = y; p.z = z; p.range = 300;
        frame(e, c, 0); return h;
    };
    auto stop = [&](astratto_handle v) { c.add<astratto_cmd_voice_stop>(ASTRATTO_CMD_VOICE_STOP).voice = v; frame(e, c, 0); render(rate * 5); };
    // how loud one pitch is in the left ear, and how loud everything that isn't it
    auto pick = [&](const std::vector<float>& o, int from, int n, double hz, double* rest) {
        double s = 0, k = 0, all = 0;
        for (int i = 0; i < n; i++) { const double v = o[static_cast<size_t>(from + i) * 2]; s += v * std::sin(TAU * hz * i / rate); k += v * std::cos(TAU * hz * i / rate); all += v * v; }
        const double own = 2 * (s * s + k * k) / n;
        if (rest) *rest = 10 * std::log10(std::max(1e-12, all - own) / std::max(1e-12, own));
        return 10 * std::log10(std::max(1e-12, own / n));
    };
    auto first = [&](const std::vector<float>& o) { for (size_t i = 0; i < o.size(); i++) if (std::fabs(o[i]) > 1e-4f) return static_cast<int>(i / 2); return -1; };

    ear(0, 900, 0);   // up where there's nothing to bounce off
    std::vector<float> click(400, 0.0f); click[1] = 0.9f;
    const astratto_handle tick = make(click, rate), shot = make(tone(3000, 0.9f, 0.15, rate), rate);
    const uint32_t there = ASTRATTO_VOICE_POSITIONAL, loud = there | ASTRATTO_VOICE_LOUD;
    play(shot, ASTRATTO_BUS_SFX, loud, 0, 900, -34.3f, 1); const int late = first(render(rate / 2)); render(rate * 5);
    play(shot, ASTRATTO_BUS_SFX, there, 0, 900, -34.3f, 1); const int prompt = first(render(rate / 2)); render(rate * 5);
    std::printf("      34.3 m: a shot after %d frames, anything else after %d\n", late, prompt);
    check("a shot 34.3 metres off is heard a tenth of a second late, and anything that isn't a shot straight away", std::abs(late - prompt - 4410) < 8 && prompt >= 0 && prompt < 100);

    double rest = 0;
    const astratto_handle five = make(tone(5000, 0.5f, 1, rate), rate);
    play(five, ASTRATTO_BUS_UI, 0, 0, 0, 0, 1.015f); pick(render(rate / 2), 4096, 8820, 5075, &rest); render(rate * 5);
    std::printf("      5 kHz played 1.5%% fast: everything that isn't the tone is at %.1f dB\n", rest);
    check("a tone played a little fast is still that tone, with the rest 38 dB under it", rest < -38);
    const astratto_handle over = make(tone(23000, 0.5f, 1, 48000), 48000), under = make(tone(10000, 0.5f, 1, 48000), 48000);
    play(over, ASTRATTO_BUS_UI, 0, 0, 0, 0, 1); const double folded = pick(render(rate / 2), 4096, 8820, rate - 23000, nullptr); render(rate * 5);
    play(under, ASTRATTO_BUS_UI, 0, 0, 0, 0, 1); const double kept = pick(render(rate / 2), 4096, 8820, 10000, nullptr); render(rate * 5);
    std::printf("      loaded from 48k: 23 kHz comes back %.1f dB under 10 kHz\n", kept - folded);
    check("what a 48k sound has over our top doesn't fold back in as something else", kept - folded > 30);

    // a quiet bed, and the same bang over it with and without the flag
    const astratto_handle bed = make(tone(440, 0.2f, 6, rate), rate);
    double drop[2] = {}, back = 0;
    for (int k = 0; k < 2; k++) {
        const astratto_handle v = play(bed, ASTRATTO_BUS_AMBIENCE, 0, 0, 0, 0, 1);
        const double before = pick(render(rate / 2), 8820, 8820, 440, nullptr);
        play(shot, ASTRATTO_BUS_SFX, k ? loud : there, 0, 900, -1, 1);
        const std::vector<float> o = render(rate * 2);
        drop[k] = before - pick(o, 1500, 4410, 440, nullptr);
        if (k) back = before - pick(o, rate + 22050, 8820, 440, nullptr);
        stop(v);
    }
    std::printf("      the bed drops %.1f dB under a shot, %.1f under the same sound that isn't one, and is %.1f down 1.5 s later\n", drop[1], drop[0], back);
    check("everything else makes room for a shot, and comes back", drop[1] > drop[0] + 3 && back < 1);

    const astratto_handle bass = make(tone(110, 0.95f, 0.5, rate), rate);
    for (int k = 0; k < 8; k++) play(bass, ASTRATTO_BUS_SFX, there, 0, 900, -1, 1);
    float top = 0;
    for (float s : render(rate)) top = std::max(top, std::fabs(s));
    check("eight loud things at once stay under the ceiling", top > 0.5f && top <= 0.9201f);
    render(rate * 5);

    // the room after a click: 1 is as smooth as noise, near 0 is echoes you can count
    play(tick, ASTRATTO_BUS_SFX, there | ASTRATTO_VOICE_REVERB, 0, 900, 0, 1);
    const std::vector<float> dry = render(rate / 2);
    size_t begin = 200; while (begin * 2 < dry.size() && std::fabs(dry[begin * 2]) < 1e-7f) begin++;
    double power = 0; int out1 = 0; const int W = 2205;
    for (int i = 0; i < W; i++) { const double v = dry[(begin + 441 + static_cast<size_t>(i)) * 2]; power += v * v; }
    const double sd1 = std::sqrt(power / W);
    for (int i = 0; i < W; i++) if (std::fabs(dry[(begin + 441 + static_cast<size_t>(i)) * 2]) > sd1) out1++;
    std::printf("      the reverb's first 60 ms are %.2f as smooth as noise\n", out1 / (0.317 * W));
    check("the reverb is thick from the start", sd1 > 0 && out1 / (0.317 * W) > 0.35);

    // ten metres from the wall at x = 30: its answer is back in 58 ms. The bounce is a spike over whatever the room is doing
    ear(20, FLOOR + 1.6f, 15);
    play(tick, ASTRATTO_BUS_SFX, there | ASTRATTO_VOICE_REVERB, 20, FLOOR + 1.6f, 15, 1);
    const std::vector<float> wall = render(rate / 4);
    const int due = static_cast<int>(20.0 / 343 * rate) + 65;
    float spike = 0; double round = 0;
    for (int i = -300; i < 300; i++) { const float v = std::fabs(wall[static_cast<size_t>(due + i) * 2 + 1]); if (std::abs(i) < 12) spike = std::max(spike, v); else round += v * v; }
    round = std::sqrt(round / 577);
    std::printf("      the wall's answer is %.1f times what's round it\n", spike / std::max(1e-9, round));
    check("a wall ten metres off answers when it should", spike > 4 * round);
    // a gun indoors sets the room off, a cough doesn't, and out in the open they're the same
    auto ring = [&](uint32_t flags, float x, float y, float z) {
        ear(x, y, z); play(tick, ASTRATTO_BUS_SFX, flags, x, y, z, 1); const std::vector<float> o = render(rate / 2); double s = 0;
        for (int i = rate / 8; i < rate / 2; i++) s += static_cast<double>(o[static_cast<size_t>(i) * 2]) * o[static_cast<size_t>(i) * 2];
        return 10 * std::log10(std::max(1e-15, s));
    };
    auto box = [&](uint32_t block) {
        Cmds b; auto fill = [&](int x0, int y0, int z0, int x1, int y1, int z1) { auto& f = b.add<astratto_edit_fill>(ASTRATTO_EDIT_FILL); f.x0 = x0; f.y0 = y0; f.z0 = z0; f.x1 = x1; f.y1 = y1; f.z1 = z1; f.block = block | ASTRATTO_SET_RAW; };
        fill(5, FLOOR, 5, 11, FLOOR + 3, 5); fill(5, FLOOR, 11, 11, FLOOR + 3, 11); fill(5, FLOOR, 5, 5, FLOOR + 3, 11); fill(11, FLOOR, 5, 11, FLOOR + 3, 11); fill(5, FLOOR + 3, 5, 11, FLOOR + 3, 11);
        astratto_world_edit(e, world, b.bytes.data(), static_cast<uint32_t>(b.bytes.size()));
    };
    box(STONE);
    const double cough = ring(there, 8.5f, FLOOR + 1.6f, 8.5f), gun = ring(loud, 8.5f, FLOOR + 1.6f, 8.5f);
    box(0);
    const double coughOut = ring(there, 0, 900, 0), gunOut = ring(loud, 0, 900, 0);
    std::printf("      the room answers a gun %.1f dB louder than a cough, the open air %.1f\n", gun - cough, gunOut - coughOut);
    check("a gun indoors sets the room off, and only indoors", gun - cough > 5 && gun - cough < 11 && std::fabs(gunOut - coughOut) < 1);
    // priority: a full house of quiet things, then a shot. The shot has to get in and stay in
    ear(0, 900, 0);
    const astratto_handle hum = make(tone(440, 0.05f, 3, rate), rate), bang = make(tone(3000, 0.05f, 2, rate), rate);
    play(bang, ASTRATTO_BUS_SFX, loud, 0, 900, -1, 1);
    for (int k = 0; k < 200; k++) play(hum, ASTRATTO_BUS_UI, 0, 0, 0, 0, 1);
    render(4096);
    const double shotIn = pick(render(8192), 0, 8192, 3000, nullptr);
    std::printf("      a shot with 200 other things going: %.1f dB\n", shotIn);
    check("200 other sounds don't throw a shot out", shotIn > -60);
    render(rate * 9);

    // silence, and rubbish
    float left = 0;
    for (float s : render(rate)) left = std::max(left, std::fabs(s));
    check("nothing playing is nothing, once the room has died down", left < 1e-5f);
    const float nan = std::numeric_limits<float>::quiet_NaN(), inf = std::numeric_limits<float>::infinity();
    std::vector<float> junk(4000);
    for (size_t i = 0; i < junk.size(); i++) junk[i] = i % 7 == 0 ? nan : i % 11 == 0 ? inf : i % 13 == 0 ? -inf : 1e6f;
    bool clean = true;
    auto sane = [&](const std::vector<float>& o) { for (float s : o) if (!std::isfinite(s) || std::fabs(s) > 1.0f) return false; return true; };
    const astratto_handle bin = make(junk, rate), bin48 = make(junk, 48000);
    for (astratto_handle h : {bin, bin48}) if (h) { play(h, ASTRATTO_BUS_SFX, loud | ASTRATTO_VOICE_REVERB, 0, 900, -2, 1); clean = sane(render(rate)) && clean; }
    play(tick, ASTRATTO_BUS_SFX, loud, nan, inf, -2, 1); clean = sane(render(rate)) && clean;
    play(tick, ASTRATTO_BUS_SFX, there, 0, 900, -2, nan); clean = sane(render(rate)) && clean;
    check("rubbish in, and never rubbish out: no NaN, nothing over full scale", clean);
    render(rate * 9);
    play(shot, ASTRATTO_BUS_SFX, there, 0, 900, -1, 1);
    check("and it still plays afterwards", pick(render(8192), 1000, 4096, 3000, nullptr) > -60);
    for (astratto_handle h : {tick, shot, five, over, under, bed, bass, hum, bang}) c.add<astratto_cmd_handle>(ASTRATTO_CMD_RELEASE).handle = h;
    frame(e, c, 0);
    astratto_destroy(e);
}
