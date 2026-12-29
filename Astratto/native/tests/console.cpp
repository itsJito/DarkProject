// Astratto Engine - the developer console, through the public C interface only. Asks the questions somebody bored would type.
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

#include "astratto/astratto.h"

void check(const char* what, bool ok);   // selftest.cpp

namespace {
struct Host {
    astratto_console* c; std::string seen; int depth = 0;
    void pump(int32_t mark) {
        for (int i = 0; i < 5000; i++) {
            astratto_console_io io{}; io.struct_size = sizeof io; if (mark < 0 || astratto_console_next(c, static_cast<uint32_t>(mark), &io) != ASTRATTO_OK) { seen += "BROKE "; return; }
            if (io.event == ASTRATTO_CONSOLE_IDLE) return;
            if (io.event == ASTRATTO_CONSOLE_COMMAND) {
                std::string n = io.name; std::vector<std::string> a(io.args, io.args + io.argc); seen += n; for (size_t k = 1; k < a.size(); k++) seen += "<" + a[k] + ">"; seen += " ";
                if (n == "twice" && depth++ < 3) { pump(astratto_console_run(c, "give a; give b", 0)); seen += "done "; }
            } else if (io.event == ASTRATTO_CONSOLE_CHANGED) seen += std::string(io.name) + "=" + io.line + " ";
            else if (io.event == ASTRATTO_CONSOLE_OFFER) astratto_console_offer(c, std::strcmp(io.line, "go") == 0 ? "gold\ngolf\n" : std::strcmp(io.line, "x") == 0 ? "" : "sword\n");
        }
        seen += "ENDLESS ";
    }
    std::string say(const char* line, uint32_t typed = 0) { seen.clear(); depth = 0; pump(astratto_console_run(c, line, typed)); return seen; }
    std::string top(uint32_t back = 0) { const char* l = astratto_console_line(c, back); return l == nullptr ? "(none)" : l; }
    std::string text(uint32_t what) { const char* l = astratto_console_text(c, what); return l == nullptr ? "(none)" : l; }
};
}  // namespace

