package dark.life;

import dark.econ.Drug;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.ui.Ui2D;

/** Stylised, temporary animation and perception cues. All times in simulation seconds. */
public final class Intoxication {
    public Drug drug;
    public float age, strength;
    /** No drug: it's drink, and this is how much of it shows (Alcohol keeps the count). */
    public float booze;
    /** How much of the drug shows. Habits says, this only gets there gently. */
    float level;
    public static void tick(Actor a,float dt) {
        var s=a.intoxication;
        if(s==null) return;
        s.age+=dt;
        if(s.drug==null) {
            s.strength+=(s.booze-s.strength)*Math.min(1,dt*.9f);
            if(!a.alive || s.booze<=0 && s.strength<.02f) a.intoxication=null;
            return;
        }
        s.strength+=(s.level-s.strength)*Math.min(1,dt*1.8f);
        if(!a.alive || s.level<=0 && s.strength<.02f) a.intoxication=null;
    }
    public boolean expressive(Actor a) {
        return a.alive && !a.reacting && !a.cs.busy() && a.swimMode==0 && a.restraint==0 &&
                a.carryBody==0 && a.working==null && a.drugAction==null && a.phoneUp<.01f &&
                (!(a instanceof Npc n) || n.fightTarget==0 && n.duty==null);
    }
    /** How far the picture leans. Drink, and the two that take the floor with them. */
    public float tilt() { return drug==null || drug==Drug.ACID || drug==Drug.HEROIN ? roll()*(drug==null?.45f:.9f) : 0; }
    private float wave(float speed) { return (float)Math.sin(age*speed); }
    public float excess() { return Math.clamp((strength-.54f)*2.4f,0,1); }
    /** Stiff as a plank, over he goes, nice and slow, and then he notices. Other side next time. -1..1 */
    private float drift() { double t=age/4.4, u=t%1; double k=u<.84 ? u/.84 : 1-(u-.84)/.16; k=k*k*(3-2*k); return (float)((((long)t&1)==0 ? 1 : -1)*k); }
    /** 0 on the first one, 1 by the third: louder, bigger, and a beat behind the joke. */
    public static float loose(Actor a) { var s=a.intoxication; return s==null || s.drug!=null ? 0 : Math.clamp((s.strength-.1f)*4,0,1); }
    /** How badly the floor's moving. */
    public float sway() { return Math.clamp((strength-.3f)*1.6f,0,1); }
    public float roll() {
        if(drug==null) return .05f*strength*wave(1.7f)*(1-sway())+.27f*sway()*drift();
        return strength*switch(drug) {
            case WEED -> .09f*wave(1.25f);
            case PILLS -> .12f*wave(1.9f);
            case ACID -> .07f*wave(.84f);
            case ECSTASY -> .14f*wave(4);
            case COCAINE -> .035f*wave(8);
            case HEROIN -> .08f*wave(.7f);
            case METH -> .03f*wave(11);
        };
    }
    public float nod() {
        if(drug==null) return -.34f*sway()*(.6f+.4f*wave(.8f))+.05f*strength*wave(2.1f);
        return strength*switch(drug) {
            case WEED -> -.13f+.11f*wave(1.6f);
            case PILLS -> -.18f-.17f*wave(2);
            case ACID -> .21f*wave(.9f);
            case ECSTASY -> .15f*wave(8);
            case COCAINE -> .05f*wave(12);
            case HEROIN -> -.29f-.25f*wave(1.1f);
            case METH -> .06f+.05f*wave(14);
        };
    }
    public float turn() {
        if(drug==null) return .14f*strength*wave(.9f)+.22f*sway()*wave(.55f);
        return strength*switch(drug) {
            case ACID -> .46f*wave(1.2f);
            case COCAINE -> .32f*wave(4.6f)*wave(.9f);
            case METH -> .38f*wave(6.2f)*wave(1.3f);
            default -> -roll()*1.4f;
        };
    }
    public String reply() {
        if(drug==null) return strength<.5f ? "Heyyy. Good to see you. No, really." : "I love this town. Don't tell it.";
        return switch(drug) {
            case WEED -> "I had a whole story. Lost the middle.";
            case PILLS -> "Hang on. Let me find my feet.";
            case ACID -> "Has that sky always been that close?";
            case ECSTASY -> "You hear the beat in that traffic?";
            case COCAINE -> "Hey. Who's behind you? Sorry. Hey.";
            case HEROIN -> "I need to sit down a minute.";
            case METH -> "I cleaned the whole place. Twice. What time is it?";   // Chris: David, placeholder. Yours if you want it
        };
    }
    /** Edge gradients leave the reticle, subtitles and menus legible. */
    public void draw(Ui2D ui,int w,int h) {
        float pulse=.5f+.5f*wave(1.4f);
        if(drug==null) {
            for(int i=0;i<24;i++) {
                float f=1-i/24f; int color=(int)((5+4*pulse)*(strength+sway())*f)<<24|0x2A1608; float x=w*(.05f+.2f*f), y=h*(.03f+.1f*f);
                ui.rect(0,0,w,y,color); ui.rect(0,h-y,w,y,color); ui.rect(0,y,x,h-2*y,color); ui.rect(w-x,y,x,h-2*y,color);
            }
            return;
        }
        int tint=switch(drug) {
            case WEED -> 0x9BB964;
            case PILLS -> 0x6277B4;
            case ACID -> 0xAF52BB;
            case ECSTASY -> 0xED639A;
            case COCAINE -> 0xE79C64;
            case HEROIN -> 0x231D34;
            case METH -> 0x9FD8E6;
        };
        for(int i=0;i<24;i++) {
            float f=1-i/24f;
            int alpha=(int)((7+6*pulse)*strength*f);
            if(alpha==0) continue;
            float x=w*(.04f+.17f*f), y=h*(.04f+.18f*f);
            switch(drug) {
                case WEED -> { y*=1.3f+.24f*pulse; x*=.58f; }
                case PILLS -> { x*=.22f; y*=1.5f+.3f*pulse; }
                case ACID -> { x*=1+.25f*wave(1.7f+i*.25f); if(i>10) tint=0x45BDBC; }
                case ECSTASY -> { y*=.65f+.25f*wave(3); x*=1+.2f*wave(3); }
                case COCAINE -> { x*=1+.28f*wave(2.6f); y*=.18f; }
                case HEROIN -> { y*=1.65f+.4f*wave(1.1f); alpha*=2; }
                case METH -> { x*=.5f+.2f*wave(7); y*=.3f+.1f*wave(9); }
            }
            int color=(alpha<<24)|tint;
            ui.rect(0,0,w,y,color); ui.rect(0,h-y,w,y,color);
            ui.rect(0,y,x,h-2*y,color); ui.rect(w-x,y,x,h-2*y,color);
        }
    }
}
