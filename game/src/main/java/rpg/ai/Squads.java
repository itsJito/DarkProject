package rpg.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.SquadPlan.Arm;
import rpg.ai.SquadPlan.Job;
import rpg.ai.SquadPlan.Play;
import rpg.ai.SquadPlan.Post;
import rpg.item.ItemDef;

/** Short-lived communicated group orders. Membership requires local perception, shared duty/faction and a common foe. */
public final class Squads {
    /** Who counts as one of theirs. What they do about it is the Play. */
    enum Doctrine { WATCH, RAID, FAMILY }
    /** post null: they're the one being looked after. */
    record Order(Post post,int side,float x,float z,Crew crew) { double until(){return crew.until;} }
    /** One lot in one fight, for as long as it lasts. They used to get a fresh plan per enemy, so five men on five men was five bosses. */
    static final class Crew {
        Play play; long foe, leader, principal;
        float fx, fz;
        final Map<Long,Order> orders=new HashMap<>();
        Map<Long,Job> jobs=new HashMap<>();
        double until, keep=-99, since, spokenAt=-99, sharedAt=-99, insideAt=-99;
        /** Lying in wait: off the moment somebody knows. */
        long threat; double threatAt;   // who the guards are stood in front of
        double sprungAt=-1;
        /** Hunting: which way the line's walking, how far it's got. */
        float ox, oz, dx, dz; int leg; double legAt;
        final Set<Long> there=new HashSet<>();
    }
    private final List<Crew> crews=new ArrayList<>();
    private final Rpg g;
    /** The live game, for the doctrine lookup: a made man is a citizen by role, the Family is in the city's books. */
    private static Rpg game;
    Squads(Rpg g) { this.g=g; game=g; }
    static Rpg game() { return game; }
    /** On the books of the Family or a gang. */
    static boolean family(Npc n) { return game!=null && game.city!=null && game.city.roles.crew(n.id)!=null; }
    public static boolean crewed(Npc n) { return family(n); }
    /** Two of the same crew (police with police, the Family with the Family...), for code outside the squad logic. */
    public static boolean crew(Npc a,Npc b) { return allied(a,b); }
    static boolean allied(Npc a,Npc b) {
        Doctrine doctrine=doctrine(a);
        return doctrine!=null && doctrine==doctrine(b) && a.team==b.team
                && (doctrine==Doctrine.FAMILY ? game.city.roles.sameFamily(a.id,b.id) : (doctrine==Doctrine.RAID ? Math.hypot(a.spawnX-b.spawnX,a.spawnZ-b.spawnZ)<20 : a.homeJurisdiction.equals(b.homeJurisdiction)));
    }
    private static Doctrine doctrine(Npc n) {
        Doctrine d=switch(n.role){case GUARD,OFFICER->Doctrine.WATCH;case MUGGER,THUG->Doctrine.RAID;default->null;};
        // the Family fights as a crew: anyone on its books backs anyone else on them, wherever they were picked up
        if(d==null && family(n))d=Doctrine.FAMILY;
        return d;
    }
    /**
     * Whether two of a crew know where each other are: not the eyes-front vision cone (a partner shoulder to shoulder
     * is never "seen" by it, so no squad ever formed in a firing line) but a clear line between them, or the radio for
     * police, or just being right there.
     */
    static boolean inTouch(Rpg g,Npc a,Npc b) {
        float d=a.distTo(b);
        if(d<3)return true;
        if(a.watch() && b.watch() && d<40)return true;
        return d<24 && g.vox.sight(a.x,a.eyeY(),a.z,b.x,b.eyeY(),b.z);
    }

