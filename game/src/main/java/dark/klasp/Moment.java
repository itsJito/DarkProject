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
    /** What kind of moment, whether it stops the conversation there, and the ways of putting it. */
    record Said(String what, boolean ends, String... lines) {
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
        boolean hard = t.fight >= .25f || t == Temperament.DEFIANT, soft = t.flee >= .6f;

        // --- them
        if (g.law.inCustody(n) || n.restraint == rpg.actor.Actor.CUFFED)
            return new Said("in cuffs", true, hard ? new String[]{"What are you looking at?", "Enjoying the show?", "Take a picture. It'll last longer."}
                    : new String[]{"I can't really talk right now.", "Tell my family where I am.", "This isn't what it looks like."});
        if (cop && city.raids.armed(n)) return new Said("on a raid", true, "Police operation. Get back.", "We're serving a warrant. Clear the area.", "Not safe here. Move along.");
        if (cop && n.restraint != 0) return new Said("with a prisoner", true, "Got my hands full here.", "Step back. I've got a prisoner.", "Not now. Give us some room.");
        if (n.observedFire != null) return new Said("by a fire", true, "There's a fire! Get out of here!", "Can't you see it's burning? Move!");
        if (city.windows.out(n)) return new Said("just out of a window", true, "I just came through a window. Give me a second.", "I've got glass everywhere. Not now.", "There's still glass in my arm.");
        if (n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.HIDE) return new Said("running scared", true, "Not now! Run!", "Keep your voice down!", "Get out of here! Go!");
        if (!cop && city.apprehension.cases.containsKey(n.id)) return new Said("wanted", true, "You didn't see me.", "Keep walking. Cops are all over.", "I was never here. Got it?");
        if (n.hp < n.maxHp() * .5f) return new Said("hurt", false, cop ? new String[]{"I've been hit. EMS is on the way.", "Took a bad one. I'm still standing."}
                : new String[]{"I'm hurt. I need a doctor.", "Do I look okay to you? I'm bleeding.", "I need the hospital. Now."});

        // --- you
        if (p.hp < p.maxHp() * .45f) return new Said("you're hurt", false, medic ? new String[]{"Sit down. Let me see that.", "You're losing blood. Hold still."}
                : cop ? new String[]{"You're hurt. You need an ambulance?", "Who did that to you?"}
                : hard ? new String[]{"You look like hell.", "Somebody worked you over."} : new String[]{"You're bleeding! You need a doctor.", "Oh God, what happened to you?", "The clinic can fix that. Go!"});
        if (p.bloodied >= .3f) return new Said("blood on you", soft, cop ? new String[]{"That's blood on you. Start talking.", "Whose blood is that?"}
                : medic ? new String[]{"Is that yours? Are you hurt?", "That's a lot of blood. Where's it from?"}
                : hard ? new String[]{"You've got something on your shirt.", "Rough night? Go wash that off."} : new String[]{"Is that... is that blood on you?", "You've got blood all over you.", "Stay back. That's blood."});
        if (city.wardrobe.worn("top") == null && city.wardrobe.worn("legs") == null && city.wardrobe.worn("outer") == null)
            return new Said("no clothes", false, cop ? new String[]{"Put some clothes on. This is a public street.", "Where are your clothes?"}
                    : hard ? new String[]{"Lose a bet?", "Put some pants on before you talk to me."} : new String[]{"Um. Where are your clothes?", "I'm... just going to look up here.", "Did somebody rob you?"});
        Role gang = dark.ai.GangTalk.crew(g, n);
        if (gang != null) {
            boolean rival = false;
            for (String slot : new String[]{"top", "outer", "hat", "mask"}) { var w = city.wardrobe.worn(slot); if (w != null && w.sku.startsWith(gang == Role.KINFOLK ? "demonios_" : "kinfolk_")) rival = true; }
            if (rival) return new Said("wrong colours", true, gang == Role.KINFOLK
                    ? new String[]{"You wearin' yellow over here? You lost?", "Wrong color, wrong block.", "Take that yellow off 'fore somebody take it off you."}
                    : new String[]{"Purple? In this barrio? You got a death wish, ese?", "Where you from, homes? 'Cause that ain't our color.", "Take that purple shit off, vato."});
        }
        if (!cop && city.enforcement.stars() >= 2) return new Said("you're wanted", soft, hard ? new String[]{"You've got cops looking for you. I respect it.", "Bringing heat with you? Keep it moving."}
                : new String[]{"The police are looking for you.", "Don't stand near me. They're after you.", "Are those sirens for you?"});

        // --- round here, just now
        if (city.compounds.fresh()) {
            var op = city.compounds.last; var h = op.hit;
            boolean took = h.taken > 0;
            var mine = city.roles.crew(n.id);
            if (h.crew.contains(n.id)) return new Said("after a job", true, took ? new String[]{"We're doing fine today. Don't ask why.", "Came into some goods. That's all you get."}
                    : new String[]{"It went bad. I don't want to talk about it.", "We lost people for nothing."});
            if (mine != null && mine.role == op.operator) return new Said("after a hit", true, took ? new String[]{"They cleaned us out. Somebody's paying for that.", "They took everything. You hear anything, you come to me."}
                    : new String[]{"They tried to rob us. Tried.", "We held it. They won't be back."});
            if (h.solo && n.distTo(op.site.cx(), op.site.cz()) < 60) {
                if (cop) return new Said("after a hit", false, "One person walked in there. One. And nobody saw a face.", "Whoever hit that place did it alone. That takes nerve.");
                return new Said("after a hit", false, soft ? new String[]{"One person went in there. Just one.", "I heard it all from here. I'm not going near that building."} : new String[]{"Somebody hit that crew alone. They'll want blood for it.", "One against all of them. Crazy."});
            }
            if (cop) { if (n.distTo(op.site.cx(), op.site.cz()) < 60) return new Said("after a hit", false, "Gang shooting. Nobody saw a thing, as usual.", "Two crews, one building. You can guess the rest."); }
            else if (n.distTo(op.site.cx(), op.site.cz()) < 60) return new Said("after a hit", false, soft ? new String[]{"I was on the floor the whole time. All that shooting.", "They ran in there with guns. I just hid."} : new String[]{"One gang robbed another. That's all I know.", "You missed it. They shot that place to pieces."});
        }
        if (city.raids.fresh()) {
            var r = city.raids.last;
            if (cop && (r.tactical.contains(n.id) || r.patrol.contains(n.id))) return new Said("after a raid", false, r.packages > 0
                    ? new String[]{"Good day. We took a lot off the street.", "You should've seen what came out of that house.", "Paperwork's going to take all night."}
                    : new String[]{"We hit a house. Nothing in it. Don't ask.", "Whole team out for an empty house."});
            if (gang != null && city.life.motives.stress(n) > .05f) return new Said("after a raid", true, "Bad time. Cops just hit one of our places.", "Somebody talked. When I find out who...", "We're not doing business today.");
        }
        if (!cop) for (Memory m : n.memories) {
            if (!m.witnessed() || g.state.minutes - m.minutes > 90 || m.subject == city.me) continue;
            if (m.kind.equals("MURDER")) return new Said("saw a killing", false, soft ? new String[]{"I just saw somebody die.", "I can't stop seeing it.", "They're dead. I was right there."}
                    : new String[]{"Somebody got killed here today.", "You missed the shooting.", "Bad day to be out. Somebody died."});
            if (m.kind.equals("ARMED_ASSAULT")) return new Said("saw a gun", false, "Somebody was shooting around here.", "Watch yourself. There were guns out earlier.", "Did you hear those shots?");
            if (m.kind.equals("RAID")) return new Said("saw a raid", false, soft ? new String[]{"SWAT were here. With the ram and everything.", "I hid in the bathroom till they'd gone."} : new String[]{"You missed the raid.", "Cops took that house apart. You see it?"});
            if (m.kind.equals("SEEN_ARREST") || m.kind.equals("IMPRISONED")) return new Said("saw an arrest", false, "Cops just took somebody away.", "You see that arrest?");
        }
        if (p.wet > .6f && n.rainCover < .2f && (g.timeSystem.weather == null || g.timeSystem.weather.rain < .2f))
            return new Said("soaked", false, "You're soaking wet.", "Did you fall in the ocean?", "You're dripping everywhere.");
        return null;
    }
}
