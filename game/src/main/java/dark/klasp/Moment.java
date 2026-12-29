package dark.klasp;

import dark.City;
import dark.role.Roles.Role;
import dark.social.Temperament;
import rpg.Rpg;
import rpg.ai.Brain;
import rpg.ai.Memory;
import rpg.ai.Npc;

/**
 * What anybody would bring up before hello. Walk up to someone covered in blood, in your pants, or while they're in
 * cuffs, and "Good to see you" is a bloody stupid thing for them to say. The first thing that's true and matters wins:
 * their own trouble, then yours, then what just happened round here.
 */
final class Moment {
    /** What kind of moment, whether it stops the conversation there, and which side of it they're on (moment.txt asks for the tag). */
    record Said(String what, boolean ends, String tag) {
        Said(String what, boolean ends) { this(what, ends, null); }
        String line(Rpg g, City city, Npc n) { return city.banter.line("moment." + what.replace(' ', '_'), n, city.banter.facts(n, g.player).with("tag", tag), true); }
        /** And the face that goes with saying it. */
        rpg.render.Faces.Mood face(Npc n) {
            boolean soft = Temperament.of(n).flee >= .6f;
            return switch (what) {
                case "in cuffs" -> soft ? rpg.render.Faces.Mood.SAD : rpg.render.Faces.Mood.ANGRY;
                case "on a raid", "with a prisoner" -> rpg.render.Faces.Mood.DETERMINED;
                case "by a fire", "running scared" -> rpg.render.Faces.Mood.TERRIFIED;
                case "just out of a window", "hurt" -> rpg.render.Faces.Mood.HURT;
                case "no clothes" -> soft ? rpg.render.Faces.Mood.EMBARRASSED : n.watch() ? rpg.render.Faces.Mood.SUSPICIOUS : rpg.render.Faces.Mood.SMUG;
                case "wrong colours" -> rpg.render.Faces.Mood.FURIOUS;
                case "blood on you" -> soft ? rpg.render.Faces.Mood.AFRAID : rpg.render.Faces.Mood.DISGUSTED;
                case "you're hurt" -> soft ? rpg.render.Faces.Mood.SURPRISED : rpg.render.Faces.Mood.SAD;
                case "saw a killing" -> soft ? rpg.render.Faces.Mood.CRYING : rpg.render.Faces.Mood.SAD;
                case "soaked" -> rpg.render.Faces.Mood.LAUGHING;
                default -> rpg.render.Faces.Mood.SUSPICIOUS;
            };
        }
    }
    private Moment() {}

    static Said of(Rpg g, City city, Npc n) {
        boolean cop = n.watch(), medic = n.role == Npc.Role.MEDIC;
        var p = g.player;
        Temperament t = Temperament.of(n);
        boolean soft = t.flee >= .6f;

        // --- them
        if (g.law.inCustody(n) || n.restraint == rpg.actor.Actor.CUFFED)
            return new Said("in cuffs", true);
        if (cop && city.raids.armed(n)) return new Said("on a raid", true);
        if (cop && n.restraint != 0) return new Said("with a prisoner", true);
        if (n.observedFire != null) return new Said("by a fire", true);
        if (city.windows.out(n)) return new Said("just out of a window", true);
        if (n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.HIDE) return new Said("running scared", true);
        if (!cop && city.apprehension.cases.containsKey(n.id)) return new Said("wanted", true);
        if (n.hp < n.maxHp() * .5f) return new Said("hurt", false);

        // --- you
        if (p.hp < p.maxHp() * .45f) return new Said("you're hurt", false);
        if (p.bloodied >= .3f) return new Said("blood on you", soft);
        if (city.wardrobe.worn("top") == null && city.wardrobe.worn("legs") == null && city.wardrobe.worn("outer") == null)
            return new Said("no clothes", false);
        Role gang = dark.ai.GangTalk.crew(g, n);
        if (gang != null) {
            boolean rival = false;
            for (String slot : new String[]{"top", "outer", "hat", "mask"}) { var w = city.wardrobe.worn(slot); if (w != null && w.sku.startsWith(gang == Role.KINFOLK ? "demonios_" : "kinfolk_")) rival = true; }
            if (rival) return new Said("wrong colours", true);
        }
        if (!cop && city.enforcement.stars() >= 2) return new Said("you're wanted", soft);

        // --- round here, just now
        if (city.compounds.fresh()) {
            var op = city.compounds.last; var h = op.hit;
            boolean took = h.taken > 0;
            var mine = city.roles.crew(n.id);
            if (h.crew.contains(n.id)) return new Said("after a job", true, took ? "took" : "nothing");
            if (mine != null && mine.role == op.operator) return new Said("after a hit", true, took ? "lost_it" : "held_it");
            if (h.solo && n.distTo(op.site.cx(), op.site.cz()) < 60) {
                if (cop) return new Said("after a hit", false, "alone");
                return new Said("after a hit", false, "alone");
            }
            if (cop) { if (n.distTo(op.site.cx(), op.site.cz()) < 60) return new Said("after a hit", false, "crews"); }
            else if (n.distTo(op.site.cx(), op.site.cz()) < 60) return new Said("after a hit", false, "crews");
        }
        if (city.raids.fresh()) {
            var r = city.raids.last;
            if (cop && (r.tactical.contains(n.id) || r.patrol.contains(n.id))) return new Said("after a raid", false, r.packages > 0 ? "full" : "empty");
            if (gang != null && city.life.motives.stress(n) > .05f) return new Said("after a raid", true, "ours");
        }
        if (!cop) for (Memory m : n.memories) {
            if (!m.witnessed() || g.state.minutes - m.minutes > 90 || m.subject == city.me) continue;
            if (m.kind.equals("MURDER")) return new Said("saw a killing", false);
            if (m.kind.equals("ARMED_ASSAULT")) return new Said("saw a gun", false);
            if (m.kind.equals("RAID")) return new Said("saw a raid", false);
            if (m.kind.equals("SEEN_ARREST") || m.kind.equals("IMPRISONED")) return new Said("saw an arrest", false);
        }
        if (p.wet > .6f && n.rainCover < .2f && (g.timeSystem.weather == null || g.timeSystem.weather.rain < .2f))
            return new Said("soaked", false);
        return null;
    }
}
