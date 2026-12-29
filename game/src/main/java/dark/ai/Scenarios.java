package dark.ai;

import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Npc;
import rpg.ai.Npc.Leisure;
import rpg.animal.Animal;
import rpg.animal.Species;
import rpg.actor.Actor;
import rpg.objects.Furniture;

/** Short-lived reservations. Only the resident, pet and world persist across a reload. */
public final class Scenarios {
    private final Rpg g;
    private final CityLife life;
    private final Map<Npc,Visit> visits=new LinkedHashMap<>() {
        @Override public Visit put(Npc n,Visit v) { told(n,"starts",v); return super.put(n,v); }
        @Override public Visit remove(Object n) { Visit v=super.remove(n); if(v!=null) told((Npc)n,"ends",v); return v; }
    };
    /** For the checks: whose comings and goings get written down, with the call behind each of them. */
    public static Npc traced;
    private void told(Npc n,String what,Visit v) {
        if(n!=traced) return;
        System.out.printf(java.util.Locale.ROOT,"      (visit) %.2f %s %s %s at the %s%s, by %s%n",g.time,n.name,what,v.use==null?v.scene:v.use,v.place.name,v.fixture==null?"":", "+v.fixture.label()+" "+v.fixture.id,
                StackWalker.getInstance().walk(w->w.skip(2).limit(5).map(e->e.getFileName().replace(".java","")+"."+e.getMethodName()+":"+e.getLineNumber()).toList()));
    }
    /** For the checks: everybody down for it, how far they've got, and since when. */
    public String holding(Furniture f) {
        var l=new ArrayList<String>();
        for(var e:visits.entrySet()) if(e.getValue().fixture==f) { Visit v=e.getValue(); Npc n=e.getKey(); l.add(String.format(java.util.Locale.ROOT,"%s since %.1f, %s, asked for it %.2f s ago, runs out in %.1f s, %.1f m off, goal %s, %s",n.name,v.began,v.arrived>=0?"at it":v.waiting>=0?"waiting":"on the way",g.time-v.last,v.deadline-g.time,n.distTo(f.x,f.z),n.goal,n.routine==null?"":n.routine.doing)); }
        if(f==playerFixture) l.add("the player, having a breather"); if(g.city.smart.holds(f)) l.add("the player's hands");
        return l.isEmpty() ? "nobody" : String.join("; ",l);
    }
    private enum Scene { FIXTURE, WALK, CHAT, PHOTO, TEXT, SHELTER, BREAK, GROUP }
    private static final class Visit {
        final DevCity.Place place;
        final Scene scene;
        String slot;
        double deadline, arrived=-1, last, waiting=-1; final double began;
        float[] aside;
        Npc partner;
        Exchange exchange;
        Huddle huddle;
        Animal pet;
        Furniture fixture; FixtureActivity use;
        float[] approach;
        Leisure activity=Leisure.NONE;
        boolean second, spoke, raised;
        Visit(DevCity.Place place,Scene scene,String slot,double now) { began=now;
            this.place=place; this.scene=scene; this.slot=slot;
            last=now; deadline=now+14;
        }
    }

    /** Three or four people in a ring, one mouth open at a time. Any more than that and it's a bloody riot. */
    private static final class Huddle {
        final float x,z;
        final List<Npc> members=new ArrayList<>();
        final Line[] lines;
        final double gatherBy;
        int line=-1;
        double next;
        Npc speaker;
        Huddle(float x,float z,Line[] lines,double gatherBy) { this.x=x; this.z=z; this.lines=lines; this.gatherBy=gatherBy; }
    }
    private record Line(String words, Npc.Reply gesture, Npc.Reply reaction) {}
    private record Ask(DevCity.Place place, double at) {}
    /** Who came through a place lately with nothing better on: the ones a group can be made of. */
    private final Map<Npc,Ask> asked=new LinkedHashMap<>();
    private final Map<DevCity.Place,Double> nextHuddle=new LinkedHashMap<>();
    private static final double TURN=3.4;
    private static final Line[] POLICE={
        new Line("You see all those cops earlier?",Npc.Reply.POINT,Npc.Reply.NOD),
        new Line("Yeah. Nobody's saying what happened.",Npc.Reply.SHAKE,Npc.Reply.SHRUG),
        new Line("I kept my head down and kept walking.",Npc.Reply.STOP,Npc.Reply.NOD),
        new Line("Smart. Stay out of it.",Npc.Reply.WHISPER,Npc.Reply.NOD)};
    private static final Line[] CLOUDS={
        new Line("Look at that sky. We're getting soaked.",Npc.Reply.POINT,Npc.Reply.NOD),
        new Line("It'll blow over.",Npc.Reply.SHAKE,Npc.Reply.SHAKE),
        new Line("You said that last time.",Npc.Reply.ARGUE,Npc.Reply.NOD),
        new Line("And I was nearly right.",Npc.Reply.SHRUG,Npc.Reply.LAUGH)};
    private static final Line[] SUN={
        new Line("It's too hot to do anything.",Npc.Reply.SHAKE,Npc.Reply.NOD),
        new Line("So don't. Stand here with us.",Npc.Reply.WAVE,Npc.Reply.NOD),
        new Line("Somebody find some shade.",Npc.Reply.SHRUG,Npc.Reply.NOD),
        new Line("Somebody find a cold drink.",Npc.Reply.CLAP,Npc.Reply.CLAP)};
    private static final Line[] EVENING={
        new Line("Anybody doing anything tonight?",Npc.Reply.SHRUG,Npc.Reply.SHRUG),
        new Line("Sleeping, if I'm lucky.",Npc.Reply.NOD,Npc.Reply.NOD),
        new Line("You always say that.",Npc.Reply.SHAKE,Npc.Reply.NOD),
        new Line("And one day I'll manage it.",Npc.Reply.SHRUG,Npc.Reply.LAUGH)};
    private static final Line[] DAY={
        new Line("So there I was, no keys, no phone.",Npc.Reply.ARGUE,Npc.Reply.NOD),
        new Line("Again? That's twice this week.",Npc.Reply.STOP,Npc.Reply.LAUGH),
        new Line("Tell them about the window.",Npc.Reply.POINT,Npc.Reply.NOD),
        new Line("We don't talk about the window.",Npc.Reply.WHISPER,Npc.Reply.LAUGH)};

