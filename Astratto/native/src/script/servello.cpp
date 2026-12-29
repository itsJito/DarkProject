#include "script/servello.h"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstring>

namespace astratto {
namespace {

float asFloat(uint32_t b) { float f; std::memcpy(&f, &b, 4); return f; }
uint32_t bitsOf(float f) { uint32_t b; std::memcpy(&b, &f, 4); return b; }
double number(Servello::Value v) { return v.kind == Servello::FLOAT ? static_cast<double>(asFloat(v.bits)) : static_cast<double>(static_cast<int32_t>(v.bits)); }

uint32_t crc32(const uint8_t* d, size_t n) {
    uint32_t c = 0xffffffffu;
    for (size_t i = 0; i < n; i++) { c ^= d[i]; for (int k = 0; k < 8; k++) c = c >> 1 ^ (c & 1 ? 0xedb88320u : 0u); }
    return ~c;
}

/** Real UTF-8 or not: Python won't read anything else, so this one can't either. */
bool utf8(const uint8_t* s, size_t n) {
    for (size_t i = 0; i < n;) {
        uint8_t c = s[i]; size_t more = c < 0x80 ? 0 : c >= 0xC2 && c < 0xE0 ? 1 : (c & 0xF0) == 0xE0 ? 2 : c >= 0xF0 && c < 0xF5 ? 3 : 9;
        if (more == 9 || i + more >= n) return false;
        for (size_t k = 1; k <= more; k++) if ((s[i + k] & 0xC0) != 0x80) return false;
        if (more > 1 && ((c == 0xE0 && s[i + 1] < 0xA0) || (c == 0xED && s[i + 1] > 0x9F) || (c == 0xF0 && s[i + 1] < 0x90) || (c == 0xF4 && s[i + 1] > 0x8F))) return false;
        i += more + 1;
    }
    return true;
}

/** Reads what's there and nothing past it. Once it's come up short it stays short. */
struct Reader {
    const uint8_t* p; size_t n, at = 0; bool ok = true;
    uint32_t take(int bytes) {
        if (!ok || n - at < static_cast<size_t>(bytes)) { ok = false; return 0; }
        uint32_t v = 0; for (int i = 0; i < bytes; i++) v |= static_cast<uint32_t>(p[at + i]) << 8 * i;
        at += bytes; return v;
    }
    std::string word() {
        uint32_t len = take(2); if (!ok || n - at < len || !utf8(p + at, len)) { ok = false; return {}; }
        std::string s(reinterpret_cast<const char*>(p + at), len); at += len; return s;
    }
};
std::string small(std::string s) { for (char& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c))); return s; }
void give(std::vector<uint8_t>& o, uint32_t v, int bytes) { for (int i = 0; i < bytes; i++) o.push_back(static_cast<uint8_t>(v >> 8 * i)); }
void give(std::vector<uint8_t>& o, const std::string& s) { give(o, static_cast<uint32_t>(s.size()), 2); o.insert(o.end(), s.begin(), s.end()); }

}  // namespace

bool Servello::load(const uint8_t* d, size_t bytes) {
    *this = Servello();
    if (d == nullptr || bytes < 26 || std::memcmp(d, "ASK2", 4) != 0) { error_ = "that's not an .ask file"; return false; }
    Reader r{d, bytes, 4}; crc_ = r.take(4);
    if (crc32(d + 8, bytes - 8) != crc_) { error_ = "the file's damaged"; return false; }
    uint32_t nv = r.take(2), nt = r.take(2), nl = r.take(2), nf = r.take(2), most = r.take(2), nn = r.take(4), size = r.take(4);
    for (uint32_t i = 0; r.ok && i < nv; i++) names_.push_back(r.word());
    for (uint32_t i = 0; r.ok && i < nt; i++) texts_.push_back(r.word());
    for (uint32_t i = 0; r.ok && i < nl; i++) { uint32_t at = r.take(4), m = r.take(1); labels_.push_back({r.word(), at}); if (m) missions_.push_back(labels_.back().name); }
    for (uint32_t i = 0; r.ok && i < nf; i++) files_.push_back(r.word());
    for (uint32_t i = 0; r.ok && i < nn; i++) { uint32_t at = r.take(4); uint16_t f = static_cast<uint16_t>(r.take(2)); lines_.push_back({at, f, r.take(4)}); }
    if (!r.ok || bytes - r.at != size || most > LOCALS) { *this = Servello(); error_ = "the file's damaged"; return false; }
    most_ = most; code_.assign(d + r.at, d + bytes); vars_.resize(names_.size()); return true;
}

