package dark.ai;

import dark.world.DevCity;
import java.util.LinkedHashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Npc;
import rpg.ai.Npc.Leisure;
import rpg.animal.Animal;
import rpg.animal.Species;

/** Short-lived reservations. Only the resident, pet and world persist across a reload. */
public final class Scenarios {
    private final Rpg g;
    private final CityLife life;
    private final Map<Npc,Visit> visits=new LinkedHashMap<>();
    private enum Scene { WALK, CHAT, PHOTO, TEXT, SHELTER, BREAK }
    private static final class Visit {
        final DevCity.Place place;
        final Scene scene;
        String slot;
        double deadline, arrived=-1, last;
        Npc partner;
        Animal pet;
        Leisure activity=Leisure.NONE;
        boolean second, spoke, raised;
        Visit(DevCity.Place place,Scene scene,String slot,double now) {
            this.place=place; this.scene=scene; this.slot=slot;
            last=now; deadline=now+14;
        }
    }

    Scenarios(Rpg g,CityLife life) { this.g=g; this.life=life; }

    public void seedPets() {
        for(Npc n:g.npcs) if(n.routine!=null && n.routine.pet!=null) {
            var r=n.routine;
            Animal a=g.animals.spawnNew(r.pet,false,(n.id&1)==0,r.postX+1.2f,r.postZ,null,0,0);
            a.owner=n.id;
            a.commandBy=n.id;
            a.command=Animal.Command.FOLLOW;
        }
    }

    public void reset() {
        for(Npc n:visits.keySet()) { n.phoneUp=0; n.leisure=Leisure.NONE; n.leisureBlend=0; }
        visits.clear();
    }

    private boolean wet(DevCity.Place place) {
        return !place.has("indoors") && g.timeSystem.weather.rain>.15f;
    }

    private boolean sunny() {
        double hour=g.state.hourOfDay();
        return hour>=9 && hour<17 && g.timeSystem.weather.overcast<.65f && g.timeSystem.weather.rain<.04f;
    }

    public void update(float dt) {
        for(var it=visits.entrySet().iterator();it.hasNext();) {
            var e=it.next();
            Npc n=e.getKey();
            Visit v=e.getValue();
            if(!n.alive || !n.loaded || n.routine==null || n.goal!=Brain.Goal.CITY || g.time-v.last>1.5
                    || wet(v.place)!=(v.scene==Scene.SHELTER) || n.fightTarget!=0
                    || v.activity==Leisure.SUNBATHE && !sunny()) {
                // Departing visitors may already have lost their routine.
                if(n.routine!=null) n.routine.beatUntil=-1;
                it.remove();
                v=null;
            }
            if(v!=null) n.phoneUp=v.raised ? Math.min(1,n.phoneUp+dt*3) : Math.max(0,n.phoneUp-dt*4);
        }
        for(Npc n:g.npcs) {
            Visit v=visits.get(n);
            if(n.smoking!=null) {
                if(v==null || v.activity!=Leisure.SMOKE) n.smoking.discarding=true;
                dark.life.Smoking.tick(g,n,dt,n.smoking.age%3.6f<1.8f);
            }
            if(n.phoneUp>0 && v==null) n.phoneUp=Math.max(0,n.phoneUp-dt*4);
            Leisure want=v!=null && v.arrived>=0 && Math.hypot(n.vx,n.vz)<.28 ? v.activity : Leisure.NONE;
            if(n.leisure!=want) {
                n.leisureBlend=Math.max(0,n.leisureBlend-dt*(n.leisure==Leisure.SUNBATHE?1.25f:3));
                if(n.leisureBlend==0) { n.leisure=want; n.leisureTime=0; }
            } else if(want!=Leisure.NONE) {
                n.leisureTime+=dt;
                n.leisureBlend=Math.min(1,n.leisureBlend+dt*(want==Leisure.SUNBATHE?.72f:2));
            }
        }
    }

    private boolean free(DevCity.Place p,String slot) {
        for(Visit v:visits.values()) if(v.place==p && v.slot.equals(slot)) return false;
        return true;
    }

    private Visit pause(DevCity.Place p, String slot, Leisure activity) {
        Visit v=new Visit(p,Scene.BREAK,slot,g.time);
        v.activity=activity;
        return v;
    }