    /** The lot somebody's in at the moment, a few seconds of nothing happening included. */
    Crew of(Npc n) { for(Crew c:crews)if(c.orders.containsKey(n.id) && (g.time-c.until<6 || g.time<c.keep))return c; return null; }
    /** Their last order, stale or not: who was watching the back door doesn't change because the shooting stopped for a second. */
    Order held(Npc n) { Crew c=of(n); return c==null?null:c.orders.get(n.id); }
    private boolean same(Crew c,Actor foe) { return c.foe==foe.id || Math.hypot(c.fx-foe.x,c.fz-foe.z)<10 || together(g.actor(c.foe),foe); }
    /** Two of the same lot, near enough each other: that's one fight, not two. */
    private static boolean together(Actor a,Actor b) { return a instanceof Npc x && b instanceof Npc y && x.distTo(y)<32 && allied(x,y); }
    /** Up to the neck in it, or was a second ago. No time for chatting, or for being sad about it. */
    public static boolean busy(Rpg g,Npc n) { return n.fightTarget!=0 || n.squadPost!=null && n.squadPlay!=Play.MANHUNT && g.time-n.squadAt<6 || g.city!=null && g.city.compounds!=null && (g.city.compounds.busy(n) || g.city.raids.on(n) && g.city.raids.now.phase!=dark.law.Raids.Phase.SEARCH); }
    /** Walking a line. It isn't much of a line with somebody off having a chat. */
    static boolean hunting(Rpg g,Npc n) { return n.squadPlay==Play.MANHUNT && g.time-n.squadAt<3; }
    /** The lot looking after him right now, if there's still a fight on. */
    Crew detail(Npc n) {
        for(Crew c:crews)if(c.principal==n.id && c.play==Play.PROTECT && g.time-c.until<6)return c;
        return null;
    }
    /** Whoever's still a problem for him: the one the plan's about, the one the guards are watching, or the one he was after. */
    Actor trouble(Crew c,Npc boss) {
        for(long id:new long[]{c.foe,c.threat,boss.fightTarget,boss.hunt==null?0:boss.hunt.target})
            if(id!=0 && g.actor(id) instanceof Actor a && a.alive && !(a instanceof Npc f && (game.city.recovery.isDowned(f) || g.law.inCustody(f))))return a;
        return null;
    }
    /** Somebody's got a detail round him, or had a second ago. */
    boolean boss(Npc n) { for(Crew c:crews)if(c.principal==n.id)return true;return false; }
    /** The one the plan's built round. It doesn't swing about every time somebody else looks at somebody else. */
    private Actor mark(Crew c,List<Npc> members,Actor foe) {
        Actor was=g.actor(c.foe);
        if(was==null || was==foe || !was.alive || was instanceof Npc n && game.city.recovery.isDowned(n))return foe;
        for(Npc m:members)if(m.fightTarget==was.id && g.ai.canSee(m,was))return was;
        return foe;
    }

