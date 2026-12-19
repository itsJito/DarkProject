package dark.life;

import dark.econ.Drug;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.ui.Ui2D;

/** Stylised, temporary animation and perception cues. All times in simulation seconds. */
public final class Intoxication {
    public Drug drug;
    public float age, strength;
    private float load;
    public static void apply(Actor a,Drug drug) {
        if(a.intoxication==null) a.intoxication=new Intoxication();
        var state=a.intoxication;
        state.drug=drug;
        state.load=Math.min(3,state.load+1);
        state.age=0;
    }
    public static void tick(Actor a,float dt) {
        var s=a.intoxication;
        if(s==null) return;
        s.age+=dt;
        s.load-=dt/42;
        if(!a.alive || s.load<=0) { a.intoxication=null; return; }
        float target=Math.min(1,s.load*.52f);
        s.strength+=(target-s.strength)*Math.min(1,dt*1.8f);
    }
    public boolean expressive(Actor a) {
        return a.alive && !a.reacting && !a.cs.busy() && a.swimMode==0 && a.restraint==0 &&
                a.carryBody==0 && a.working==null && a.drugAction==null && a.phoneUp<.01f &&
                (!(a instanceof Npc n) || n.fightTarget==0 && n.duty==null);
    }
    private float wave(float speed) { return (float)Math.sin(age*speed); }
    public float excess() { return Math.clamp((strength-.54f)*2.4f,0,1); }
    public float roll() {
        return strength*switch(drug) {
            case WEED -> .09f*wave(1.25f);
            case PILLS -> .12f*wave(1.9f);
            case ACID -> .07f*wave(.84f);
            case ECSTASY -> .14f*wave(4);
            case COCAINE -> .035f*wave(8);
            case HEROIN -> .08f*wave(.7f);
        };
    }
    public float nod() {
        return strength*switch(drug) {
            case WEED -> -.13f+.11f*wave(1.6f);
            case PILLS -> -.18f-.17f*wave(2);
            case ACID -> .21f*wave(.9f);
            case ECSTASY -> .15f*wave(8);
            case COCAINE -> .05f*wave(12);
            case HEROIN -> -.29f-.25f*wave(1.1f);
        };
    }
    public float turn() {
        return strength*switch(drug) {
            case ACID -> .46f*wave(1.2f);
            case COCAINE -> .32f*wave(4.6f)*wave(.9f);
            default -> -roll()*1.4f;
        };
    }
    public String reply() {
        return switch(drug) {
            case WEED -> "I had a whole story. Lost the middle.";
            case PILLS -> "Hang on. Let me find my feet.";
            case ACID -> "Has that sky always been that close?";
            case ECSTASY -> "You hear the beat in that traffic?";
            case COCAINE -> "Hey. Who's behind you? Sorry. Hey.";
            case HEROIN -> "I need to sit down a minute.";
        };
    }
    /** Edge gradients leave the reticle, subtitles and menus legible. */
    public void draw(Ui2D ui,int w,int h) {
        float pulse=.5f+.5f*wave(1.4f);
        int tint=switch(drug) {
            case WEED -> 0x9BB964;
            case PILLS -> 0x6277B4;
            case ACID -> 0xAF52BB;
            case ECSTASY -> 0xED639A;
            case COCAINE -> 0xE79C64;
            case HEROIN -> 0x231D34;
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
            }
            int color=(alpha<<24)|tint;
            ui.rect(0,0,w,y,color); ui.rect(0,h-y,w,y,color);
            ui.rect(0,y,x,h-2*y,color); ui.rect(w-x,y,x,h-2*y,color);
        }
    }
}