    /** What there actually is to talk about, going by what's happened round here and what's overhead. */
    private Line[] topic(float x,float z) {
        double now=g.state.minutes, hour=g.state.hourOfDay();
        for(var in:g.city.enforcement.incidents.values())
            if(in.discovered && now-in.minutes<360 && Math.hypot(in.x-x,in.z-z)<150) return POLICE;
        if(g.timeSystem.weather.overcast>.65f) return CLOUDS;
        if(hour>=18) return EVENING;
        return sunny() && hour>=11 ? SUN : DAY;
    }
    /** On a visit of some kind (the onlookers leave them to it). */
    public boolean busy(Npc n) { return visits.containsKey(n); }
    /** Where the thing is they're on or on their way to. Null: nothing like that. */
    DevCity.Place using(Npc n) { Visit v=visits.get(n); return v==null || v.fixture==null ? null : v.place; }
    /** Nothing on that can't be put away to join in. Nobody's ever actually free, they're all pissing about on their phones. */
    private boolean idling(Npc n) {
        Visit v=visits.get(n);
        if(v==null) return true;
        return switch(v.scene) {
            case TEXT, PHOTO -> true;
            case BREAK -> v.activity!=Leisure.SMOKE && v.activity!=Leisure.SUNBATHE;
            case CHAT -> v.partner==null;
            case FIXTURE -> v.fixture!=null && !v.fixture.seat();   // the newspaper box will still be there after
            default -> false;
        };
    }
    private boolean company(Npc n,DevCity.Place p,float x,float z) {
        Ask a=asked.get(n);
        return a!=null && a.place==p && g.time-a.at<4 && idling(n) && n.alive && n.loaded && n.goal==Brain.Goal.CITY
                && n.routine!=null && n.routine.pet==null && !"quiet".equals(n.routine.trait) && g.time>=n.routine.eatingUntil
                && n.duty==null && n.fightTarget==0 && n.fearOf==0 && n.ragdoll==0 && n.restraint==0 && n.seatFurniture==0
                && n.smoking==null && n.drugAction==null && n.hp>.55f*n.maxHp() && Math.hypot(n.x-x,n.z-z)<16;
    }
    /** Why each person about a place would or wouldn't join a group right now (the checks read it). */
    public String whyAlone(Npc n,DevCity.Place p) {
        Ask a=asked.get(n); float[] m=p.point("chat0");
        if(a==null) return "never asked";
        if(a.place!=p) return "at another place";
        if(!idling(n)) return "busy: "+visits.get(n).scene;
        if(g.time-a.at>=4) return "asked "+Math.round((g.time-a.at)/10)*10+"s ago";
        if(n.routine==null || n.routine.pet!=null || "quiet".equals(n.routine.trait)) return "not the sort";
        if(n.seatFurniture!=0) return "sitting";
        if(n.duty!=null) return "on a job";
        if(Math.hypot(n.x-m[0],n.z-m[2])>=16) return "too far";
        return company(n,p,m[0],m[2]) ? "free" : "other";
    }
    private boolean open(float cx,float y,float cz,float x,float z,List<Npc> who) {
        if(!g.vox.navigation.validPoint(x,y,z,door->false) || !g.vox.clear(cx,y+1,cz,x,y+1,z)) return false;
        for(var e:visits.entrySet()) {
            if(who.contains(e.getKey())) continue;   // they're leaving that spot to come here
            Visit v=e.getValue();
            float[] at=v.approach!=null ? v.approach : v.place.has(v.slot) ? v.place.point(v.slot) : null;
            if(at!=null && Math.hypot(at[0]-x,at[2]-z)<1.3) return false;
        }
        return true;
    }
    /** Pulls in everybody loose nearby at once and gives each a place in the ring. Null when there's no crowd or no room. */
    private Visit huddle(Npc n,DevCity.Place p) {
        if(g.time<nextHuddle.getOrDefault(p,0.0) || !p.has("chat1")) return null;
        float[] a=p.point("chat0"), b=p.point("chat1");
        float mx=(a[0]+b[0])/2, y=a[1], mz=(a[2]+b[2])/2;
        if(!company(n,p,mx,mz)) return null;
        List<Npc> who=new ArrayList<>(List.of(n));
        asked.keySet().stream().filter(o->o!=n && company(o,p,mx,mz))
                .sorted(java.util.Comparator.comparingDouble(o->Math.hypot(o.x-mx,o.z-mz))).limit(3).forEach(who::add);
        if(who.size()<3) return null;
        float ring=who.size()==3 ? .95f : 1.1f;
        for(int k=0;k<17;k++) {
            double out=k==0 ? 0 : k<9 ? 2.5 : 4.5, angle=k*Math.PI/4;
            float cx=mx+(float)(Math.cos(angle)*out), cz=mz+(float)(Math.sin(angle)*out);
            List<float[]> spots=new ArrayList<>();
            for(int i=0;i<who.size();i++) {
                double turn=angle+i*2*Math.PI/who.size();
                float x=cx+(float)Math.cos(turn)*ring, z=cz+(float)Math.sin(turn)*ring;
                if(open(cx,y,cz,x,z,who)) spots.add(new float[]{x,y,z});
            }
            if(spots.size()<who.size()) continue;
            Huddle h=new Huddle(cx,cz,topic(cx,cz),g.time+16);
            Visit mine=null;
            List<float[]> seats=shortest(who,spots);
            for(int i=0;i<who.size();i++) {
                Npc o=who.get(i);
                float[] at=seats.get(i);
                Visit v=new Visit(p,Scene.GROUP,"huddle",g.time);
                v.huddle=h; v.approach=at; v.deadline=g.time+20;
                h.members.add(o);
                if(o==n) mine=v; else take(o,v);
            }
            nextHuddle.put(p,g.time+60+30*g.roll(n.id,n.routine.beats*71L));
            return mine;
        }
        nextHuddle.put(p,g.time+5);   // no room. don't measure the whole bloody square again every tick
        return null;
    }
    /** Who stands where for the least walking all told, so nobody barges through the middle to get to their place. */
    private static List<float[]> shortest(List<Npc> who,List<float[]> spots) {
        if(who.size()==1) return List.of(spots.getFirst());
        List<float[]> best=null; double least=Double.MAX_VALUE;
        for(float[] s:spots) {
            List<float[]> rest=new ArrayList<>(spots); rest.remove(s);
            List<float[]> order=new ArrayList<>(List.of(s)); order.addAll(shortest(who.subList(1,who.size()),rest));
            double walk=0;
            for(int i=0;i<who.size();i++) walk+=Math.hypot(order.get(i)[0]-who.get(i).x,order.get(i)[2]-who.get(i).z);
            if(walk<least) { least=walk; best=order; }
        }
        return best;
    }
    /** How close to their place counts: near enough to the mark walking in, then stay bloody put. Late and stuck? Stand there. */
    private float reach(Npc n,Visit v) {
        if(v.huddle==null) return .65f;
        if(v.arrived>=0) return 1.1f;
        return v.huddle.line>=0 && Math.hypot(n.x-v.huddle.x,n.z-v.huddle.z)<2.4 ? 2.6f : .3f;
    }
    private void take(Npc n,Visit v) {
        Routine r=n.routine;
        if(n.seatFurniture!=0) g.ai.brain().seating.stand(n);
        visits.put(n,v);
        r.beats++; life.leisureBeats++;
        r.beatSeat=0; r.beatSince=g.time; r.beatUntil=-1;
        n.nextThink=0;
    }
    /** Everybody stood in the same ring as this person once it's got going (empty: they aren't in one). */
    public List<Npc> talkingWith(Npc n) {
        Visit v=visits.get(n);
        return v==null || v.huddle==null || v.huddle.line<0 ? List.of() : List.copyOf(v.huddle.members);
    }
    /** In a group, or walking over to one: not to be dragged off somewhere else. */
    boolean grouped(Npc n) { Visit v=visits.get(n); return v!=null && v.huddle!=null; }
    /** Whose turn it is in that ring, or null. */
    public Npc speaker(Npc n) { Visit v=visits.get(n); return v==null || v.huddle==null ? null : v.huddle.speaker; }