    private Visit choose(Npc n,DevCity.Place p) {
        Routine r=n.routine;
        if(wet(p)) {
            for(int i=0;i<3;i++) if(p.has("shelter"+i) && free(p,"shelter"+i)) return new Visit(p,Scene.SHELTER,"shelter"+i,g.time);
            return null;
        }
        if(g.state.hourOfDay()<7 || g.state.hourOfDay()>=22) return null;
        if(p.has("walk0") && p.has("walk1") && p.has("walk2") && r.pet!=null && g.time>=r.nextWalk && free(p,"walk0")) {
            for(Animal a:g.animals.all()) if(a.owner==n.id && a.alive && !a.working && a.species==r.pet
                    && a.command==Animal.Command.FOLLOW && a.commandBy==n.id && a.distTo(n)<12) {
                Visit v=new Visit(p,Scene.WALK,"walk0",g.time);
                v.pet=a;
                r.nextWalk=g.time+24;
                return v;
            }
        }
        // The fountain is a photo spot. Leave the other slots open for
        // conversations and give the next visitor a turn after each break.
        if (p.use == DevCity.Use.PLAZA && p.has("view") && free(p,"view") && r.pet==null)
            return new Visit(p, "TOURIST".equals(r.visitor) || "nosy".equals(r.trait) ? Scene.PHOTO : Scene.TEXT, "view", g.time);
        boolean tourist="TOURIST".equals(r.visitor);
        if(tourist && r.beats%3!=2) {
            boolean map=(r.beats%3)==0;
            if(map && p.has("map") && free(p,"map")) return pause(p,"map",Leisure.MAP);
            if(p.has("selfie") && free(p,"selfie")) return pause(p,"selfie",Leisure.SELFIE);
            if(p.has("map") && free(p,"map")) return pause(p,"map",Leisure.MAP);
        }
        for(var e:visits.entrySet()) {
            Visit other=e.getValue();
            if(other.place!=p || other.scene!=Scene.CHAT || other.partner!=null || other.second) continue;
            Visit v=new Visit(p,Scene.CHAT,"chat1",g.time);
            v.second=true; v.partner=e.getKey(); other.partner=n;
            other.deadline=v.deadline;
            return v;
        }
        // Give sociable residents a chance to start a conversation before
        // single-person activities consume all available visitors.
        if (p.has("chat0") && p.has("chat1") && free(p,"chat0") && free(p,"chat1")
                && !"quiet".equals(r.trait) && Math.floorMod(n.id+r.beats,3)==0)
            return new Visit(p,Scene.CHAT,"chat0",g.time);
        if(p.has("sun0") && sunny() && r.beats%3!=2)
            for(int i=0;i<2;i++) if(p.has("sun"+i) && free(p,"sun"+i))
                return pause(p,"sun"+i,Leisure.SUNBATHE);
        if(r.beats%3==2) return null;
        int choice=(int)Math.floorMod(n.id+5L*r.beats,7);
        if(tourist && free(p,"view") && p.has("view") && choice<4)
            return pause(p,"view",choice<2?Leisure.MAP:Leisure.SELFIE);
        if(p.has("pause") && free(p,"pause") && choice<5 && !"nosy".equals(r.trait)) {
            if(choice==0 && !p.has("indoors") && dark.item.CityItems.PACKS.stream().anyMatch(d->n.inv.has(d,1)))
                return pause(p,"pause",Leisure.SMOKE);
            return pause(p,"pause",choice<2 || "quiet".equals(r.trait)?Leisure.READ:Leisure.DRINK);
        }
        boolean photo="TOURIST".equals(r.visitor) || "nosy".equals(r.trait);
        if((photo || "lonely".equals(r.trait) || r.beats%3==1) && p.has("view") && free(p,"view"))
            return new Visit(p,photo?Scene.PHOTO:Scene.TEXT,"view",g.time);
        if(p.has("chat0") && p.has("chat1") && free(p,"chat0") && free(p,"chat1")) return new Visit(p,Scene.CHAT,"chat0",g.time);
        return null;
    }

