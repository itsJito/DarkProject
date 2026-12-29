// Plays an .ask file for tools/askript/test.py, which plays it in Python too and wants the same words back.
//   servello_play file label ticks seed [save-at-tick]
//   servello_play @list                                     one of those a line, with a line of === after each. Starting a program 900 times took longer than the scripts
// the game's answers come off the same little die on both sides
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <iterator>
#include <sstream>
#include <string>

#include "script/servello.h"
using astratto::Servello;

static int play(int argc, const char* const* argv) {
    if (argc < 5) return 2;
    std::ifstream in(argv[1], std::ios::binary); std::vector<uint8_t> d((std::istreambuf_iterator<char>(in)), {});
    Servello s; if (!s.load(d.data(), d.size())) { std::printf("refused: %s\n", s.error().c_str()); return 0; }
    uint32_t die = static_cast<uint32_t>(std::atoi(argv[4])); s.seed(die); int saveAt = argc > 5 ? std::atoi(argv[5]) : -1;
    std::printf("start %u\n", s.start(argv[2]));
    for (int tick = 0; tick < std::atoi(argv[3]); tick++) {
        if (tick == saveAt) { auto b = s.save(); Servello f; f.load(d.data(), d.size()); if (!f.restore(b.data(), b.size())) { std::printf("%s\n", f.error().c_str()); return 0; } s = f; if (s.save() != b) std::printf("saved twice, two different things\n"); }
        if (tick == 17) std::printf("cut %u\n", s.interrupt());
        s.advance(100);
        for (Servello::Happened h; s.run(h) && h.what != Servello::IDLE;) {
            std::printf("%d %d %u", tick, h.what, h.script);
            if (h.what != Servello::CALL) { std::printf(" %s\n", h.text.c_str()); continue; }
            std::printf(" %04X", h.op);
            for (uint32_t i = 0; i < h.argc; i++) if (h.args[i].kind == Servello::TEXT) std::printf(" '%s'", s.text(h.args[i].bits)->c_str()); else if (h.args[i].kind == Servello::OUT) std::printf(" out"); else std::printf(" %d:%08x", h.args[i].kind, h.args[i].bits);
            die = die * 1103515245u + 12345u; uint32_t a = die >> 16 & 7; std::printf("\n"); Servello::Value v[16]; for (auto& x : v) x = {Servello::INT, die >> 8 & 1023}; s.reply(a < 3 ? Servello::YES : a < 6 ? Servello::NO : Servello::HOLD, v, 16);
        }
    }
    for (uint8_t b : s.save()) std::printf("%02x", b);
    std::printf("\n"); return 0;
}

int main(int argc, char** argv) {
    if (argc != 2 || argv[1][0] != '@') return play(argc, argv);
    std::ifstream in(argv[1] + 1);
    for (std::string line; std::getline(in, line);) {
        std::istringstream w(line); std::vector<std::string> a{argv[0]}; for (std::string x; std::getline(w, x, '\t');) a.push_back(x);
        std::vector<const char*> p; for (auto& x : a) p.push_back(x.c_str());
        if (int bad = play(static_cast<int>(p.size()), p.data())) return bad;
        std::printf("===\n"); std::fflush(stdout);
    }
    return 0;
}