    Order order(Npc caller,Actor foe) {
        Doctrine doctrine=doctrine(caller);if(doctrine==null)return null;
        crews.removeIf(c->g.time-c.until>8 && g.time>c.keep);
        Crew crew=null;
        for(Crew c:crews)if(c.play!=Play.MANHUNT && c.orders.containsKey(caller.id) && same(c,foe)) { crew=c; break; }
        if(crew!=null && g.time<=crew.until && g.actor(crew.leader) instanceof Npc leader && leader.alive && (leader==caller || inTouch(g,caller,leader)))return crew.orders.get(caller.id);
        if(!g.ai.canSee(caller,foe))return null;
        List<Npc> members=new ArrayList<>();members.add(caller);
        for(Npc other:g.npcs)if(other!=caller && other.alive && other.loaded && other.combatant() && sameFight(other,foe) && allied(caller,other)
                && caller.distTo(other)<(caller.watch()?30:24) && inTouch(g,caller,other))members.add(other);
        if(members.size()<2)return null;
        members.sort(Comparator.comparingLong(n->n.id));
        if(crew==null)for(Crew c:crews)if(c.play!=Play.MANHUNT && same(c,foe) && members.stream().anyMatch(m->c.orders.containsKey(m.id))) { crew=c; break; }
        boolean fresh=crew==null;
        if(fresh) { crew=new Crew(); crew.since=g.time; crews.add(crew); }
        else if(!crew.orders.containsKey(caller.id) && g.time<=crew.until)for(Npc m:g.npcs)if(m!=caller && m.alive && crew.orders.containsKey(m.id) && !members.contains(m))members.add(m);   // a latecomer joins the plan, he doesn't replace it
        // that's him. That's who they've been walking about looking for
        if(fresh && crews.stream().anyMatch(c->c.play==Play.MANHUNT && c.foe==foe.id && c.orders.containsKey(caller.id))) { crew.spokenAt=g.time;caller.sign(Actor.SIGN_POINT,g.time);g.ai.say(caller,"Found him! Over here, over here!"); }
        final Crew plan=crew;
        final Actor mark=mark(crew,members,foe);
        Npc boss=principal(caller,mark);
        Play play=play(doctrine,crew,members,mark,boss);
        crew.play=play; crew.foe=mark.id; crew.fx=mark.x; crew.fz=mark.z; crew.principal=boss==null?0:boss.id;
        List<Npc> working=new ArrayList<>(members); working.remove(boss);
        List<SquadPlan.Member> sheet=new ArrayList<>();
        for(Npc n:working)sheet.add(member(n,mark,boss));
        crew.jobs=SquadPlan.assign(play,sheet,crew.jobs);
        Npc anchor=working.stream().filter(n->on(plan,n,Post.ANCHOR)).findFirst().orElse(working.isEmpty()?boss:working.getFirst());
        float dx=anchor.x-mark.x,dz=anchor.z-mark.z,len=Math.max(0.1f,(float)Math.hypot(dx,dz));dx/=len;dz/=len;
        crew.orders.clear(); crew.until=g.time+3;
        int beside=0;
        for(Npc n:working) {
            Job job=crew.jobs.get(n.id);
            float[] at=gunner(anchor)||gunner(n)?place(play,job,n,anchor,mark,boss,dx,dz,len,job.duty()==Post.SUPPRESSOR?beside++:0):hands(doctrine,job,anchor,mark,dx,dz,n==anchor);
            crew.orders.put(n.id,new Order(job.duty(),job.side(),at[0],at[1],crew));
        }
        if(boss!=null && members.contains(boss))crew.orders.put(boss.id,new Order(null,0,boss.x,boss.z,crew));
        Npc leader=working.stream().filter(n->on(plan,n,Post.CALLER)).findFirst().orElse(members.getFirst());
        crew.leader=leader.id;
        // once when it starts and now and then after, not every three seconds like a bloody parrot
        if(g.time-crew.spokenAt>(fresh?0:11) && play!=Play.AMBUSH) {
            crew.spokenAt=g.time; g.ai.say(leader,call(play,doctrine,leader.id+(long)(g.time/11)));
            if(g.time-leader.gunShotAt>.5 && leader.cs.reload<=0)leader.sign(Actor.SIGN_GO,g.time);
        }
        return crew.orders.get(caller.id);
    }
    private static boolean on(Crew c,Npc n,Post p) { Job j=c.jobs.get(n.id);return j!=null && j.duty()==p; }
    private static String call(Play play,Doctrine d,long seed) {
        String[] l=switch(play) {
            case PATROL->new String[]{"Hold the line. One around each side!","Keep him pinned! Somebody get an angle!"};
            case TACTICAL->new String[]{"On me! Point, go!","Push up! Cover the sides!"};
            case MILITARY->new String[]{"Base of fire here! Second team, go round!","Suppress and move!"};
            case STICKUP->new String[]{"Press them! Cut off the escape!","Get around him! Don't let him run!"};
            case PROTECT->new String[]{"Get the boss out of here!","On the boss! Close in on the boss!"};
            case HOLDOUT->new String[]{"Watch the doors! Nobody gets in!","Stay inside! Let them come to us!"};
            default->new String[]{"Pin 'em down! Go around, go around!","Spread out! Don't bunch up!"};
        };
        return l[(int)Math.floorMod(seed,l.length)];
    }

