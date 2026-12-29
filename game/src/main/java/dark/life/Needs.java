package dark.life;

import dark.City;
import dark.Data;
import dark.item.CityItems;
import java.util.LinkedHashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.item.ItemDef;

/**
 * The player's needs: hunger, satisfied only by eating real food; rest, the need for sleep over time, restored
 * by sleeping; and fatigue, from being up and from exertion, which only a bed takes off. Neglect never kills:
 * past three quarters your wind comes back slower, and the critical states are announced once each time they are reached.
 */
public final class Needs {
    private final Rpg g;
    private final City city;
    /** 0 = satisfied, 1 = critical. */
    public float hunger, rest, fatigue;
    public final float hungerRate, restRate, tireRate, sprintRate, sleepRate, critical;
    /** What a decent meal still helps along, and for how long (s). Same again starts the clock over, it doesn't stack. Nice try, Chris. */
    private final Map<Character, Float> helped = new LinkedHashMap<>();
    private static final float HELP = 120, MORE = 1.1f;
    private boolean hungerWarned, restWarned, fatigueWarned;
    public long mealsEaten;

    public Needs(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("needs");
        hungerRate = (float) Data.num(m, "hungerPerGameHour", 0.03125); restRate = (float) Data.num(m, "restPerGameHour", 0.05);
        sprintRate = (float) Data.num(m, "fatiguePerSprintSecond", 0.001); tireRate = (float) Data.num(m, "fatiguePerGameHour", 0.025); sleepRate = (float) Data.num(m, "sleepPerGameHour", 0.25);
        critical = (float) Data.num(m, "critical", 0.75);
    }

    public void update(float dt) {
        var p = g.player;
        if (!p.alive) return;
        float hours = (float) (dt * g.minuteRate() / 60.0);
        hunger = clamp(hunger + hungerRate * hours);
        rest = clamp(rest + restRate * hours);
        boolean sprinting = p.grounded && Math.hypot(p.vx, p.vz) > g.cfg.jogSpeed + 0.4f;
        fatigue = clamp(fatigue + tireRate * hours + (sprinting ? sprintRate * dt : 0));
        helped.replaceAll((k, left) -> left - dt); helped.values().removeIf(left -> left <= 0);
        warn();
    }

    /** What it does to your wind: hungry or worn out is one, no sleep is another, and a coffee helps. */
    public float wind() { return (hunger >= critical || fatigue >= critical ? .75f : 1) * (rest >= critical ? .75f : 1) * help('s'); }
    public float help(char what) { return helped.containsKey(what) ? MORE : 1; }

    private void warn() {
        if (hunger >= critical && !hungerWarned) { hungerWarned = true; city.notices.critical("Starving: eat something"); }
        if (hunger < critical - 0.1f) hungerWarned = false;
        if (rest >= critical && !restWarned) { restWarned = true; city.notices.critical("Exhausted: get some sleep"); }
        if (rest < critical - 0.1f) restWarned = false;
        if (fatigue >= critical && !fatigueWarned) { fatigueWarned = true; city.notices.critical("Worn out: catch your breath"); }
        if (fatigue < critical - 0.2f) fatigueWarned = false;
    }

    /** Down to the last bite: hunger, wind, Focus if you've learned it, and whatever it keeps helping. */
    public void ate(ItemDef food) {
        float n = CityItems.NUTRITION.getOrDefault(food.id, food.heal > 0 ? Math.min(0.4f, food.heal * 0.05f) : 0.05f);
        hunger = clamp(hunger - n);
        var m = CityItems.meal(food); var p = g.player; p.stamina = Math.min(p.maxStamina(), p.stamina + p.maxStamina() * m.stamina() / 100);
        if (city.focus.unlocked) city.focus.meter = Math.min(dark.combat.Focus.MAX, city.focus.meter + m.focus());
        for (char k : m.helps().toCharArray()) if (k != 'f' || city.focus.unlocked) helped.put(k, HELP);
        mealsEaten++;
        g.state.commit("Ate", g.player.id, 0, dark.world.DevCity.CITY, 0, food.name + String.format(" hunger %.0f%%", hunger * 100));
        city.say("You have the " + food.name.toLowerCase() + ". " + (hunger < 0.2f ? "You feel full." : hunger < 0.5f ? "That takes the edge off." : "You could still eat."));
    }

    /** Game time slept: both come off, a quarter an hour, and hunger doesn't sleep. */
    public void slept(double minutes) {
        rest = clamp(rest - (float) (minutes / 60.0) * sleepRate);
        fatigue = clamp(fatigue - (float) (minutes / 60.0) * sleepRate);
        hunger = clamp(hunger + hungerRate * (float) (minutes / 60.0));
    }
    /** Game time skipped while awake (not sleeping): the needs grow by it. */
    public void passed(double minutes) {
        hunger = clamp(hunger + hungerRate * (float) (minutes / 60.0));
        rest = clamp(rest + restRate * (float) (minutes / 60.0)); fatigue = clamp(fatigue + tireRate * (float) (minutes / 60.0));
    }

    public String label(float v) { return v < 0.25f ? "Fine" : v < 0.5f ? "Okay" : v < critical ? "Low" : "Critical"; }
    static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    public Map<String, Object> save() { Map<String, Object> m = new LinkedHashMap<>(); m.put("hunger", hunger); m.put("rest", rest); m.put("fatigue", fatigue); m.put("meals", mealsEaten); Map<String, Object> h = new LinkedHashMap<>(); helped.forEach((k, v) -> h.put(k.toString(), (double) v)); m.put("helped", h); return m; }
    public void load(Map<String, Object> m) {
        hunger = (float) Data.num(m, "hunger", 0); rest = (float) Data.num(m, "rest", 0); fatigue = (float) Data.num(m, "fatigue", 0); mealsEaten = Data.lng(m, "meals", 0);
        helped.clear(); if (m.get("helped") instanceof Map<?, ?> h) h.forEach((k, v) -> helped.put(k.toString().charAt(0), ((Number) v).floatValue()));
    }
}