void console_checks(const char* dir) {
    Host h{astratto_console_create("Engine", "built today")}; check("console: there is one", h.c != nullptr); if (h.c == nullptr) return; auto* c = h.c;
    astratto_console_command(c, "Give", "give <thing>"); astratto_console_command(c, "twice", ""); astratto_console_variable(c, "speed", "1", "How fast."); astratto_console_folder(c, dir);
    check("console: words, quotes and semicolons", h.say("give \"big sword\" 2; give ; ;give \"a;b\"") == "Give<big sword><2> Give Give<a;b> ");
    check("console: a variable", h.say("SPEED 2.5") == "speed=2.5 " && std::string(astratto_console_get(c, "speed")) == "2.5");
    check("console: set from outside says nothing", astratto_console_set(c, "speed", "3") == ASTRATTO_OK && h.say("speed").empty() && h.top(1).find("\"3\"") != std::string::npos && astratto_console_set(c, "nope", "1") != ASTRATTO_OK && astratto_console_get(c, "nope") == nullptr);
    check("console: toggle and increment", h.say("toggle speed 3 5; toggle speed 3 5; increment speed 4 0 6; increment speed -99 0") == "speed=5 speed=3 speed=6 speed=0 ");
    check("console: a command that runs commands", h.say("twice; give c") == "twice Give<a> Give<b> done Give<c> ");
    check("console: aliases, and one that eats itself", h.say("alias ab \"give a; give b\"; ab") == "Give<a> Give<b> " && h.say("alias loop \"give x; loop\"; loop").find("ENDLESS") == std::string::npos && h.top().find("recursion") != std::string::npos);
    check("console: a typo gets a hint", h.say("gvie x").empty() && h.top().find("did you mean 'give'") != std::string::npos);
    check("console: key binds", h.say("bind F5 \"give k\"").empty() && h.text(ASTRATTO_CONSOLE_BINDS) == "f5\tgive k\n"); h.seen.clear(); h.pump(astratto_console_key(c, "f5")); h.pump(astratto_console_key(c, "f6")); check("console: and pressing them", h.seen == "Give<k> ");
    h.say("speed 7; writeconfig"); check("console: writes its config", h.top().find("Wrote") != std::string::npos);
    Host b{astratto_console_create("Engine", "")}; astratto_console_command(b.c, "Give", ""); astratto_console_variable(b.c, "speed", "1", ""); astratto_console_folder(b.c, dir); b.pump(astratto_console_startup(b.c));
    check("console: and the next one reads it", b.seen == "speed=7 " && b.text(ASTRATTO_CONSOLE_BINDS) == "f5\tgive k\n" && b.text(ASTRATTO_CONSOLE_ALIASES).find("ab\tgive a; give b") != std::string::npos);
    b.say("exec nothere"); check("console: a script that isn't there", b.top().find("couldn't exec") != std::string::npos); astratto_console_destroy(b.c); std::remove((std::string(dir) + "/config.cfg").c_str());
    auto type = [&](const char* s, uint32_t keys, int page = 0) { h.seen.clear(); h.pump(astratto_console_input(c, s, keys, page)); return h.text(ASTRATTO_CONSOLE_INPUT); };
    check("console: open, and the key that opened it isn't typed", astratto_console_toggle(c) == 1 && type("`gi", 0) == "gi" && h.text(ASTRATTO_CONSOLE_MATCHES) == "give\n");
    check("console: Tab does the name", type("", ASTRATTO_CONSOLE_KEY_TAB) == "give "); check("console: and the thing", type("go", ASTRATTO_CONSOLE_KEY_TAB) == "give gol" && h.top() == "gold  golf");
    check("console: backspace takes a whole letter", type("\xC3\xA9", ASTRATTO_CONSOLE_KEY_BACKSPACE) == "give gol" && type("", ASTRATTO_CONSOLE_KEY_BACKSPACE) == "give go");
    type("", ASTRATTO_CONSOLE_KEY_ENTER); check("console: Enter runs it", h.seen == "Give<go> " && h.text(ASTRATTO_CONSOLE_INPUT).empty()); check("console: Up brings it back, Down puts it away", type("", ASTRATTO_CONSOLE_KEY_UP) == "give go" && type("", ASTRATTO_CONSOLE_KEY_DOWN).empty());
    for (int i = 0; i < 900; i++) astratto_console_print(c, ("line " + std::to_string(i)).c_str(), 0xFFFFFFFFu); check("console: keeps 600 lines", h.top(599) == "line 300" && h.top(600) == "(none)");
    astratto_console_view v{}; v.struct_size = sizeof v; v.width = 1920; v.height = 1080; v.dt = 1; int words = 0, wild = 0; bool newest = false; type("", 0, 0);
    check("console: draws itself", astratto_console_draw(c, &v) == ASTRATTO_OK && v.count > 20); for (uint32_t i = 0; i < v.count; i++) { auto& p = v.paint[i]; if (p.text != nullptr) { words++; newest |= std::strcmp(p.text, "line 899") == 0; } if (!(p.y > -20 && p.y < 1080 && p.x >= 0 && p.x < 1920)) wild++; }
    check("console: all of it on the screen, the newest line too", words > 15 && wild == 0 && newest); h.say("console_filter \"line 42\""); v.dt = .01f; astratto_console_draw(c, &v); int left = 0; for (uint32_t i = 0; i < v.count; i++) left += v.paint[i].text != nullptr && std::strncmp(v.paint[i].text, "line ", 5) == 0;
    check("console: the filter", left == 10); astratto_console_toggle(c); for (int i = 0; i < 60; i++) { v.dt = .05f; astratto_console_draw(c, &v); } check("console: shut costs nothing", v.count == 0);
    // rubbish of every kind. Not falling over is the whole test
    uint32_t dice = 7; auto roll = [&](uint32_t n) { dice = dice * 1664525u + 1013904223u; return (dice >> 8) % n; }; const char* bits[] = {"\"", ";", " ", "alias", "bind", "toggle", "speed", "increment", "give", "x", "\xFF", "\n", "help", "find", "unbind", "loop", "1e99", "nan", "clear"}; bool fine = true;
    for (int i = 0; i < 4000; i++) { std::string s; for (uint32_t k = roll(9); k > 0; k--) { s += bits[roll(19)]; if (roll(2)) s += " "; } h.say(s.c_str(), roll(2)); fine &= h.seen.find("ENDLESS") == std::string::npos && h.seen.find("BROKE") == std::string::npos; type(s.c_str(), roll(32), static_cast<int>(roll(3)) - 1); astratto_console_draw(c, &v); }
    check("console: 4000 lines of rubbish", fine); check("console: nulls are refused", astratto_console_run(c, nullptr, 0) < 0 && astratto_console_run(nullptr, "x", 0) < 0 && astratto_console_next(c, 0, nullptr) < 0 && astratto_console_text(c, 99) == nullptr); astratto_console_destroy(c);
}