    // ------------------------------------------------------------------ what kind of fight
    private Play play(Doctrine doctrine,Crew crew,List<Npc> members,Actor foe,Npc boss) {
        if(boss!=null)return Play.PROTECT;
        if(doctrine!=Doctrine.WATCH) {
            // lying in wait lasts till it's blown, and it doesn't come back
            if(crew.play==Play.AMBUSH && crew.sprungAt<0) { if(!blown(crew,members,foe))return Play.AMBUSH; spring(crew,members); }
            else if((crew.play==null || crew.play==Play.CREW && crew.sprungAt<0 && g.time-crew.since<4) && gunner(members.getFirst()) && unaware(members,foe))return Play.AMBUSH;
            long in=members.stream().filter(n->roofed(n)).count();
            if(in*2>members.size() && !roofed(foe))return Play.HOLDOUT;
            if(crew.play==Play.HOLDOUT && in*2>members.size() && g.time>crew.insideAt+20 && members.stream().filter(n->g.ai.canSee(n,foe)).findFirst().orElse(null) instanceof Npc saw) {
                crew.insideAt=g.time;g.ai.say(saw,"They're in the house! They're inside!");
            }
            if(crew.play==Play.HOLDOUT && in*2>members.size())return Play.HOLDOUT;   // he's got in. nobody runs out past him
            return doctrine==Doctrine.RAID?Play.STICKUP:Play.CREW;
        }
        int swat=0,army=0;
        for(Npc n:members){var f=dark.law.Command.force(g,n);if(f==dark.law.Command.Force.SWAT)swat++;else if(f==dark.law.Command.Force.MILITARY)army++;}
        return army*2>members.size()?Play.MILITARY:swat*2>=members.size()?Play.TACTICAL:Play.PATROL;
    }
    /** Whoever runs this lot, if they're here and somebody's shooting at them. */
    private Npc principal(Npc caller,Actor foe) {
        if(!family(caller))return null;
        var org=g.city.roles.orgs.get(g.city.roles.crew(caller.id).org);
        if(org==null || !(g.actor(org.leader) instanceof Npc boss) || !boss.alive || !boss.loaded || g.law.inCustody(boss) || boss.distTo(caller)>18 || boss.distTo(foe)>45)return null;
        return boss;
    }
    private boolean noticed(Npc n,Actor foe) {
        if(g.time-n.gunShotAt<8 || g.time-n.cs.lastHurt<8 || g.city.firearms.shotNear(n))return true;
        // facing this way isn't the same as spotting a man stood still with his mouth shut
        if(foe instanceof Npc f)return f.fightTarget==n.id || f.hunt!=null && f.hunt.target==n.id || n.distTo(f)<(n.sneaking?10:14) && g.ai.canSee(f,n);
        // the player's looking if they're looking
        float to=(float)Math.atan2(-(n.x-foe.x),-(n.z-foe.z));
        return Math.abs(Actor.wrap(to-foe.aimYaw))<1.0f && g.vox.sight(foe.x,foe.eyeY(),foe.z,n.x,n.eyeY(),n.z);
    }
    private boolean unaware(List<Npc> members,Actor foe) {
        if(members.size()<3 || g.time-foe.gunShotAt<8)return false;
        for(Npc n:members)if(!gunner(n) || n.distTo(foe)<11 || noticed(n,foe))return false;
        return true;
    }
    private boolean blown(Crew c,List<Npc> members,Actor foe) {
        if(g.time-foe.gunShotAt<8 || g.time-c.since>16)return true;
        for(Npc n:members)if(noticed(n,foe) || n.distTo(foe)<9)return true;
        return false;
    }
    /** Checked every tick by whoever's waiting: the plan's only looked at every few seconds and he could be past by then. */
    boolean waiting(Crew c,Actor foe) {
        if(c.play!=Play.AMBUSH || c.sprungAt>=0)return false;
        List<Npc> m=new ArrayList<>();for(Npc n:g.npcs)if(n.alive && c.orders.containsKey(n.id))m.add(n);
        if(!blown(c,m,foe))return true;
        spring(c,m); return false;
    }
    private void spring(Crew c,List<Npc> members) {
        if(c.sprungAt>=0)return;
        c.sprungAt=g.time; c.until=Math.min(c.until,g.time+.6); c.spokenAt=g.time;
        for(Npc n:members){n.tactic=null;n.nextTactic=g.time;n.sneaking=false;}
        if(!members.isEmpty())g.ai.say(members.stream().filter(n->on(c,n,Post.ANCHOR)).findFirst().orElse(members.getFirst()),"Now! Light him up!");
    }

    // ------------------------------------------------------------------ who's who
    private SquadPlan.Member member(Npc n,Actor foe,Npc boss) {
        var style=dark.combat.FightStyle.of(g,n);
        Npc hurt=patient(n);
        return new SquadPlan.Member(n.id,n.hp/Math.max(1,n.maxHp()),n.eq.armor(),arm(n),style.flank(),style.suppress(),n.distTo(foe),boss==null?99:n.distTo(boss),hurt==null?99:n.distTo(hurt));
    }
    private static Arm arm(Npc n) {
        if(!gunner(n))return ranged(n)?Arm.PRECISION:Arm.NONE;
        var m=dark.item.Guns.model(n.main());
        return m==null?Arm.HANDGUN:switch(m.cls()){case PISTOL,REVOLVER->Arm.HANDGUN;case SMG->Arm.SMG;case SHOTGUN->Arm.SHOTGUN;case SNIPER_RIFLE,TACTICAL_RIFLE->Arm.PRECISION;case MACHINE_GUN->Arm.MACHINE_GUN;default->Arm.RIFLE;};
    }
    /** The nearest of theirs who's down and not past it, with nobody else on them. */
    Npc patient(Npc n) {
        Npc best=null;float near=SquadPlan.AID+1;
        for(Npc o:g.npcs)if(o!=n && !o.alive && g.city.recovery.revivable(o) && allied(n,o) && n.distTo(o)<near && !g.city.ems.coming(o.id) && !g.law.inCustody(o)) {
            boolean taken=false;for(Npc m:g.npcs)if(m!=n && m.alive && m.aiding==o.id && g.time-m.aidingAt<1.5){taken=true;break;}
            if(!taken){best=o;near=n.distTo(o);}
        }
        return best;
    }

