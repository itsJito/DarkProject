// The developer console. All of it: what there is to type, what a line means, the history, the scripts, and where every
// letter goes on the screen. It never calls the game. The game says which commands are its own, and picks them up here
// when somebody types one, the same deal SERVELLO has.
#pragma once
#include <cstdint>
#include <deque>
#include <map>
#include <string>
#include <vector>

namespace astratto {

class Console {
public:
    enum Event : uint32_t { IDLE = 0, COMMAND, CHANGED, RAN, OFFER };
    enum Text : uint32_t { NAMES = 0, MATCHES, BINDS, ALIASES, INPUT };
    enum Key : uint32_t { ENTER = 1, BACKSPACE = 2, UP = 4, DOWN = 8, TAB = 16 };
    static constexpr uint32_t PLAIN = 0xFFE6E6E0, ECHOED = 0xFFB8C8D8, WARN = 0xFFFFB050, BAD = 0xFFFF6A5A, GOOD = 0xFF9AE07A, DIM = 0xFF9A9A94;
    struct Happened { Event what = IDLE; std::string name, line; std::vector<std::string> args; };
    struct Line { std::string text; uint32_t color; };
    /** One thing to paint: a box when text is null, words when it isn't. */
    struct Paint { float x, y, w, h; uint32_t color; const char* text; };

    Console(std::string name, std::string version);
    void command(const std::string& name, const std::string& help);
    void variable(const std::string& name, const std::string& def, const std::string& help);
    const std::string* get(const std::string& name) const;
    bool set(const std::string& name, const std::string& value);
    void folder(const std::string& path) { folder_ = path; }
    /** Lines it up. Then next(mark) until it's IDLE. Returns the mark. */
    uint32_t run(const std::string& line, bool typed);
    uint32_t key(const std::string& name);
    uint32_t startup();
    uint32_t input(const std::string& typed, uint32_t keys, int page);
    bool next(uint32_t mark, Happened& out);
    /** What an OFFER could be finished with, one a line. */
    void offered(const std::string& list);
    void print(const std::string& text, uint32_t color);
    void toggle();
    bool open() const { return open_; }
    uint32_t lines() const { return static_cast<uint32_t>(lines_.size()); }
    const Line* line(uint32_t back) const { return back < lines_.size() ? &lines_[lines_.size() - 1 - back] : nullptr; }
    std::string text(Text what) const;
    const std::vector<Paint>& view(float w, float h, float dt);

private:
    struct Command { std::string name, help; int own = -1; };
    struct Variable { std::string name, def, help, value; };
    std::map<std::string, Command> commands_;
    std::map<std::string, Variable> variables_;
    std::map<std::string, std::string> aliases_, binds_;
    std::vector<std::string> history_;
    std::vector<std::deque<std::string>> frames_;
    std::deque<Happened> news_;
    std::deque<Line> lines_;
    std::string name_, version_, folder_ = "cfg", input_, offerHead_;
    int historyAt_ = -1, scroll_ = 0;
    bool open_ = false;
    float slide_ = 0, blink_ = 0;
    std::vector<Paint> paint_;
    std::deque<std::string> words_;

    void own(int which, const std::vector<std::string>& a);
    void line(const std::string& text, std::deque<std::string>& into) const;
    void exec(const std::string& file, std::deque<std::string>& into, bool quiet);
    void writeConfig();
    void complete();
    void finish(const std::string& head, const std::vector<std::string>& hits, bool show);
    std::vector<std::string> names() const;
    std::vector<std::string> matches() const;
    std::string suggestion(const std::string& name) const;
    void change(Variable& v, const std::string& value);
};

}  // namespace astratto