    private void converse(Npc n,Visit v) {
        Huddle h=v.huddle;
        h.members.removeIf(o->!visits.containsKey(o) || visits.get(o).huddle!=h);
        if(h.members.size()<2) { v.deadline=g.time; return; }
        n.routine.doing=h.line<0 ? "joining the others" : "talking with the others";
        Npc to=h.speaker!=null && h.speaker!=n && h.members.contains(h.speaker) ? h.speaker : null;
        n.wantYaw=to==null ? (float)Math.atan2(n.x-h.x,n.z-h.z) : (float)Math.atan2(n.x-to.x,n.z-to.z);
        // the first one round runs it, so each line gets said once
        if(h.members.getFirst()!=n) return;
        if(h.line<0) {
            long here=h.members.stream().filter(o->visits.get(o).arrived>=0).count();
            if(here<h.members.size() && g.time<h.gatherBy) return;
            if(here<2) { end(h); return; }
        } else if(g.time<h.next) return;
        if(++h.line>=h.lines.length) { end(h); return; }
        for(Npc o:h.members) visits.get(o).deadline=g.time+TURN*2;
        List<Npc> here=h.members.stream().filter(o->visits.get(o).arrived>=0).toList();
        if(here.isEmpty()) { end(h); return; }
        Line line=h.lines[h.line];
        h.speaker=here.get(h.line%here.size());
        h.next=g.time+TURN;
        h.speaker.reply=line.gesture; h.speaker.replyAt=g.time;
        g.ai.say(h.speaker,line.words);
        rpg.render.Faces.react(g,h.speaker,dark.klasp.Social.face(line.gesture),line.gesture.seconds+.6);
        int k=0;
        // not all at once like a row of nodding dogs
        for(Npc o:here) if(o!=h.speaker) { o.reply=line.reaction; o.replyAt=g.time+1+.3*k++; if(line.reaction==Npc.Reply.LAUGH) rpg.render.Faces.react(g,o,rpg.render.Faces.Mood.LAUGHING,3.2); }
    }
    private void end(Huddle h) { for(Npc o:h.members) { Visit v=visits.get(o); if(v!=null) v.deadline=g.time; } }

