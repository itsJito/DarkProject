#include "console/console.h"

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <filesystem>
#include <fstream>
#include <sstream>

namespace astratto {
namespace {
constexpr size_t SCROLLBACK = 600, HISTORY = 100, DEEP = 32, LONGEST = 4096;
enum Own { HELP, COMMANDS, VARS, FIND, ECHO, CLEAR, ALIAS, BIND, UNBIND, UNBINDALL, LISTBINDS, EXEC, WRITECONFIG, TOGGLE, INCREMENT, VERSION };

std::string low(std::string s) { for (char& c : s) if (c >= 'A' && c <= 'Z') c = static_cast<char>(c - 'A' + 'a'); return s; }
bool blank(char c) { return c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == '\v' || c == '\f'; }
std::string trim(const std::string& s) { size_t a = 0, b = s.size(); while (a < b && blank(s[a])) a++; while (b > a && blank(s[b - 1])) b--; return s.substr(a, b - a); }
std::string pad(const std::string& s, size_t n) { return s.size() >= n ? s : s + std::string(n - s.size(), ' '); }
std::string join(const std::vector<std::string>& a, size_t from) { std::string s; for (size_t i = from; i < a.size(); i++) { if (i > from) s += ' '; s += a[i]; } return s; }
bool number(const std::string& s, float& out) { char* end = nullptr; std::string t = trim(s); if (t.empty()) return false; float v = std::strtof(t.c_str(), &end); if (end != t.c_str() + t.size() || !std::isfinite(v)) return false; out = v; return true; }
float number(const std::string& s, float def, int) { float v; return number(s, v) ? v : def; }
std::string shown(float v) { char b[48]; if (v == std::rint(v) && std::fabs(v) < 1e9f) std::snprintf(b, sizeof b, "%d", static_cast<int>(v)); else std::snprintf(b, sizeof b, "%.6g", static_cast<double>(v)); return b; }

std::vector<std::string> words(const std::string& part) {
    std::vector<std::string> a; std::string cur; bool quote = false, any = false;
    for (char c : part) {
        if (c == '"') { quote = !quote; any = true; continue; }
        if (blank(c) && !quote) { if (any) { a.push_back(cur); cur.clear(); any = false; } continue; }
        cur += c; any = true;
    }
    if (any) a.push_back(cur);
    return a;
}
int distance(const std::string& a, const std::string& b) {
    std::vector<int> prev(b.size() + 1), cur(b.size() + 1); for (size_t j = 0; j <= b.size(); j++) prev[j] = static_cast<int>(j);
    for (size_t i = 1; i <= a.size(); i++) {
        cur[0] = static_cast<int>(i); for (size_t j = 1; j <= b.size(); j++) cur[j] = std::min({cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + (a[i - 1] == b[j - 1] ? 0 : 1)});
        std::swap(prev, cur);
    }
    return prev[b.size()];
}
std::string prefix(const std::vector<std::string>& l) { std::string p = l.front(); for (const auto& s : l) while (s.compare(0, p.size(), p) != 0) p.pop_back(); return p; }
void chop(std::string& s) { while (!s.empty() && (static_cast<unsigned char>(s.back()) & 0xC0) == 0x80) s.pop_back(); if (!s.empty()) s.pop_back(); }   // a whole letter, whatever it's made of
}  // namespace

Console::Console(std::string name, std::string version) : name_(std::move(name)), version_(std::move(version)) {
    struct { const char* name; const char* help; } all[] = {
        {"help", "help <name>: what a command or variable does."}, {"commands", "Lists every command."}, {"vars", "Lists every variable and its value."},
        {"find", "find <text>: commands and variables whose name or help mention it."}, {"echo", "echo <text>: prints it."}, {"clear", "Clears the scrollback."},
        {"alias", "alias <name> \"<commands>\": a new command made of others. With no arguments, the list."},
        {"bind", "bind <key> \"<command>\": the key runs the command when pressed. With only a key, what it is bound to."}, {"unbind", "unbind <key>"},
        {"unbindall", "Clears every bind."}, {"binds", "Lists every bind."}, {"exec", "exec <file>: runs a script of console lines from cfg/<file>(.cfg)."},
        {"writeconfig", "Writes the binds, aliases and changed variables to cfg/config.cfg."}, {"toggle", "toggle <var> [values...]: steps a variable through values (default 0 and 1)."},
        {"increment", "increment <var> <step> [min] [max]: adds a step, kept within bounds."}, {"version", "The engine build."}};
    int i = 0; for (auto& c : all) commands_[c.name] = {c.name, c.help, i++};
    variable("console_filter", "", "Show only console lines containing this text (empty: all).");
}
void Console::command(const std::string& name, const std::string& help) { commands_[low(name)] = {name, help, -1}; }
void Console::variable(const std::string& name, const std::string& def, const std::string& help) { variables_[low(name)] = {name, def, help, def}; }
const std::string* Console::get(const std::string& name) const { auto v = variables_.find(low(name)); return v == variables_.end() ? nullptr : &v->second.value; }
bool Console::set(const std::string& name, const std::string& value) { auto v = variables_.find(low(name)); if (v == variables_.end()) return false; v->second.value = value; return true; }
void Console::change(Variable& v, const std::string& value) { v.value = value; Happened h; h.what = CHANGED; h.name = v.name; h.line = value; news_.push_back(std::move(h)); }

// ------------------------------------------------------------------ what a line means
void Console::line(const std::string& text, std::deque<std::string>& into) const {
    std::string cur; bool quote = false;
    for (char c : text) { if (c == '"') quote = !quote; if (c == ';' && !quote) { into.push_back(cur); cur.clear(); } else cur += c; }
    into.push_back(cur);
}
uint32_t Console::run(const std::string& text, bool typed) {
    uint32_t mark = static_cast<uint32_t>(frames_.size());
    if (typed) {
        print("] " + text, ECHOED); std::string t = trim(text);
        if (!t.empty() && (history_.empty() || history_.back() != text)) { history_.push_back(text); if (history_.size() > HISTORY) history_.erase(history_.begin()); }
        historyAt_ = -1;
    }
    if (frames_.size() >= DEEP) { print("alias recursion", BAD); return mark; }
    frames_.emplace_back(); line(text, frames_.back()); return mark;
}
uint32_t Console::key(const std::string& name) { auto b = binds_.find(low(name)); return b == binds_.end() ? static_cast<uint32_t>(frames_.size()) : run(std::string(b->second), false); }
uint32_t Console::startup() {
    uint32_t mark = static_cast<uint32_t>(frames_.size()); std::deque<std::string> all; for (const char* f : {"config.cfg", "autoexec.cfg"}) exec(f, all, true);
    if (!all.empty() && frames_.size() < DEEP) frames_.push_back(std::move(all)); return mark;
}
bool Console::next(uint32_t mark, Happened& out) {
    for (;;) {
        if (!news_.empty()) { out = std::move(news_.front()); news_.pop_front(); return true; }
        if (frames_.size() <= mark) { out = {}; return false; }
        if (frames_.back().empty()) { frames_.pop_back(); continue; }
        std::string part = std::move(frames_.back().front()); frames_.back().pop_front(); auto a = words(part); if (a.empty()) continue;
        std::string name = low(a[0]); part = trim(part);
        if (auto al = aliases_.find(name); al != aliases_.end()) { run(std::string(al->second), false); continue; }
        if (auto c = commands_.find(name); c != commands_.end()) {
            Happened h; h.name = c->second.name; h.line = part;
            if (c->second.own < 0) { h.what = COMMAND; h.args = std::move(a); out = std::move(h); return true; }
            own(c->second.own, a); h.what = RAN; news_.push_back(std::move(h)); continue;
        }
        if (auto v = variables_.find(name); v != variables_.end()) {
            Variable& x = v->second;
            if (a.size() == 1) { print("\"" + x.name + "\" = \"" + x.value + "\" (default \"" + x.def + "\")", PLAIN); print(" - " + x.help, DIM); }
            else { change(x, join(a, 1)); Happened h; h.what = RAN; h.name = x.name; h.line = part; news_.push_back(std::move(h)); }
            continue;
        }
        print("Unknown command \"" + a[0] + "\"" + suggestion(name), WARN);
    }
}

// ------------------------------------------------------------------ the engine's own commands
void Console::own(int which, const std::vector<std::string>& a) {
    auto row = [&](const Command& c) { print(pad(c.name, 22) + " " + c.help, PLAIN); };
    auto value = [&](const Variable& v, uint32_t color) { print(pad(v.name, 22) + " = " + pad(v.value, 8) + " " + v.help, color); };
    auto var = [&]() -> Variable* { if (a.size() < 2) return nullptr; auto v = variables_.find(low(a[1])); return v == variables_.end() ? nullptr : &v->second; };
    switch (which) {
        case HELP: {
            if (a.size() < 2) { print("'commands' lists the commands, 'vars' the variables, 'find <text>' searches both. Tab completes.", PLAIN); return; }
            std::string n = low(a[1]); auto c = commands_.find(n); auto v = variables_.find(n); auto al = aliases_.find(n);
            if (c != commands_.end()) print(c->second.name + ": " + c->second.help, PLAIN);
            else if (v != variables_.end()) print(v->second.name + " = \"" + v->second.value + "\" (default \"" + v->second.def + "\"): " + v->second.help, PLAIN);
            else if (al != aliases_.end()) print(n + " is an alias for: " + al->second, PLAIN);
            else print("No such command or variable: " + a[1] + suggestion(n), WARN);
            return;
        }
        case COMMANDS: for (auto& c : commands_) row(c.second); print(std::to_string(commands_.size()) + " commands", DIM); return;
        case VARS: for (auto& v : variables_) value(v.second, PLAIN); print(std::to_string(variables_.size()) + " variables", DIM); return;
        case FIND: {
            if (a.size() < 2) return; std::string t = low(join(a, 1)); auto has = [&](const std::string& s) { return low(s).find(t) != std::string::npos; };
            for (auto& c : commands_) if (has(c.second.name) || has(c.second.help)) row(c.second);
            for (auto& v : variables_) if (has(v.second.name) || has(v.second.help)) value(v.second, ECHOED);
            return;
        }
        case ECHO: print(join(a, 1), PLAIN); return;
        case CLEAR: lines_.clear(); scroll_ = 0; return;
        case ALIAS:
            if (a.size() < 2) { for (auto& e : aliases_) print(e.first + " = " + e.second, PLAIN); return; }
            if (a.size() < 3) aliases_.erase(low(a[1])); else aliases_[low(a[1])] = join(a, 2);
            return;
        case BIND: {
            if (a.size() < 2) return; std::string k = low(a[1]);
            if (a.size() < 3) { auto b = binds_.find(k); print(k + " = " + (b == binds_.end() ? "(nothing)" : b->second), PLAIN); } else binds_[k] = join(a, 2);
            return;
        }
        case UNBIND: if (a.size() > 1) binds_.erase(low(a[1])); return;
        case UNBINDALL: binds_.clear(); return;
        case LISTBINDS: for (auto& e : binds_) print(e.first + " = " + e.second, PLAIN); return;
        case EXEC: {
            if (a.size() < 2) return; if (frames_.size() >= DEEP) { print("alias recursion", BAD); return; }
            std::deque<std::string> all; exec(a[1], all, false); frames_.push_back(std::move(all)); return;
        }
        case WRITECONFIG: writeConfig(); return;
        case TOGGLE: {
            Variable* v = var(); if (v == nullptr) { print("Usage: toggle <var> [values...]", WARN); return; }
            std::vector<std::string> vals(a.begin() + 2, a.end()); if (vals.empty()) vals = {"0", "1"};
            size_t at = 0; for (size_t i = 0; i < vals.size(); i++) if (vals[i] == v->value) { at = (i + 1) % vals.size(); break; }
            change(*v, vals[at]); print(v->name + " = " + v->value, PLAIN); return;
        }
        case INCREMENT: {
            Variable* v = var(); if (v == nullptr || a.size() < 3) { print("Usage: increment <var> <step> [min] [max]", WARN); return; }
            float x = number(v->value, 0, 0) + number(a[2], 0, 0); if (a.size() > 3) x = std::max(number(a[3], x, 0), x); if (a.size() > 4) x = std::min(number(a[4], x, 0), x);
            change(*v, shown(x)); print(v->name + " = " + v->value, PLAIN); return;
        }
        case VERSION: print(name_, PLAIN); if (!version_.empty()) print(version_, DIM); return;
        default: return;
    }
}
void Console::exec(const std::string& file, std::deque<std::string>& into, bool quiet) {
    std::string f = file.size() > 4 && low(file.substr(file.size() - 4)) == ".cfg" ? file : file + ".cfg"; auto p = std::filesystem::u8path(folder_) / std::filesystem::u8path(f);
    std::ifstream in(p, std::ios::binary); if (!in) { if (!quiet) print("couldn't exec " + p.u8string(), BAD); return; }
    std::string l; bool first = true; while (std::getline(in, l)) { if (first && l.compare(0, 3, "\xEF\xBB\xBF") == 0) l.erase(0, 3); first = false; l = trim(l); if (!l.empty() && l.compare(0, 2, "//") != 0) line(l, into); }
}
void Console::writeConfig() {
    std::error_code e; auto dir = std::filesystem::u8path(folder_); std::filesystem::create_directories(dir, e); auto p = dir / "config.cfg"; std::ostringstream o; o << "// written by writeconfig\n";
    for (auto& v : variables_) if (v.second.value != v.second.def) o << v.second.name << " \"" << v.second.value << "\"\n";
    for (auto& x : aliases_) o << "alias " << x.first << " \"" << x.second << "\"\n";
    for (auto& x : binds_) o << "bind " << x.first << " \"" << x.second << "\"\n";
    std::ofstream out(p, std::ios::binary | std::ios::trunc); out << o.str(); out.flush();
    if (out) print("Wrote " + p.u8string(), GOOD); else print("couldn't write config: " + p.u8string(), BAD);
}
void Console::print(const std::string& text, uint32_t color) {
    size_t at = 0; for (;;) { size_t n = text.find('\n', at); lines_.push_back({text.substr(at, n == std::string::npos ? n : n - at), color}); if (lines_.size() > SCROLLBACK) lines_.pop_front(); if (n == std::string::npos) break; at = n + 1; if (at == text.size()) break; }
    scroll_ = 0;
}

// ------------------------------------------------------------------ the prompt
void Console::toggle() { open_ = !open_; if (open_) { input_.clear(); historyAt_ = -1; } }
uint32_t Console::input(const std::string& typed, uint32_t keys, int page) {
    uint32_t mark = static_cast<uint32_t>(frames_.size());
    for (char c : typed) if (c != '`' && c != '~' && static_cast<unsigned char>(c) >= 32 && input_.size() < LONGEST) input_ += c;
    if (keys & BACKSPACE) chop(input_);
    if ((keys & UP) && !history_.empty()) { historyAt_ = historyAt_ < 0 ? static_cast<int>(history_.size()) - 1 : std::max(0, historyAt_ - 1); input_ = history_[static_cast<size_t>(historyAt_)]; }
    if ((keys & DOWN) && historyAt_ >= 0) { historyAt_++; if (historyAt_ < static_cast<int>(history_.size())) input_ = history_[static_cast<size_t>(historyAt_)]; else { input_.clear(); historyAt_ = -1; } }
    if (keys & TAB) complete();
    if (page != 0) scroll_ = std::clamp(scroll_ + page * 10, 0, std::max(0, static_cast<int>(lines_.size()) - 4));
    if (keys & ENTER) { std::string l; std::swap(l, input_); return run(l, true); }
    return mark;
}
std::vector<std::string> Console::names() const {
    std::vector<std::string> l; for (auto& c : commands_) l.push_back(c.first); for (auto& v : variables_) l.push_back(v.first); for (auto& a : aliases_) l.push_back(a.first);
    std::sort(l.begin(), l.end()); l.erase(std::unique(l.begin(), l.end()), l.end()); return l;
}
std::vector<std::string> Console::matches() const {
    std::vector<std::string> m; std::string s = low(trim(input_)); if (s.empty() || s.find(' ') != std::string::npos) return m; for (auto& n : names()) if (n.compare(0, s.size(), s) == 0) m.push_back(n); return m;
}
void Console::finish(const std::string& head, const std::vector<std::string>& hits, bool show) {
    if (hits.empty()) return; if (hits.size() == 1) { input_ = head + hits[0] + " "; return; }
    input_ = head + prefix(hits); if (show) { std::string s; for (size_t i = 0; i < hits.size() && i < 24; i++) { if (i) s += "  "; s += hits[i]; } print(s, DIM); }
}
void Console::complete() {
    size_t sp = input_.find(' '); if (sp == std::string::npos) { finish("", matches(), false); return; } if (sp == 0) return;
    // what comes after the name is the game's business: ask it
    offerHead_ = input_.substr(0, sp + 1); Happened h; h.what = OFFER; h.name = low(input_.substr(0, sp)); h.line = low(trim(input_.substr(sp + 1))); news_.push_back(std::move(h));
}
void Console::offered(const std::string& list) { std::vector<std::string> hits; std::istringstream in(list); std::string l; while (std::getline(in, l)) if (!l.empty()) hits.push_back(l); finish(offerHead_, hits, true); }
std::string Console::suggestion(const std::string& name) const { std::string best; int bd = 3; for (auto& c : names()) { int d = distance(c, name); if (d < bd) { bd = d; best = c; } } return best.empty() ? "" : " - did you mean '" + best + "'?"; }
std::string Console::text(Text what) const {
    std::string s; auto put = [&](const std::string& l) { s += l; s += '\n'; };
    switch (what) { case NAMES: for (auto& n : names()) put(n); break; case MATCHES: for (auto& n : matches()) put(n); break; case BINDS: for (auto& b : binds_) put(b.first + "\t" + b.second); break; case ALIASES: for (auto& b : aliases_) put(b.first + "\t" + b.second); break; case INPUT: return input_; }
    return s;
}

// ------------------------------------------------------------------ the window: drops down over the top of the screen
const std::vector<Console::Paint>& Console::view(float w, float h, float dt) {
    paint_.clear(); words_.clear(); dt = std::isfinite(dt) ? std::max(0.f, dt) : 0; slide_ += ((open_ ? 1.f : 0.f) - slide_) * std::min(1.f, dt * 14); if (slide_ < .01f) return paint_;
    blink_ = std::fmod(blink_ + dt, 1.f); float tall = h * .46f, top = -tall * (1 - slide_), row = 16, y = top + tall - 34 - row;
    auto box = [&](float x, float yy, float ww, float hh, uint32_t c) { paint_.push_back({x, yy, ww, hh, c, nullptr}); };
    auto say = [&](std::string s, float x, float yy, float size, uint32_t c) { words_.push_back(std::move(s)); paint_.push_back({x, yy, 0, size, c, words_.back().c_str()}); };
    box(0, top, w, tall, 0xE6101216); box(0, top + tall - 2, w, 2, 0xFF3A4048); std::string only = low(variables_["console_filter"].value);
    for (size_t i = static_cast<size_t>(scroll_); i < lines_.size() && y > top + 4; i++) { const Line& l = lines_[lines_.size() - 1 - i]; if (!only.empty() && low(l.text).find(only) == std::string::npos) continue; say(l.text, 12, y, 13, l.color); y -= row; }
    if (scroll_ > 0) say("^ ^ ^  (" + std::to_string(scroll_) + " lines below)  ^ ^ ^", w / 2 - 90, top + tall - 50, 11, DIM);
    float py = top + tall - 26; box(8, py - 3, w - 16, 22, 0xFF1C2026); say("] " + input_ + (blink_ < .5f ? "_" : ""), 14, py, 14, PLAIN);
    auto m = open_ ? matches() : std::vector<std::string>(); if (m.empty()) return paint_;
    size_t n = std::min<size_t>(10, m.size()); float my = top + tall + 4; box(14, my, 420, static_cast<float>(n) * 17 + 6, 0xF0181B20);
    for (size_t i = 0; i < n; i++) { auto v = variables_.find(m[i]); bool is = v != variables_.end(); say(is ? m[i] + "  " + v->second.value : m[i], 20, my + 3 + static_cast<float>(i) * 17, 13, is ? ECHOED : PLAIN); }
    return paint_;
}

}  // namespace astratto