// capitals don't matter in the language, so they don't matter to whoever starts a script by name either
const Servello::Label* Servello::label(const std::string& n) const {
    auto low = [](char c) { return c >= 'A' && c <= 'Z' ? static_cast<char>(c + 32) : c; };
    for (auto& l : labels_) if (std::equal(l.name.begin(), l.name.end(), n.begin(), n.end(), [&](char a, char b) { return low(a) == low(b); })) return &l;
    return nullptr;
}

std::string Servello::where(uint32_t pc) const {
    const Line* hit = nullptr;
    for (auto& l : lines_) { if (l.at > pc) break; hit = &l; }
    return hit == nullptr || hit->file >= files_.size() ? "?" : files_[hit->file] + ":" + std::to_string(hit->line);
}

Servello::Thread Servello::fresh(uint32_t id, const std::string& n, uint32_t pc) const {
    Thread t; t.id = id; t.label = n; t.name = small(n); t.pc = pc; t.own.resize(TIMERS + most_); return t;
}

uint32_t Servello::start(const std::string& n) {
    const Label* l = label(n); if (l == nullptr || threads_.size() >= SCRIPTS) return 0;
    Thread t = fresh(next_++, n, l->at); t.held = true; threads_.push_back(std::move(t)); return threads_.back().id;
}

bool Servello::stop(uint32_t id) {
    for (int i = 0; i < static_cast<int>(threads_.size()); i++) {
        if (threads_[i].id != id) continue;
        threads_.erase(threads_.begin() + i);
        if (i == cur_) { pending_ = false; steps_ = 0; } else if (i < cur_) cur_--;
        return true;
    }
    return false;
}

void Servello::advance(uint32_t ms) {
    pending_ = false; clock_ += ms; tick_ = ms;                                              // never answered: same as HOLD
    for (auto& t : threads_) { 
        t.wait = t.wait > ms ? t.wait - ms : 0; t.held = false;
        for (int i = 0; i < TIMERS; i++) t.own[i] = {INT, (t.own[i].kind == INT ? t.own[i].bits : 0) + ms};
    }
    cur_ = 0; steps_ = 0;
}

uint32_t Servello::interrupt() {
    uint32_t n = 0;
    for (int i = static_cast<int>(threads_.size()) - 1; i >= 0; i--) {
        Thread& t = threads_[i]; if (!t.mission || t.cut) continue;
        n++; if (i == cur_) pending_ = false;
        if (t.stack.empty()) { stop(t.id); continue; }                           // nowhere to go back to
        t.pc = t.stack.front(); t.stack.clear(); t.wait = 0; t.left = 0; t.cut = t.held = true;
    }
    return n;
}

bool Servello::reply(Answer a, const Value* give, uint32_t gives) {
    if (!pending_) return false;
    pending_ = false; Thread& t = threads_[cur_];
    if (a == HOLD) { t.held = true; return true; }
    for (uint32_t i = 0; i < outc_ && i < gives; i++) if (give[i].kind == INT || give[i].kind == FLOAT) put(t, outs_[i], give[i]);   // step() looked, they're all somewhere real
    t.pc = after_; asked(t, (a == YES) != negate_); return true;
}

bool Servello::run(Happened& out) {
    out = Happened(); if (pending_) return false;
    while (cur_ >= 0 && cur_ < static_cast<int>(threads_.size())) {
        if (threads_[cur_].wait > 0 || threads_[cur_].held) { cur_++; steps_ = 0; continue; }
        try { step(threads_[cur_], out); }
        catch (const Oops& e) {
            Thread& t = threads_[cur_]; error_ = where(t.pc) + ": " + e.what;
            out = Happened(); out.what = FAULT; out.script = t.id; out.text = error_; threads_.erase(threads_.begin() + cur_); steps_ = 0;
        }
        if (out.what != IDLE) return true;
    }
    cur_ = -1; return true;
}

