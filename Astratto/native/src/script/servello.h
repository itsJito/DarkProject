// SERVELLO: runs main.ask, the bytecode KMPYLR writes. tools/askript/servello.py is the same machine in Python and
// tools/askript/test.py makes the two of them agree on every step, so whatever changes here changes there. - Hoodie
#pragma once
#include <cstdint>
#include <string>
#include <vector>

namespace astratto {

class Servello {
public:
    enum Kind : uint8_t { INT = 1, FLOAT = 2, VAR = 3, TEXT = 4, LABEL = 5, LOCAL = 6, VAR_OUT = 7, LOCAL_OUT = 8, ARRAY = 9, OUT = VAR };   // OUT: how the game sees an argument it's supposed to fill in
    enum Answer { NO = 0, YES = 1, HOLD = 2 };                                   // HOLD: not done yet, ask again next tick
    enum Event { IDLE = 0, CALL = 1, FAULT = 2, BEGAN = 3, ENDED = 4, FAILED = 5 };
    static constexpr int DEPTH = 16, BUDGET = 10000, SCRIPTS = 64, ARGS = 16, LOCALS = 1024, TIMERS = 2;

    struct Value { uint8_t kind = INT; uint32_t bits = 0; };                     // TEXT: which text
    /** TEXT in there too: a variable can hold a line. */
    struct Happened { Event what = IDLE; uint32_t script = 0, op = 0, argc = 0; Value args[ARGS]; std::string text; };

    /** The file, whole. False and error() when it isn't one, or it's damaged. */
    bool load(const uint8_t* data, size_t bytes);
    uint32_t start(const std::string& label);
    bool stop(uint32_t script);
    void advance(uint32_t ms);
    /** The player died or got arrested: missions go back to where their first GOSUB came from and get to clean up. How many did. */
    uint32_t interrupt();
    /** give: one for every argument that came out as OUT, in order. A kind that's no number leaves the variable alone. */
    bool reply(Answer a, const Value* give = nullptr, uint32_t gives = 0);
    /** Goes until somebody wants something from the game. False: the last one hasn't been answered. */
    bool run(Happened& out);
    bool get(const std::string& name, Value& out) const;
    bool set(const std::string& name, Value v);
    std::vector<uint8_t> save() const;
    bool restore(const uint8_t* data, size_t bytes);
    bool mission(uint32_t i, std::string& out) const { if (i >= missions_.size()) return false; out = missions_[i]; return true; }
    const std::string* text(uint32_t i) const { return i < texts_.size() ? &texts_[i] : nullptr; }
    const std::string& error() const { return error_; }
    void seed(uint32_t s) { rng_ = s ? s : 1; }

private:
    struct Label { std::string name; uint32_t at; };
    struct Line { uint32_t at; uint16_t file; uint32_t line; };
    struct Thread {
        uint32_t id = 0, pc = 0, wait = 0; std::string label, name; std::vector<uint32_t> stack;
        std::vector<Value> own;                                                  // TIMERA, TIMERB, and then whatever it declared
        bool flag = false, any = false, acc = false, held = false, mission = false, cut = false; uint8_t left = 0;
    };
    struct Oops { std::string what; };                                           // thrown and caught in run(), never leaves

    Thread fresh(uint32_t id, const std::string& label, uint32_t pc) const;
    void step(Thread& t, Happened& out);
    uint32_t read(const Thread& t, uint32_t pc, uint16_t& op, Value* args, uint32_t& argc) const;
    Value value(const Thread& t, const Value& a) const;
    Value num(const Thread& t, const Value& a) const;                            // value(), and it had better be a number
    int32_t whole(const Thread& t, const Value& a) const;
    void put(Thread& t, const Value& a, Value v);
    uint32_t spot(const Value& a) const;
    static void asked(Thread& t, bool yes);
    std::string where(uint32_t pc) const;
    const Label* label(const std::string& name) const;

    uint32_t clock_ = 0, tick_ = 0, most_ = 0, crc_ = 0, rng_ = 1, next_ = 1;
    std::vector<std::string> names_, texts_, files_, missions_;
    std::vector<Label> labels_; std::vector<Line> lines_; std::vector<uint8_t> code_; std::vector<Value> vars_;
    std::vector<Thread> threads_;
    int cur_ = -1, steps_ = 0;
    bool pending_ = false, negate_ = false; uint32_t after_ = 0;
    Value outs_[ARGS]; uint32_t outc_ = 0;                                       // where the answer to this one goes
    std::string error_;
};

}  // namespace astratto
