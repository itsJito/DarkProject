package dark.life;

import dark.City;
import dark.Data;
import dark.item.CityItems;
import java.util.LinkedHashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.item.ItemDef;

/**
 * The player's needs (GDD 5.3): hunger, satisfied only by eating real food; rest, the need for sleep over time, restored
 * by sleeping; and fatigue, short-term exertion from sprinting and work, which eases while resting. Neglect never kills:
 * it costs capability - stamina recovers slower when hungry, the legs tire when fatigued, a short temper when exhausted -
 * and the critical states are announced once each time they are reached.
 */
public final class Needs {
    private final Rpg g;
    private final City city;
    /** 0 = satisfied, 1 = critical. */
    public float hunger = 0.15f, rest = 0.1f, fatigue = 0f;
    public final float hungerRate, restRate, sprintRate, recoverRate, critical;
    private boolean hungerWarned, restWarned, fatigueWarned;
    public long mealsEaten;

    public Needs(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("needs");
        hungerRate = (float) Data.num(m, "hungerPerGameHour", 0.045); restRate = (float) Data.num(m, "restPerGameHour", 0.03);
        sprintRate = (float) Data.num(m, "fatiguePerSprintSecond", 0.006); recoverRate = (float) Data.num(m, "fatigueRecoverPerSecond", 0.004);
        critical = (float) Data.num(m, "critical", 0.8);
    }

    public void update(float dt) {
        var p = g.player;
        if (!p.alive) return;
        float hours = (float) (dt * g.minuteRate() / 60.0);
        hunger = clamp(hunger + hungerRate * hours);
        rest = clamp(rest + restRate * hours);
        boolean sprinting = p.grounded && Math.hypot(p.vx, p.vz) > g.cfg.jogSpeed + 0.4f;
        if (sprinting) fatigue = clamp(fatigue + sprintRate * dt);
        else fatigue = clamp(fatigue - recoverRate * dt * (Math.hypot(p.vx, p.vz) < 0.2 ? 2.2f : 1f));
        if (city.tasks.working()) fatigue = clamp(fatigue + 0.0012f * dt);
        // what neglect costs: stamina comes back slower hungry, runs out sooner tired, and exhaustion drags
        if (hunger >= critical && p.stamina > p.maxStamina() * 0.5f) p.stamina -= 0.4f * dt;
        if (fatigue >= critical || rest >= 0.95f) p.stamina = Math.max(0, p.stamina - 0.6f * dt);
        warn();
    }

    private void warn() {
        if (hunger >= critical && !hungerWarned) { hungerWarned = true; city.notices.critical("Very hungry. Get food."); }
        if (hunger < critical - 0.1f) hungerWarned = false;
        if (rest >= critical && !restWarned) { restWarned = true; city.notices.critical("You are exhausted and need sleep. A rented room's bed restores rest."); }
        if (rest < critical - 0.1f) restWarned = false;
        if (fatigue >= critical && !fatigueWarned) { fatigueWarned = true; city.notices.critical("You are worn out. Stop and catch your breath."); }
        if (fatigue < critical - 0.2f) fatigueWarned = false;
    }

    /** Something was eaten or drunk: the hunger it satisfies (coffee also eases tiredness a little). */
    public void ate(ItemDef food) {
        float n = CityItems.NUTRITION.getOrDefault(food.id, food.heal > 0 ? Math.min(0.4f, food.heal * 0.05f) : 0.05f);
        hunger = clamp(hunger - n);
        if (food == CityItems.COFFEE) rest = clamp(rest - 0.06f);
        mealsEaten++;
        g.state.commit("Ate", g.player.id, 0, dark.world.DevCity.CITY, 0, food.name + String.format(" hunger %.0f%%", hunger * 100));
        city.say("You have the " + food.name.toLowerCase() + ". " + (hunger < 0.2f ? "You feel full." : hunger < 0.5f ? "That takes the edge off." : "You could still eat."));
    }

    /** Game time slept: rest restored, fatigue gone, hunger grows by the time passed. */
    public void slept(double minutes) {
        rest = clamp(rest - (float) (minutes / 60.0) * 0.14f);
        fatigue = 0;
        hunger = clamp(hunger + hungerRate * (float) (minutes / 60.0) * 0.5f);
    }
    /** Game time skipped while awake (not sleeping): the needs grow by it. */
    public void passed(double minutes) {
        hunger = clamp(hunger + hungerRate * (float) (minutes / 60.0));
        rest = clamp(rest + restRate * (float) (minutes / 60.0));
    }

    public String label(float v) { return v < 0.25f ? "Fine" : v < 0.5f ? "Okay" : v < critical ? "Low" : "Critical"; }
    static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    public Map<String, Object> save() { Map<String, Object> m = new LinkedHashMap<>(); m.put("hunger", hunger); m.put("rest", rest); m.put("fatigue", fatigue); m.put("meals", mealsEaten); return m; }
    public void load(Map<String, Object> m) {
        hunger = (float) Data.num(m, "hunger", 0.15); rest = (float) Data.num(m, "rest", 0.1); fatigue = (float) Data.num(m, "fatigue", 0); mealsEaten = Data.lng(m, "meals", 0);
    }
}