uint32_t Servello::read(const Thread& t, uint32_t pc, uint16_t& op, Value* args, uint32_t& argc) const {
    size_t n = code_.size(), at = pc; argc = 0;
    if (at + 2 > n) throw Oops{"ran off the end"};
    op = static_cast<uint16_t>(code_[at] | code_[at + 1] << 8); at += 2;
    for (;;) {
        if (at >= n) throw Oops{"ran off the end"};
        uint8_t k = code_[at++]; if (k == 0) return static_cast<uint32_t>(at);
        if (k == ARRAY) {                                                        // one of a row of them: which one gets settled right here
            if (at + 7 > n || argc == ARGS) throw Oops{"bad code"};
            auto two = [&](size_t i) { return static_cast<uint32_t>(code_[at + i] | code_[at + i + 1] << 8); };
            uint8_t how = code_[at]; uint32_t base = two(1), by = two(3), many = two(5); at += 7; if (how > 7) throw Oops{"bad code"};
            int32_t i = whole(t, {static_cast<uint8_t>(how & 2 ? LOCAL : VAR), by});
            if (i < 0 || i >= static_cast<int32_t>(many)) throw Oops{"there's no [" + std::to_string(i) + "], it's " + std::to_string(many) + " of them"};
            args[argc++] = {static_cast<uint8_t>(how & 1 ? how & 4 ? LOCAL_OUT : LOCAL : how & 4 ? VAR_OUT : VAR), base + static_cast<uint32_t>(i)}; continue;
        }
        int len = k == INT || k == FLOAT || k == LABEL ? 4 : k == VAR || k == TEXT || k == LOCAL || k == VAR_OUT || k == LOCAL_OUT ? 2 : 0;
        if (len == 0 || at + len > n || argc == ARGS) throw Oops{"bad code"};
        uint32_t v = 0; for (int i = 0; i < len; i++) v |= static_cast<uint32_t>(code_[at + i]) << 8 * i;
        args[argc++] = {k, v}; at += len;
    }
}

Servello::Value Servello::value(const Thread& t, const Value& a) const {
    if (a.kind == LOCAL) { if (a.bits >= t.own.size()) throw Oops{"bad code"}; return t.own[a.bits]; }
    if (a.kind == VAR) { if (a.bits >= vars_.size()) throw Oops{"bad code"}; return vars_[a.bits]; }
    if (a.kind == TEXT ? a.bits >= texts_.size() : a.kind != INT && a.kind != FLOAT) throw Oops{"bad code"};
    return a;
}
Servello::Value Servello::num(const Thread& t, const Value& a) const { Value v = value(t, a); if (v.kind == TEXT) throw Oops{"that's text, not a number"}; return v; }
int32_t Servello::whole(const Thread& t, const Value& a) const {
    Value v = num(t, a); if (v.kind == INT) return static_cast<int32_t>(v.bits);
    double d = number(v); return std::fabs(d) < 2147483648.0 ? static_cast<int32_t>(d) : 0;
}
void Servello::put(Thread& t, const Value& a, Value v) {
    if (a.kind == LOCAL) { if (a.bits >= t.own.size()) throw Oops{"bad code"}; t.own[a.bits] = v; return; }
    if (a.bits >= vars_.size()) throw Oops{"bad code"}; vars_[a.bits] = v;
}
uint32_t Servello::spot(const Value& a) const { if (a.bits >= code_.size()) throw Oops{"ran off the end"}; return a.bits; }
void Servello::asked(Thread& t, bool yes) {
    if (t.left == 0) { t.flag = yes; return; }
    t.acc = t.any ? t.acc || yes : t.acc && yes; if (--t.left == 0) t.flag = t.acc;
}