    // ------------------------------------------------------------------ where
    private static float[] round(Actor foe,float dx,float dz,double degrees,float range) {
        double a=Math.atan2(dz,dx)+Math.toRadians(degrees);
        return new float[]{foe.x+(float)Math.cos(a)*range,foe.z+(float)Math.sin(a)*range};
    }
    /** A gun crew fights at range: nobody marches into the muzzles. */
    private float[] place(Play play,Job job,Npc n,Npc anchor,Actor foe,Npc boss,float dx,float dz,float len,int beside) {
        float range=Math.max(8,Math.min(16,len)); int s=job.side();
        if(play==Play.HOLDOUT && job.duty()!=Post.MEDIC) {
            float[] door=opening(anchor,foe,job.duty()==Post.REARGUARD);
            float[] at=door==null?null:inside(n,door,foe,job.duty()==Post.MARKSMAN?7:5);
            return at==null?new float[]{n.x,n.z}:at;
        }
        return switch(job.duty()) {
            case ANCHOR->new float[]{anchor.x,anchor.z};
            case SUPPRESSOR->{float side=(beside%2==0?3:-3)*(1+beside/2);yield new float[]{anchor.x+dx-dz*side,anchor.z+dz+dx*side};}
            case FLANKER->round(foe,dx,dz,55*s,range);
            // past the shoulder but not dead opposite, or he and the anchor end up shooting each other
            case CUTOFF->round(foe,dx,dz,112*s,range+2);
            case POINT->round(foe,dx,dz,14*s,Math.max(7,len-5));
            case MARKSMAN->{
                for(float r=Math.min(26,Math.max(17,len+6));r>=12;r-=3)for(int k=0;k<5;k++) {
                    float[] q=round(foe,dx,dz,(k+1)/2*(k%2==0?12:-12),r);
                    if(open(q[0],q[1]) && g.vox.sight(q[0],foe.y+1.1f,q[1],foe.x,foe.chestY(),foe.z))yield q;
                }
                yield new float[]{n.x,n.z};
            }
            case REARGUARD->new float[]{anchor.x+dx*4,anchor.z+dz*4};
            case CALLER->new float[]{anchor.x+dx*3-dz*2,anchor.z+dz*3+dx*2};
            case GUARDIAN->shield(boss==null?anchor:boss,foe,s);
            case MEDIC->{Npc p=patient(n);yield p==null?new float[]{n.x,n.z}:new float[]{p.x,p.z};}
        };
    }
    /** Between the boss and the gun, a shoulder either side. */
    /** The gun nearest the boss that any of the detail's got eyes on. Looked at four times a second, they've all got jobs to do. */
    Actor nearest(Crew c,Actor boss,Actor foe) {
        if(g.time<c.threatAt && g.actor(c.threat) instanceof Actor a && a.alive)return a;
        c.threatAt=g.time+.25;
        Actor best=foe;double near=foe.alive && !(foe instanceof Npc f && g.city.recovery.isDowned(f))?foe.distTo(boss):99;
        for(Actor a:g.actors()) {
            if(!a.alive || a.distTo(boss)>=near || !dark.item.CityItems.firearm(a.main()) || !together(a,foe) || a instanceof Npc n && (g.city.recovery.isDowned(n) || g.law.inCustody(n)))continue;
            for(long id:c.orders.keySet())if(g.actor(id) instanceof Npc m && m.alive && g.ai.canSee(m,a)){best=a;near=a.distTo(boss);break;}
        }
        c.threat=best.id; return best;
    }
    static float[] shield(Actor boss,Actor foe,int side) {
        float lead=Math.min(1,(float)Math.hypot(boss.vx,boss.vz)/3)*.6f;   // where he'll be, not where he was
        float x=foe.x-boss.x,z=foe.z-boss.z,l=Math.max(.1f,(float)Math.hypot(x,z)); x/=l; z/=l;
        return new float[]{boss.x+boss.vx*lead+x*1.35f-z*.75f*side,boss.z+boss.vz*lead+z*1.35f+x*.75f*side};
    }
    /** No guns: in close, one in front and the rest round the sides. */
    private static float[] hands(Doctrine doctrine,Job job,Npc anchor,Actor foe,float dx,float dz,boolean front) {
        if(front){float stand=doctrine==Doctrine.RAID?2.1f:3.4f;return new float[]{foe.x+dx*stand,foe.z+dz*stand};}
        if(job.duty()==Post.SUPPRESSOR||job.duty()==Post.CALLER||job.duty()==Post.REARGUARD||job.duty()==Post.MARKSMAN)return new float[]{anchor.x+dx*4-dz*2*job.side(),anchor.z+dz*4+dx*2*job.side()};
        float width=doctrine==Doctrine.RAID?5.5f:4;
        return new float[]{foe.x+dx*2-dz*width*job.side(),foe.z+dz*2+dx*width*job.side()};
    }