    private record Exchange(String ask, Npc.Reply gesture, String answer, Npc.Reply response) {}
    private static final Exchange[] CHATS={
        new Exchange("Got a minute?",Npc.Reply.WAVE,"Just one. What's up?",Npc.Reply.NOD),
        new Exchange("Want to grab a bite?",Npc.Reply.SHRUG,"Thanks, I just ate.",Npc.Reply.SHAKE),
        new Exchange("Hey! Good to see you.",Npc.Reply.WAVE,"You too. How's it going?",Npc.Reply.WAVE),
        new Exchange("Walk with me?",Npc.Reply.NOD,"Give me a second.",Npc.Reply.STOP),
        new Exchange("Any plans for later?",Npc.Reply.NOD,"Still figuring it out.",Npc.Reply.SHRUG),
        new Exchange("Did I miss anything?",Npc.Reply.SHRUG,"It's been quiet.",Npc.Reply.SHAKE)
    };
    private static final Exchange PHOTO=new Exchange("Take a look at this.",Npc.Reply.NOD,"Where did you take that?",Npc.Reply.SHRUG);
    private static final Exchange RAIN=new Exchange("Still raining out there?",Npc.Reply.SHRUG,"Yeah. Stay inside a bit.",Npc.Reply.NOD);
    private static final Exchange LATE=new Exchange("Heading home soon?",Npc.Reply.WAVE,"In a little while.",Npc.Reply.NOD);
    private static final Exchange EARLY=new Exchange("Morning! Sleep well?",Npc.Reply.WAVE,"I could use another hour.",Npc.Reply.SHAKE);
    private static final Exchange HURT=new Exchange("Are you hurt?",Npc.Reply.STOP,"I need to sit down.",Npc.Reply.NOD);