void Servello::step(Thread& t, Happened& out) {
    if (++steps_ > BUDGET) throw Oops{"going round and round without a wait"};
    uint16_t full = 0; Value a[ARGS]; uint32_t n = 0, next = read(t, t.pc, full, a, n);
    const uint16_t op = full & 0x7fff; const bool negate = (full & 0x8000) != 0;
    // what has to come with it; 0 takes a number or a variable
    auto need = [&](std::initializer_list<int> kinds) {
        if (kinds.size() != n) throw Oops{"bad code"};
        uint32_t i = 0; for (int k : kinds) { if (k != 0 && a[i].kind != k && !(k == VAR && a[i].kind == LOCAL)) throw Oops{"bad code"}; i++; }
    };
    if (op >= 0x100) {
        outc_ = 0;
        for (uint32_t i = 0; i < n; i++) {
            const Value& x = a[i];
            if ((x.kind == TEXT && x.bits >= texts_.size()) || (x.kind == VAR_OUT && x.bits >= vars_.size()) || (x.kind == LOCAL_OUT && x.bits >= t.own.size()) || x.kind == LABEL) throw Oops{"bad code"};
            if (x.kind == VAR_OUT || x.kind == LOCAL_OUT) { outs_[outc_++] = {static_cast<uint8_t>(x.kind == VAR_OUT ? VAR : LOCAL), x.bits}; out.args[i] = {OUT, 0}; }
            else out.args[i] = value(t, x);
        }
        out.what = CALL; out.script = t.id; out.op = op; out.argc = n; pending_ = true; negate_ = negate; after_ = next; return;
    }
    switch (op) {
        case 0x00: case 0x65: threads_.erase(threads_.begin() + cur_); steps_ = 0; return;
        case 0x01: need({0}); t.wait = static_cast<uint32_t>(std::max(1, whole(t, a[0]))); break;                  // wait 0 is one tick
        case 0x02: need({LABEL}); t.pc = spot(a[0]); return;
        case 0x4C: case 0x4D: need({LABEL}); t.pc = t.flag == (op == 0x4C) ? spot(a[0]) : next; return;
        case 0x04: need({VAR, 0}); put(t, a[0], value(t, a[1])); break;
        case 0x08: case 0x0C: case 0x10: case 0x14: {
            need({VAR, 0}); Value x = num(t, a[0]), y = num(t, a[1]);
            if (op == 0x14 && number(y) == 0) throw Oops{"divided by zero"};
            if (x.kind == INT && y.kind == INT) {
                int64_t p = static_cast<int32_t>(x.bits), q = static_cast<int32_t>(y.bits), v = op == 0x08 ? p + q : op == 0x0C ? p - q : op == 0x10 ? p * q : p / q;
                put(t, a[0], {INT, static_cast<uint32_t>(static_cast<uint64_t>(v))});
            } else {
                double p = number(x), q = number(y), v = op == 0x08 ? p + q : op == 0x0C ? p - q : op == 0x10 ? p * q : p / q;
                put(t, a[0], {FLOAT, bitsOf(static_cast<float>(v))});
            }
            break;
        }
        case 0x38: case 0x39: case 0x3A: case 0x3B: case 0x3C: case 0x3D: {
            need({0, 0}); Value p = value(t, a[0]), q = value(t, a[1]);
            if ((p.kind == TEXT) != (q.kind == TEXT) || (p.kind == TEXT && op > 0x39)) { asked(t, (op == 0x39) != negate); break; }   // a line's the same line or it isn't
            double x = number(p), y = number(q);
            bool yes = op == 0x38 ? x == y : op == 0x39 ? x != y : op == 0x3A ? x > y : op == 0x3B ? x < y : op == 0x3C ? x >= y : x <= y;
            asked(t, yes != negate); break;
        }
        case 0x78: case 0x7C: {                                                  // so much every fiftieth of a second, however long this tick was
            need({VAR, 0}); double x = number(num(t, a[0])), y = static_cast<double>(static_cast<float>(number(num(t, a[1])) * tick_ / 20));
            put(t, a[0], {FLOAT, bitsOf(static_cast<float>(op == 0x78 ? x + y : x - y))}); break;
        }
        case 0x92: need({VAR, 0}); put(t, a[0], {INT, static_cast<uint32_t>(whole(t, a[1]))}); break;
        case 0x93: need({VAR, 0}); put(t, a[0], {FLOAT, bitsOf(static_cast<float>(number(num(t, a[1]))))}); break;
        case 0x4F: {
            if (n == 0 || a[0].kind != LABEL) throw Oops{"bad code"};
            uint32_t at = spot(a[0]); Value hand[ARGS]; for (uint32_t i = 1; i < n; i++) hand[i - 1] = value(t, a[i]);
            if (threads_.size() >= SCRIPTS) throw Oops{"too many scripts at once"};
            if (n - 1 > most_) throw Oops{"nowhere to put what it got handed"};
            std::string who; for (auto& l : labels_) if (l.at == at) { who = l.name; break; }
            Thread s = fresh(next_++, who, at);
            for (uint32_t i = 1; i < n; i++) s.own[TIMERS + i - 1] = hand[i - 1];         // what it got handed
            s.held = true;                                                       // next tick: one that starts one that starts one never got out of here
            t.pc = next; threads_.push_back(std::move(s)); return;               // t's gone stale after that push, so nothing past it
        }
        case 0x50: need({LABEL}); if (t.stack.size() >= DEPTH) throw Oops{"gosub inside gosub, 16 deep"}; t.stack.push_back(next); t.pc = spot(a[0]); return;
        case 0x51: if (t.stack.empty()) throw Oops{"RETURN and nobody called"}; t.pc = t.stack.back(); t.stack.pop_back(); return;
        case 0x58: {
            need({VAR, 0, 0}); int64_t lo = whole(t, a[1]), hi = whole(t, a[2]); if (hi < lo) throw Oops{"random backwards"};
            rng_ ^= rng_ << 13; rng_ ^= rng_ >> 17; rng_ ^= rng_ << 5;
            put(t, a[0], {INT, static_cast<uint32_t>(static_cast<uint64_t>(lo + static_cast<int64_t>(rng_) % (hi - lo + 1)))}); break;
        }
        case 0x60: case 0x61: case 0x62:
            need({TEXT}); t.pc = next; if (a[0].bits >= texts_.size()) throw Oops{"bad code"};
            out.what = static_cast<Event>(op - 0x60 + BEGAN); out.script = t.id; out.text = texts_[a[0].bits]; t.mission = op == 0x60; return;
        case 0x66: need({}); asked(t, t.cut != negate); break;
        case 0x67: need({VAR}); put(t, a[0], {INT, clock_}); break;
        case 0x63: case 0x64: {
            need({TEXT}); t.pc = next; if (a[0].bits >= texts_.size()) throw Oops{"bad code"};
            const std::string& name = texts_[a[0].bits]; if (op == 0x63) { t.name = name; return; }
            for (int i = static_cast<int>(threads_.size()) - 1; i >= 0; i--) {   // t could be one of them, so that's the last anybody says about t
                if (threads_[i].name != name) continue;
                threads_.erase(threads_.begin() + i); if (i == cur_) steps_ = 0; else if (i < cur_) cur_--;
            }
            return;
        }
        case 0xD6: {
            need({INT}); int32_t m = static_cast<int32_t>(a[0].bits); bool any = m >= 21; if (any) m -= 20; if (m < 0 || m > 7) throw Oops{"bad code"};
            t.any = any; t.left = static_cast<uint8_t>(m + 1); t.acc = !any; break;
        }
        default: { char s[40]; std::snprintf(s, sizeof s, "no such command, %04X", op); throw Oops{s}; }
    }
    t.pc = next;
}