    // ------------------------------------------------------------------ indoors
    boolean roofed(Actor a) { return a!=null && roofed(a.x,a.y,a.z); }
    private boolean roofed(float x,float y,float z) {
        int bx=(int)Math.floor(x),by=(int)Math.floor(y+.1f),bz=(int)Math.floor(z);
        for(int k=2;k<8;k++)if(g.vox.solid(bx,by+k,bz))return true;
        return false;
    }
    /** He's holding a house, and that spot isn't in it. */
    boolean leaves(Npc n,float x,float z) { Crew c=of(n);return c!=null && c.play==Play.HOLDOUT && roofed(n) && !roofed(x,n.y,z); }
    private boolean open(float x,float z) {
        int bx=(int)Math.floor(x),bz=(int)Math.floor(z),y=rpg.world.Ground.cell(x,z);
        return g.vox.solid(bx,y-1,bz) && !g.vox.solid(bx,y,bz) && !g.vox.solid(bx,y+1,bz);
    }
    private static float[] middle(rpg.objects.Door d) { float x=0,z=0;for(int[] c:d.cells){x+=c[0]+.5f;z+=c[1]+.5f;}return new float[]{x/d.cells.length,z/d.cells.length,d.floor}; }
    /** The way in they're likeliest to use, or the one everybody's forgotten about. */
    private float[] opening(Npc n,Actor foe,boolean other) {
        float[] best=null;double top=1e9;
        for(var d:g.objects.doors()) {
            if(d.removed || d.cells.length==0 || Math.abs(d.floor-n.y)>1.5)continue;
            float[] m=middle(d);double off=Math.hypot(m[0]-n.x,m[1]-n.z);
            if(off>16)continue;
            // a way in from the street, not the door to the bog
            boolean street=false;for(int[] q:new int[][]{{2,0},{-2,0},{0,2},{0,-2}})street|=!roofed(m[0]+q[0],d.floor,m[1]+q[1]);
            if(!street)continue;
            double score=Math.hypot(m[0]-foe.x,m[1]-foe.z)*(other?-1:1);
            if(score<top){top=score;best=m;}
        }
        return best;
    }
    /** Somewhere in the room that can see the door without standing right in it. */
    private float[] inside(Npc n,float[] door,Actor foe,float want) {
        float[] best=null;double top=1e9;
        for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++) {
            float px=(float)Math.floor(door[0])+x+.5f,pz=(float)Math.floor(door[1])+z+.5f;double off=Math.hypot(px-door[0],pz-door[1]);
            if(off<2.6 || off>9 || !roofed(px,n.y,pz) || !g.vox.navigation.validPoint(px,n.y,pz,d->true))continue;
            // the leaf itself is in the way, so look at it from a step this side
            float ix=door[0]+(px-door[0])/(float)off*.9f,iz=door[1]+(pz-door[1])/(float)off*.9f;
            if(!g.vox.sight(px,n.y+1.4f,pz,ix,n.y+1.3f,iz))continue;
            double dead=Math.min(Math.abs(px-door[0]),Math.abs(pz-door[1]));   // straight in front is where the first burst goes
            boolean taken=false;for(Crew c:crews)for(var e:c.orders.entrySet())if(e.getKey()!=n.id && Math.hypot(e.getValue().x-px,e.getValue().z-pz)<1.5)taken=true;
            double score=Math.abs(off-want)+(dead<1.2?2.5:0)+Math.hypot(px-n.x,pz-n.z)*.35+(taken?6:0)
                    +(foe!=null && !roofed(foe) && g.vox.sight(foe.x,foe.eyeY(),foe.z,px,n.y+1.3f,pz)?5:0);   // if the street can see him, so can a bullet
            if(score<top){top=score;best=new float[]{px,pz};}
        }
        return best;
    }
    /** Indoors with a crew that's already holding the place, and hasn't seen a soul: he takes a window. He does not go out for a look. */
    Order join(Npc n,Actor foe) {
        if(!family(n) || !gunner(n) || !roofed(n))return null;
        for(Crew c:crews) {
            if(c.play!=Play.HOLDOUT || g.time-c.until>3 && g.time>c.keep || c.orders.containsKey(n.id))continue;
            boolean mate=false;for(long id:c.orders.keySet())mate|=g.actor(id) instanceof Npc m && m.alive && allied(n,m) && n.distTo(m)<14 && roofed(m);
            if(!mate)continue;
            boolean back=c.jobs.values().stream().noneMatch(j->j.duty()==Post.REARGUARD);
            Job job=new Job(back?Post.REARGUARD:Post.SUPPRESSOR,1);
            float[] door=opening(n,foe,back),at=door==null?null:inside(n,door,foe,5);
            Order o=new Order(job.duty(),1,at==null?n.x:at[0],at==null?n.z:at[1],c);
            c.jobs.put(n.id,job);c.orders.put(n.id,o);
            return o;
        }
        return null;
    }
    /** Which way somebody holding a building should be looking. */
    float[] watching(Npc n,Order o,Actor foe) { return foe==null?null:opening(n,foe,o.post==Post.REARGUARD); }

    // ------------------------------------------------------------------ hunting
    static final float LANE=4.5f, LEG=6; static final int STRETCH=5;
    /** Three or more after the same person, who's gone: they spread out and walk it in a line. Null: not enough of them. */
    Order sweep(Npc n,Hunt h) {
        if(h.target==0 || doctrine(n)==null)return null;
        Crew c=null;for(Crew k:crews)if(k.play==Play.MANHUNT && k.foe==h.target && k.orders.containsKey(n.id) && g.time-k.until<6)c=k;
        if(c==null || g.time>c.until || h.clueAt>c.since+.5) {
            List<Npc> line=new ArrayList<>();
            for(Npc o:g.npcs)if(o.alive && o.loaded && o.hunt!=null && o.hunt.target==h.target && o.hunt.reachedLkp && (o.duty==null) && (o==n || allied(n,o) && n.distTo(o)<30 && inTouch(g,n,o)))line.add(o);
            if(line.size()<3)return null;
            line.sort(Comparator.comparingLong(o->o.id));
            boolean fresh=c==null || h.clueAt>c.since+.5;
            if(fresh) {
                if(c!=null)crews.remove(c);
                c=new Crew();c.play=Play.MANHUNT;c.foe=h.target;c.since=c.legAt=g.time;crews.add(c);
                float cx=0,cz=0;for(Npc o:line){cx+=o.x/line.size();cz+=o.z/line.size();}
                float sp=(float)Math.hypot(h.vx,h.vz),dx=sp>.3f?h.vx/sp:h.x-cx,dz=sp>.3f?h.vz/sp:h.z-cz,l=(float)Math.hypot(dx,dz);
                if(l<.6f){dx=-(float)Math.sin(n.yaw);dz=-(float)Math.cos(n.yaw);l=1;}
                c.ox=h.x;c.oz=h.z;c.dx=dx/l;c.dz=dz/l;
            }
            List<SquadPlan.Member> sheet=new ArrayList<>();Actor at=g.actor(h.target);
            for(Npc o:line)sheet.add(member(o,at==null?o:at,null));
            c.jobs=SquadPlan.assign(Play.MANHUNT,sheet,c.jobs);
            c.until=g.time+12;lanes(c);
            if(fresh)for(Npc o:line)if(c.jobs.get(o.id).duty()==Post.CALLER){c.leader=o.id;o.sign(Actor.SIGN_GO,g.time);g.ai.say(o,"Spread out! Walk it in a line!");}
        }
        Crew k=c;
        long up=k.orders.keySet().stream().filter(id->g.actor(id) instanceof Npc o && o.alive && o.hunt!=null && o.hunt.target==h.target).count();
        if(up<3)return null;
        if(k.there.size()>=up || g.time-k.legAt>9) {
            k.there.clear();k.legAt=g.time;k.leg++;k.until=g.time+12;
            // thirty metres one way, then the line wheels round
            if(k.leg%STRETCH==0){k.ox+=k.dx*LEG*(STRETCH-1);k.oz+=k.dz*LEG*(STRETCH-1);float t=k.dx;k.dx=-k.dz;k.dz=t;}
            lanes(k);
            if(g.actor(k.leader) instanceof Npc l && l.alive){l.sign(Actor.SIGN_GO,g.time);if(l.speech==null && k.leg%2==0)g.ai.say(l,"Nothing here. Next stretch, go!");}
        }
        return k.orders.get(n.id);
    }
    private void lanes(Crew c) {
        c.orders.clear();int wide=0;float on=(c.leg%STRETCH)*LEG;
        // whoever's already on that side takes that side, so they don't all pile through the middle to swap
        List<Npc> free=new ArrayList<>();for(var e:c.jobs.entrySet())if(e.getValue().duty()==Post.FLANKER && g.actor(e.getKey()) instanceof Npc n)free.add(n);
        Map<Long,Integer> sides=new HashMap<>();
        for(int k=0,all=free.size();k<all;k++) {
            float want=(k/2+1)*LANE*(k%2==0?1:-1);
            Npc near=free.stream().min(Comparator.comparingDouble(n->Math.abs(-(n.x-c.ox)*c.dz+(n.z-c.oz)*c.dx-want))).orElseThrow();
            free.remove(near);sides.put(near.id,k);
        }
        for(var e:new java.util.TreeMap<>(c.jobs).entrySet()) {
            Job j=e.getValue();float along,across;
            switch(j.duty()) {
                case CALLER->{along=0;across=0;}
                case POINT->{along=3;across=1.6f;}
                case CUTOFF->{along=11;across=LANE*j.side();}
                case REARGUARD->{along=-4.5f;across=-1.4f;}
                default->{int k=sides.getOrDefault(e.getKey(),wide);wide++;along=0;across=(k/2+1)*LANE*(k%2==0?1:-1);}
            }
            float[] at=footing(c.ox+c.dx*(on+along)-c.dz*across,c.oz+c.dz*(on+along)+c.dx*across);
            if(at!=null)c.orders.put(e.getKey(),new Order(j.duty(),j.side(),at[0],at[1],c));
            else c.orders.put(e.getKey(),new Order(j.duty(),j.side(),Float.NaN,Float.NaN,c));
        }
    }
    /** The nearest bit of floor to there. */
    float[] footing(float x,float z) {
        for(int r=0;r<=4;r++)for(int i=-r;i<=r;i++)for(int k=-r;k<=r;k++) {
            if(Math.max(Math.abs(i),Math.abs(k))!=r)continue;
            float px=(float)Math.floor(x)+i+.5f,pz=(float)Math.floor(z)+k+.5f;
            if(open(px,pz))return new float[]{px,pz};
        }
        return null;
    }

    /** Fighting this foe, or one of the lot stood with them: five on five is one fight, not five duels. */
    boolean sameFight(Npc other,Actor foe) {
        if(other.fightTarget==foe.id)return true;
        if(other.fightTarget==0 && other.hunt!=null && other.hunt.backup)return other.hunt.target==foe.id || together(g.actor(other.hunt.target),foe);   // on his way
        Actor theirs=g.actor(other.fightTarget);
        return theirs!=null && theirs.alive && (theirs.distTo(foe)<8 || together(theirs,foe));
    }
    /** A firearm in hand: a gun crew splits, every other one keeping heads down while the rest go round. */
    static boolean gunner(Actor a) { return dark.item.CityItems.firearm(a.main()); }
    static boolean ranged(Actor actor) { return actor.main()!=null && (actor.main().family==ItemDef.Family.BOW || actor.main().family==ItemDef.Family.CROSSBOW); }
}