    private Exchange conversation(Npc first,Npc second) {
        if(second.hp<.55f*second.maxHp()) return HURT;
        if("TOURIST".equals(first.routine.visitor) || "nosy".equals(first.routine.trait)) return PHOTO;
        int index=Math.floorMod(first.id*31+second.id+first.routine.beats,CHATS.length);
        if((index&1)==0) {
            if(g.timeSystem.weather.rain>.15f) return RAIN;
            if(g.state.hourOfDay()>=19) return LATE;
            if(g.state.hourOfDay()<10) return EARLY;
        }
        return CHATS[index];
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

    private Furniture playerFixture;
    private double playerUntil, nextInspection;
    private float startX,startZ;

    /**
     * Chris: somebody's sat on it, lying in it or has their hands on it, this second. Looked up fresh from where people really
     * are, so there's nothing to forget to clear. Being on the way doesn't count, Hoodie, not against the player.
     */
    public boolean used(Furniture f) {
        int on=0;
        for(Npc n:g.npcs) {
            if(!n.alive || !n.loaded || n.ragdoll!=0 || Math.abs(n.x-f.x)>8 || Math.abs(n.z-f.z)>8 || Math.abs(n.y-f.floor)>1.5) continue;
            boolean over=n.x>f.x0-.5f && n.x<f.x1+1.5f && n.z>f.z0-.5f && n.z<f.z1+1.5f;
            if(n.abed==f && n.bedK>0 || n.seated && n.seatDown && n.seatFurniture==f.id
                    || over && n.riseSince>=0 && n.riseDown && g.time-n.riseSince<rpg.ai.Seating.EASE) on++;
        }
        if(on>0 && on>=(f.kind.bed() ? dark.smart.Beds.room(f) : f.places())) return true;
        if(f.seat() || g.city.smart.counters.counter(f)) return false;
        if(g.city.smart.cookingAt(f,g.player)) return true;
        for(var e:visits.entrySet()) {
            Npc n=e.getKey(); Visit v=e.getValue(); if(v.fixture!=f || v.arrived<0 || v.use==FixtureActivity.DANCE) continue;
            if(!n.alive || !n.loaded || n.ragdoll!=0 || n.restraint!=0 || n.fightTarget!=0 || n.fearOf!=0 || n.duty!=null) continue;
            float[] at=v.approach; if(at==null ? n.distTo(f.x,f.z)<3 : n.distTo(at[0],at[2])<1.2) return true;
        }
        return false;
    }
    public boolean available(Furniture f,Actor user) {
        if(user==g.player) return !used(f);
        if (f.taken(g,user.id) || user instanceof Npc n && g.ai.brain().seating.refused(n,f)) return false;
        boolean player=user==g.player;
        if(g.city.smart.cookingAt(f,user)) return false;
        if(g.city.smart.dancing.playing(f)) return user==g.player || g.city.smart.dancing.room(f,user);
        if(g.city.smart.counters.counter(f)) return g.city.smart.counters.room(f,user);   // there's a line for that
        if(!player && (f==playerFixture || g.city.smart.holds(f))) return false;
        // Jim: hands on it beats having your eye on it. Somebody still walking over loses it to the player, and only to him
        if(f.places()>1) {
            long coming=visits.entrySet().stream().filter(e->e.getValue().fixture==f && e.getKey()!=user && e.getKey().seatFurniture!=f.id).count();
            return player || f.seatedOn(g)-(user instanceof Npc n && n.seatFurniture==f.id ? 1 : 0)+coming<f.places();
        }
        for(var entry:visits.entrySet()) if(entry.getValue().fixture==f && entry.getKey()!=user && (!player || entry.getValue().arrived>=0)) return false;
        return true;
    }

    /** Leave a fixture, photo or conversation free for others while attending to an incident. */
    public void interrupt(Npc n) {
        Visit v=visits.remove(n);
        if(v==null) return;
        if(n.routine!=null) n.routine.beatUntil=g.time+4;
        if(n.seatFurniture!=0) g.ai.brain().seating.stand(n);
        if(v.fixture!=null) { n.letGo(g.time); n.danceUntil=-1; }   // Jim: hand out of it, or he pays for his crisps while he's running for his life
        if(n.smoking!=null) n.smoking.discarding=true;
        if(v.partner!=null) {
            Visit peer=visits.get(v.partner);
            if(peer!=null && peer.partner==n) {
                peer.partner=null;
                peer.raised=false;
                peer.deadline=g.time+1.5;
            }
        }
    }

    public void beginBreak(Furniture f) {
        playerFixture=f;
        playerUntil=g.time+6;
        startX=g.player.x; startZ=g.player.z;
    }

    public void reset() {
        playerFixture=null;
        nextInspection=0;
        for(Npc n:visits.keySet()) { n.phoneUp=0; n.leisure=Leisure.NONE; n.leisureBlend=0; }
        visits.clear(); sick.clear();
        asked.clear();
        nextHuddle.clear();
    }

    private boolean wet(DevCity.Place place) {
        return !place.has("indoors") && g.timeSystem.weather.rain>.15f;
    }

    private boolean sunny() {
        double hour=g.state.hourOfDay();
        return hour>=9 && hour<17 && g.timeSystem.weather.overcast<.65f && g.timeSystem.weather.rain<.04f;
    }

    public void update(float dt) {
        if(playerFixture!=null) {
            var p=g.player;
            if(g.time>=playerUntil || !p.alive || p.cs.busy() || p.restraint!=0 || p.ragdoll!=0
                    || Math.hypot(p.x-startX,p.z-startZ)>.35 || FixtureActivity.of(playerFixture)==null || g.wreckage.damaged(playerFixture)
                    || playerFixture.sitter!=0 && !playerFixture.seat()) playerFixture=null;
            else if(FixtureActivity.of(playerFixture)==FixtureActivity.REST)
                p.stamina=Math.min(p.maxStamina(),p.stamina+dt*5);
        }
        for(var it=visits.entrySet().iterator();it.hasNext();) {
            var e=it.next();
            Npc n=e.getKey();
            Visit v=e.getValue();
            if(!n.alive || !n.loaded || n.routine==null || n.goal!=Brain.Goal.CITY || g.time-v.last>1.5
                    || n.ragdoll!=0 || n.restraint!=0 || g.law.inCustody(n)
                    || wet(v.place)!=(v.scene==Scene.SHELTER) || n.fightTarget!=0
                    || v.fixture!=null && (!v.use.still(v.fixture) || g.wreckage.damaged(v.fixture) || !available(v.fixture,n) && !beaten(v) || n.duty!=null)
                    || v.activity==Leisure.SUNBATHE && !sunny()) {
                // Departing visitors may already have lost their routine.
                if(n.routine!=null) n.routine.beatUntil=-1;
                if(v.fixture!=null) { n.letGo(g.time); n.danceUntil=-1; }   // cuffed with his arm still in the vending machine, brilliant
                told(n,"dropped in the round",v);
                it.remove();
                v=null;
            }
            if(v!=null) n.phoneUp=v.raised ? Math.min(1,n.phoneUp+dt*3) : Math.max(0,n.phoneUp-dt*4);
        }
        boolean inspect=g.time>=nextInspection && g.wreckage!=null && !g.wreckage.states.isEmpty();
        if(inspect) nextInspection=g.time+1;
        for(Npc n:g.npcs) {
            Visit v=visits.get(n);
            if(inspect && v==null && n.loaded && n.alive && n.goal==Brain.Goal.CITY && n.routine!=null)
                life.works.notice(g,n);
            dark.life.Intoxication.tick(n,dt);
            if(inspect && v==null) dark.life.DrugAction.idle(g,n);
            if(n.drugAction!=null) n.drugAction.tick(g,n,dt);
            if(n.smoking!=null) {
                if(!n.smoking.rolled && (v==null || v.activity!=Leisure.SMOKE)) n.smoking.discarding=true;
                dark.life.Smoking.tick(g,n,dt,n.smoking.age%3.6f<1.8f);
            }
            if(n.phoneUp>0 && v==null && !n.filming) n.phoneUp=Math.max(0,n.phoneUp-dt*4);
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

    /** A spot for passing the time, not for working at. Staff were "seeing to the chat1", whatever the hell that is. */
    static boolean slot(String key) { return key.matches("(chat|sun|shelter|walk)\\d|view|pause|map|selfie|focus"); }
    private boolean free(DevCity.Place p,String slot) {
        for(Visit v:visits.values()) if(v.place==p && v.slot.equals(slot)) return false;
        return true;
    }

    private Visit pause(DevCity.Place p, String slot, Leisure activity) {
        Visit v=new Visit(p,Scene.BREAK,slot,g.time);
        v.activity=activity;
        return v;
    }

    /** The player got there first. Only things you use in turn: a seat's just taken. */
    private boolean beaten(Visit v) { return v.fixture!=null && v.fixture.service!=null && g.city.smart.holds(v.fixture); }
    public boolean waiting(Npc n) { Visit v=visits.get(n); return v!=null && v.waiting>=0; }
    /** Whoever got sick of waiting, for what, and till when they've had enough of it. */
    private record Sick(Furniture f,double until) {}
    private final Map<Npc,Sick> sick=new LinkedHashMap<>();
    /** Out of the way, eyes on it, and only so much patience. */
    private boolean queue(Npc n,Visit v) {
        Routine r=n.routine; Furniture f=v.fixture;
        if(v.waiting<0) {
            v.waiting=g.time; v.arrived=-1; v.spoke=false; v.aside=aside(n,f); n.letGo(g.time);
            if(n.distTo(g.player)<6) g.ai.say(n,g.ai.fresh(n,"I'll wait.","After you, then.","You gonna be long?"));
        }
        if(g.time-v.waiting>11+8*g.roll(n.id,r.beats*37L)) {
            sick.values().removeIf(s->g.time>=s.until);
            sick.put(n,new Sick(f,g.time+150)); visits.remove(n); r.beat=r.doing=""; r.beatUntil=-1; r.beatX=Float.NaN;
            if(n.distTo(g.player)<8) g.ai.say(n,g.ai.fresh(n,"Forget it.","I haven't got all day.","Keep it. I'm gone."));
            return false;
        }
        v.deadline=g.time+14;
        r.beatX=v.aside[0]; r.beatZ=v.aside[2]; r.doing=r.beat="waiting for the "+f.label();
        if(!life.travel(n,v.aside[0],v.aside[1],v.aside[2],.4f)) return true;
        g.ai.desire(n,AiSystem.A_HOLD);
        n.wantYaw=(float)Math.atan2(n.x-f.x,n.z-f.z);
        return true;
    }
    /** Off to one side and a step back, whichever's nearer. Where they are now if there's no room. */
    private float[] aside(Npc n,Furniture f) {
        float[] o=f.front(), best={n.x,n.y,n.z}; double least=Double.MAX_VALUE;
        float out=Math.min(f.width(),f.depth())*.5f+1.9f;
        for(float side:new float[]{1.1f,-1.1f,2,-2}) {
            float x=f.x+o[0]*out-o[1]*side, z=f.z+o[1]*out+o[0]*side;
            if(!g.vox.navigation.validPoint(x,f.floor,z,door->false) || Math.hypot(x-g.player.x,z-g.player.z)<1.2
                    || g.npcs.stream().anyMatch(q->q!=n && q.alive && q.loaded && Math.hypot(q.x-x,q.z-z)<.8)) continue;
            double d=Math.hypot(n.x-x,n.z-z); if(d<least) { least=d; best=new float[]{x,f.floor,z}; }
        }
        return best;
    }
    private Visit fixture(Npc n,DevCity.Place p) { return fixture(n,p,null); }
    /** Off you go to that one, if you want it and nobody's got it. Same rules as if they'd thought of it themselves. */
    public boolean send(Npc n,DevCity.Place p,Furniture f) {
        Visit v=n.routine==null ? null : fixture(n,p,f);
        if(v==null) return false;
        take(n,v);
        return true;
    }
    /** Who's got it, and whether they're there yet. Null: nobody. */
    public Npc user(Furniture f,boolean arrived) {
        for(var e:visits.entrySet()) if(e.getValue().fixture==f && (!arrived || e.getValue().arrived>=0)) return e.getKey();
        return null;
    }
    private Visit fixture(Npc n,DevCity.Place p,Furniture only) {
        Visit best=null;
        double score=Double.MAX_VALUE;
        for(Furniture f:g.objects.furniture) {
            if(only!=null && f!=only) continue;
            boolean say=only!=null && traced==n;
            if(say) System.out.printf("      (claim) %s and the %s: %.1f m off, had enough of it %b, wrecked %b, in the place %b%n",n.name,f.label(),Math.hypot(n.x-f.x,n.z-f.z),sick.get(n)!=null && sick.get(n).f==f && g.time<sick.get(n).until,g.wreckage.damaged(f),p.inside(f.x,f.z));
            if(Math.abs(f.x-n.x)>9 || Math.abs(f.z-n.z)>9) continue;
            Sick s=sick.get(n); if(s!=null && s.f==f && g.time<s.until) continue;
            var use=FixtureActivity.of(g,n,f);
            if(say) System.out.printf("      (claim) wants %s, free %b, floor %.2f and they're at %.2f%n",use,available(f,n),(float)f.floor,n.y);
            if(use==null || g.wreckage.damaged(f) || !p.inside(f.x,f.z) || Math.abs(f.floor-n.y)>1 || !available(f,n)) continue;
            double distance=Math.hypot(n.x-f.x,n.z-f.z);
            if(distance>9) continue;
            double cost=distance+g.roll(n.id+f.id,n.routine.beats)*4;
            if(use==FixtureActivity.REST) cost-=n.fatigue*7;
            if(use==FixtureActivity.MAP && "TOURIST".equals(n.routine.visitor)) cost-=4;
            if(use==FixtureActivity.READ && "quiet".equals(n.routine.trait)) cost-=3;
            if(use==FixtureActivity.SNACK) cost-=n.hunger*10;
            if(use==FixtureActivity.CASH || use==FixtureActivity.MUSIC || use==FixtureActivity.LIFT) cost-=5;
            if(cost>=score) continue;
            for(int i=0;i<(f.service==null?4:1);i++) {
                double angle=f.yaw()+i*Math.PI*.5;
                float x=f.x-(float)Math.sin(angle)*(f.width()*.5f+.55f);
                float z=f.z-(float)Math.cos(angle)*(f.depth()*.5f+.55f);
                if(!g.vox.navigation.validPoint(x,f.floor,z,door->false)) { if(say) System.out.println("      (claim) nowhere to stand in front of it"); continue; }
                if(say) for(var e:visits.entrySet()) if(e.getKey()!=n && e.getValue().approach!=null && Math.hypot(e.getValue().approach[0]-x,e.getValue().approach[2]-z)<1) System.out.println("      (claim) "+e.getKey().name+" is stood there: "+e.getValue().scene+" "+(e.getValue().fixture==null ? "-" : e.getValue().fixture.label()));
                // his own place doesn't count, he's allowed to change his mind about it
                // at a counter there's a line for that
                if(!g.city.smart.counters.counter(f) && visits.entrySet().stream().anyMatch(e->e.getKey()!=n && e.getValue().approach!=null &&
                        Math.hypot(e.getValue().approach[0]-x,e.getValue().approach[2]-z)<1)) continue;
                best=new Visit(p,Scene.FIXTURE,"fixture/"+f.id,g.time);
                best.fixture=f; best.use=use; best.activity=use.pose; best.approach=new float[]{x,f.floor,z};
                score=cost;
                break;
            }
        }
        return best;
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
        // gasping for one: that comes before photos and small talk
        if(g.time>=r.nextSmoke && n.hp>n.maxHp()*.7f && p.has("pause") && !p.has("indoors") && free(p,"pause")
                && dark.item.CityItems.PACKS.stream().anyMatch(d->n.inv.has(d,1))) {
            r.nextSmoke=g.time+200+200*g.roll(n.id,r.beats*67L);
            return pause(p,"pause",Leisure.SMOKE);
        }
        if(n.duty==null && (Math.floorMod(n.id+r.beats,3)==1 || n.fatigue>.7f)) {
            Visit object=fixture(n,p);
            if(object!=null) return object;
        }
        if(!p.has("chat0")) return null;
        // The fountain is a photo spot. Leave the other slots open for
        // conversations and give the next visitor a turn after each break.
        if (p.use == DevCity.Use.PLAZA && p.has("view") && free(p,"view") && r.pet==null)
            return new Visit(p, "TOURIST".equals(r.visitor) || "nosy".equals(r.trait) ? Scene.PHOTO : Scene.TEXT, "view", g.time);
        // sun's out, there's a beach: what the hell else are they here for
        if(p.has("sun0") && sunny() && Math.floorMod(n.id+r.beats,3)!=0)
            for(int i=0;i<2;i++) if(p.has("sun"+i) && free(p,"sun"+i))
                return pause(p,"sun"+i,Leisure.SUNBATHE);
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
        if(r.beats%3==2) return null;
        int choice=(int)Math.floorMod(n.id+5L*r.beats,7);
        if(tourist && free(p,"view") && p.has("view") && choice<4)
            return pause(p,"view",choice<2?Leisure.MAP:Leisure.SELFIE);
        // the map board's as good a place to stop as any when the other spot's gone
        String spot=p.has("pause") && free(p,"pause") ? "pause" : p.has("map") && free(p,"map") ? "map" : null;
        if(spot!=null && choice<5 && !"nosy".equals(r.trait)) {
            r.drank=!r.drank && !"quiet".equals(r.trait);   // not the same bloody thing every time they stop
            return pause(p,spot,r.drank?Leisure.DRINK:Leisure.READ);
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
        asked.put(n,new Ask(p,g.time));
        if(asked.size()>64) asked.values().removeIf(a->g.time-a.at>4);
        if(v!=null && (v.place!=p || wet(v.place)!=(v.scene==Scene.SHELTER) || g.time>=v.deadline
                || v.pet!=null && (!v.pet.alive || v.pet.owner!=n.id || v.pet.command!=Animal.Command.FOLLOW || v.pet.commandBy!=n.id)
                || v.partner!=null && (!visits.containsKey(v.partner) || visits.get(v.partner).partner!=n))) {
            if(v.arrived>=0 && g.time>=v.deadline && v.scene!=Scene.SHELTER) life.drives.enjoyed(n);   // did it, didn't just turn up
            visits.remove(n);
            // it's on. Now sit down and watch it, that was the point
            Furniture seat=v.use==FixtureActivity.WATCH && v.arrived>=0 && v.fixture.state==1 ? g.city.smart.seatFor(n,v.fixture) : null;
            if(seat!=null && available(seat,n)) {
                Visit w=new Visit(p,Scene.FIXTURE,"fixture/"+seat.id,g.time);
                w.fixture=seat; w.use=FixtureActivity.REST; w.approach=new float[]{seat.x,seat.floor,seat.z};
                take(n,w);
                return true;
            }
            r.beatUntil=-1;
            return false;
        }
        if(v==null) {
            // three loose people in one spot is a conversation. doesn't matter if they were halfway through staring at a tree
            double hour=g.state.hourOfDay();
            v=wet(p) || hour<7 || hour>=22 ? null : huddle(n,p);
            if(v==null) {
                if(!wet(p) && g.time<r.beatUntil && (r.pet==null || g.time<r.nextWalk)) return false;
                v=choose(n,p);
            }
            if(v==null) return false;
            take(n,v);
        }
        v.last=g.time;
        if(v.fixture!=null && (!v.use.still(v.fixture) || g.wreckage.damaged(v.fixture) || !available(v.fixture,n) && !beaten(v))) {
            visits.remove(n);
            return false;
        }
        if(beaten(v)) return queue(n,v);
        if(v.waiting>=0) { v.waiting=-1; v.aside=null; v.deadline=g.time+14; }   // about time
        if(v.use==FixtureActivity.DANCE) {
            float[] spot=g.city.smart.dancing.spot(n,v.fixture);
            if(spot==null) { visits.remove(n); r.beatUntil=-1; return false; }
            v.approach=spot; r.beatX=spot[0]; r.beatZ=spot[2]; r.doing=r.beat="dancing";
            if(!life.travel(n,spot[0],spot[1],spot[2],.35f)) return true;
            if(v.arrived<0) { v.arrived=g.time; v.deadline=g.time+18+22*g.roll(n.id,r.beats*13L); }
            g.ai.desire(n,AiSystem.A_HOLD); g.city.smart.dancing.move(n);
            // at whoever's nearest, else at the music, and round a bit as it goes
            n.wantYaw=(float)(Math.atan2(n.x-v.fixture.x,n.z-v.fixture.z)+.8*Math.sin(g.time*.45+n.id));
            return true;
        }
        if(v.use==FixtureActivity.ORDER || v.use==FixtureActivity.CASH && g.city.smart.counters.counter(v.fixture)) {
            // been served, or somebody's cleared the line: not straight back to the end of it
            float[] spot=v.spoke && g.city.smart.counters.place(v.fixture,n)<0 ? null : g.city.smart.counters.wait(n,v.fixture);
            if(spot==null) { visits.remove(n); r.beatUntil=-1; return false; }
            v.approach=spot; v.spoke=true; v.deadline=g.time+14;
            r.beatX=spot[0]; r.beatZ=spot[2]; boolean front=g.city.smart.counters.place(v.fixture,n)==0, bank=v.use==FixtureActivity.CASH;
            r.doing=r.beat=bank ? !front ? "waiting for the cash machine" : "at the cash machine" : front ? "ordering a drink" : "waiting to be served";
            if(life.travel(n,spot[0],spot[1],spot[2],.4f)) { g.ai.desire(n,AiSystem.A_HOLD); n.wantYaw=(float)Math.atan2(n.x-v.fixture.x,n.z-v.fixture.z); }
            return true;
        }
        float[] at=v.approach!=null ? v.approach : p.point(v.slot);
        r.beatX=at[0]; r.beatZ=at[2];
        r.doing=r.beat=switch(v.scene) {
            case FIXTURE -> v.use.doing+" at "+v.fixture.label();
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
            case GROUP -> v.huddle.line<0 ? "joining the others" : "talking with the others";
        };
        if(v.fixture!=null && v.fixture.seat()) {
            if(!g.ai.brain().seating.sitOn(n,v.fixture)) return !g.ai.brain().seating.refused(n,v.fixture);
        } else if(!life.travel(n,at[0],at[1],at[2],reach(n,v))) { v.arrived=-1; v.raised=false; return true; }
        g.ai.desire(n,AiSystem.A_HOLD);
        if(v.arrived<0) v.arrived=g.time;
        double elapsed=g.time-v.arrived;
        switch(v.scene) {
            case FIXTURE -> {
                Furniture f=v.fixture;
                if(!f.seat()) n.wantYaw=(float)Math.atan2(n.x-f.x,n.z-f.z);
                v.deadline=v.arrived+v.use.seconds();
                Furniture on=f.seat() ? g.city.smart.watching(n) : null;
                if(on!=null) { v.deadline=v.arrived+40; r.doing=r.beat="watching television"; }
                if(!v.spoke && elapsed>.8) {
                    v.spoke=true;
                    boolean did=f.service==null ? f.perform(g,n,"fixture_break",g.state.newRequestId()).committed() : v.use.use(g,n,f,0).committed();
                    if(!did) v.deadline=g.time;
                }
            }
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
                if(v.exchange==null) v.exchange=peer.exchange=v.second
                        ? conversation(v.partner,n) : conversation(n,v.partner);
                boolean share=v.exchange==PHOTO && !v.second;
                v.raised=share && g.time-start>(v.second?3:.5) && g.time-start<(v.second?5.8:2.8);
                if(v.raised) r.doing="showing a picture to "+v.partner.name;
                if(!v.spoke && g.time-start>(v.second?3:.4)) {
                    v.spoke=true;
                    var news=dark.ai.MarketWitness.recent(g,n);
                    if(news!=null && !news.withheld && !news.reported && !v.second
                            && g.ai.rumors.tell(n,v.partner,news,false)) {
                        v.raised=false;
                        peer.spoke=true;
                        break;
                    }
                    n.reply=v.second ? v.exchange.response : v.exchange.gesture;
                    n.replyAt=g.time;
                    g.ai.say(n,v.second ? v.exchange.answer : v.exchange.ask);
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
            case GROUP -> converse(n,v);
        }
        return true;
    }
}