bool Servello::get(const std::string& n, Value& out) const { for (size_t i = 0; i < names_.size(); i++) if (names_[i] == n) { out = vars_[i]; return true; } return false; }
bool Servello::set(const std::string& n, Value v) {
    if (v.kind != INT && v.kind != FLOAT) return false;
    for (size_t i = 0; i < names_.size(); i++) if (names_[i] == n) { vars_[i] = v; return true; }
    return false;
}

std::vector<uint8_t> Servello::save() const {
    std::vector<uint8_t> o{'A', 'S', 'K', 'S'}; give(o, crc_, 4); give(o, rng_, 4); give(o, next_, 4); give(o, clock_, 4); give(o, static_cast<uint32_t>(vars_.size()), 2); give(o, static_cast<uint32_t>(threads_.size()), 2);
    for (size_t i = 0; i < vars_.size(); i++) { give(o, names_[i]); give(o, vars_[i].kind, 1); give(o, vars_[i].bits, 4); }
    for (auto& t : threads_) {
        give(o, t.id, 4); give(o, t.pc, 4); give(o, t.wait, 4); give(o, t.flag, 1); give(o, t.any, 1); give(o, t.left, 1); give(o, t.acc, 1); give(o, t.mission, 1); give(o, t.cut, 1);
        give(o, static_cast<uint32_t>(t.stack.size()), 1); for (uint32_t s : t.stack) give(o, s, 4); give(o, t.label); give(o, t.name);
        size_t n = t.own.size(); while (n > TIMERS && t.own[n - 1].kind == INT && t.own[n - 1].bits == 0) n--;   // most of them are still nothing
        give(o, static_cast<uint32_t>(n), 2); for (size_t i = 0; i < n; i++) { give(o, t.own[i].kind, 1); give(o, t.own[i].bits, 4); }
    }
    return o;
}