    boolean play(Npc n,DevCity.Place p) {
        if (n.watch() && (n.duty != null || n.goal == Brain.Goal.PATROL || n.routine.onShift(g.state.hourOfDay()))) return false;
        Routine r=n.routine;
        Visit v=visits.get(n);
        if(v!=null && (v.place!=p || wet(v.place)!=(v.scene==Scene.SHELTER) || g.time>=v.deadline
                || v.pet!=null && (!v.pet.alive || v.pet.owner!=n.id || v.pet.command!=Animal.Command.FOLLOW || v.pet.commandBy!=n.id)
                || v.partner!=null && (!visits.containsKey(v.partner) || visits.get(v.partner).partner!=n))) {
            visits.remove(n);
            r.beatUntil=-1;
            return false;
        }
        if(v==null) {
            if(!wet(p) && g.time<r.beatUntil && (r.pet==null || g.time<r.nextWalk)) return false;
            v=choose(n,p);
            if(v==null) return false;
            if(n.seatFurniture!=0) g.ai.brain().seating.stand(n);
            visits.put(n,v);
            r.beats++; life.leisureBeats++;
            r.beatSeat=0; r.beatSince=g.time; r.beatUntil=-1;
        }
        v.last=g.time;
        float[] at=p.point(v.slot);
        r.beatX=at[0]; r.beatZ=at[2];
        r.doing=r.beat=switch(v.scene) {
            case BREAK -> switch(v.activity) {
                case READ -> "reading a book";
                case MAP -> "checking a map";
                case SELFIE -> "taking a selfie";
                case DRINK -> "drinking water";
                case SMOKE -> "smoking";
                case SUNBATHE -> "sunbathing";
                default -> throw new IllegalStateException("missing activity");
            };
            case SHELTER -> "taking cover from the rain";
            case WALK -> v.pet.species==Species.DOG?"walking the dog":"walking the cat";
            case CHAT -> "waiting for a neighbour";
            case PHOTO -> "framing a picture";
            case TEXT -> "checking messages";
        };
        if(!life.travel(n,at[0],at[1],at[2],.65f)) { v.arrived=-1; v.raised=false; return true; }
        g.ai.desire(n,AiSystem.A_HOLD);
        if(v.arrived<0) v.arrived=g.time;
        double elapsed=g.time-v.arrived;
        switch(v.scene) {
            case BREAK -> {
                if(v.activity==Leisure.SMOKE && !v.spoke) {
                    v.spoke=true;
                    for(var brand:dark.item.CityItems.PACKS) if(n.inv.has(brand,1)) {
                        dark.life.Smoking.start(g,n,n.inv,n.inv.first(brand));
                        break;
                    }
                }
                if(v.activity==Leisure.SMOKE && n.smoking==null) { v.deadline=g.time; break; }
                v.deadline=v.arrived+switch(v.activity) {
                    case SMOKE -> 19;
                    case SUNBATHE -> 32;
                    case READ -> 18;
                    case MAP -> 10;
                    default -> 8;
                };
                if(v.activity==Leisure.SUNBATHE) n.wantYaw=(float)Math.PI/2;
                if(v.activity==Leisure.SELFIE) {
                    if(p.has("focus")) {
                        float[] focus=p.point("focus");
                        n.wantYaw=(float)Math.atan2(focus[0]-n.x,focus[2]-n.z);
                    }
                    v.raised=elapsed>.5 && elapsed<6.8;
                }
                if(v.activity==Leisure.MAP && elapsed>6 && p.has("focus")) {
                    float[] focus=p.point("focus");
                    n.wantYaw=(float)Math.atan2(n.x-focus[0],n.z-focus[2]);
                }
            }
            case WALK -> {
                n.wantYaw=(float)Math.atan2(n.x-v.pet.x,n.z-v.pet.z);
                if(elapsed>1.6 && v.pet.distTo(n)<3.5f) {
                    String next=v.slot.equals("walk0")?"walk1":"walk2";
                    if(v.slot.equals("walk2")) { v.deadline=g.time; r.nextWalk=g.time+42; }
                    else if(free(p,next)) { v.slot=next; v.arrived=-1; v.deadline=g.time+13; }
                }
            }
            case CHAT -> {
                Visit peer=visits.get(v.partner);
                if(peer==null || peer.arrived<0 || v.partner.distTo(n)>3.5f) {
                    // Keep a place for a late arrival while checking messages.
                    v.raised=elapsed>1 && elapsed<5;
                    if(v.raised) r.doing="checking messages";
                    if(peer==null && elapsed>6) v.deadline=g.time;
                    break;
                }
                r.doing="talking with "+v.partner.name;
                n.wantYaw=(float)Math.atan2(n.x-v.partner.x,n.z-v.partner.z);
                double start=Math.max(v.arrived,peer.arrived);
                v.deadline=start+7;
                boolean share="TOURIST".equals(r.visitor) || "nosy".equals(r.trait);
                v.raised=share && g.time-start>(v.second?3:.5) && g.time-start<(v.second?5.8:2.8);
                if(v.raised) r.doing="showing a picture to "+v.partner.name;
                if(!v.spoke && g.time-start>(v.second?3:.4)) {
                    v.spoke=true;
                    g.ai.say(n,v.second ? peer.raised || "TOURIST".equals(v.partner.routine.visitor) || "nosy".equals(v.partner.routine.trait)
                            ? "Where did you take that?" : "Just for a minute. Good to see you!"
                            : share ? "Take a look at this." : "Taking a break too?");
                }
            }
            case PHOTO, TEXT -> {
                if(v.scene==Scene.PHOTO && p.has("focus")) {
                    float[] focus=p.point("focus");
                    n.wantYaw=(float)Math.atan2(n.x-focus[0],n.z-focus[2]);
                }
                v.raised=elapsed>.3 && elapsed<5.5;
                v.deadline=v.arrived+6;
            }
            case SHELTER -> { n.wantYaw=3.14f; v.deadline=g.time+3; }
        }
        return true;
    }
}