/** The same script: everybody carries on where they were. A changed one: the variables stay and the scripts start over. */
bool Servello::restore(const uint8_t* d, size_t bytes) {
    if (d == nullptr || bytes < 24 || std::memcmp(d, "ASKS", 4) != 0) { error_ = "that's not a saved script"; return false; }
    Reader r{d, bytes, 4}; uint32_t crc = r.take(4), rng = r.take(4), next = r.take(4), clock = r.take(4), nv = r.take(2), nt = r.take(2);
    std::vector<Value> vars(names_.size()); std::vector<Thread> threads; const bool same = crc == crc_;
    auto one = [&] {
        Value v; v.kind = static_cast<uint8_t>(r.take(1)); v.bits = r.take(4);
        if ((v.kind != INT && v.kind != FLOAT && v.kind != TEXT) || (v.kind == TEXT && same && v.bits >= texts_.size())) r.ok = false;
        return v.kind == TEXT && !same ? Value() : v;                            // a changed script counts its texts differently
    };
    for (uint32_t i = 0; r.ok && i < nv; i++) {
        std::string n = r.word(); Value v = one();
        for (size_t k = 0; r.ok && k < names_.size(); k++) if (names_[k] == n) vars[k] = v;
    }
    for (uint32_t i = 0; r.ok && i < nt; i++) {
        Thread t; t.id = r.take(4); t.pc = r.take(4); t.wait = r.take(4); t.flag = r.take(1) != 0; t.any = r.take(1) != 0; t.left = static_cast<uint8_t>(r.take(1)); t.acc = r.take(1) != 0; t.mission = r.take(1) != 0; t.cut = r.take(1) != 0;
        uint32_t n = r.take(1); if (n > DEPTH || t.left > 8 || i >= SCRIPTS) r.ok = false;
        for (uint32_t k = 0; r.ok && k < n; k++) t.stack.push_back(r.take(4));
        t.label = r.word(); t.name = r.word();
        uint32_t have = r.take(2); if (have < TIMERS || have > TIMERS + (same ? most_ : static_cast<uint32_t>(LOCALS))) r.ok = false;
        t.own.resize(TIMERS + (same ? most_ : static_cast<uint32_t>(LOCALS))); for (uint32_t k = 0; r.ok && k < have; k++) t.own[k] = one();
        if (!r.ok) break;
        if (!same) { const Label* l = label(t.label); if (l == nullptr) continue; t = fresh(t.id, t.label, l->at); }
        threads.push_back(std::move(t));
    }
    if (!r.ok) { error_ = "the saved script's damaged"; return false; }
    vars_ = std::move(vars); threads_ = std::move(threads); rng_ = rng ? rng : 1; next_ = next; clock_ = clock; cur_ = -1; pending_ = false; return true;
}

}  // namespace astratto
