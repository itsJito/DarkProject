package dark.ai;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.objects.Furniture;
import rpg.interact.Result;

/** Low-priority uses. Existing shops, locks and other services keep first choice. */
public enum FixtureActivity {
    REST("Rest","resting",Npc.Leisure.NONE),
    READ("Read","reading",Npc.Leisure.READ),
    MAP("Map","checking directions",Npc.Leisure.MAP),
    TIME("Time","checking the time",Npc.Leisure.NONE),
    LOOK("Look","looking around",Npc.Leisure.NONE),
    // the player's got proper buttons for these, so only the town does them this way
    SNACK("Buy","buying a snack",Npc.Leisure.NONE),
    MUSIC("Play","picking a song",Npc.Leisure.NONE),
    LIFT("Lift","lifting weights",Npc.Leisure.NONE),
    CASH("Withdraw","getting cash out",Npc.Leisure.NONE),
    WATCH("Watch","putting the television on",Npc.Leisure.NONE),
    WASH("Wash","doing the washing",Npc.Leisure.NONE),
    ORDER("Order","waiting to be served",Npc.Leisure.NONE),
    DANCE("Dance","dancing",Npc.Leisure.NONE);

    public final String label;
    final String doing;
    final Npc.Leisure pose;
    FixtureActivity(String label,String doing,Npc.Leisure pose) {
        this.label=label; this.doing=doing; this.pose=pose;
    }

    public static FixtureActivity activity(Furniture.Kind kind) {
        return switch(kind) {
            case BENCH, CHAIR, STOOL, SOFA, ARMCHAIR, TABLE, DINING_TABLE, SIDEBOARD, COUNTER -> REST;
            case BOOKCASE, LECTERN, SHELVES, DESK, NEWS_BOX, NOTICE_BOARD -> READ;
            case STREET_SIGN, MAP_TABLE, GLOBE, BUS_STOP -> MAP;
            case CLOCK -> TIME;
            case BUST, PAINTING, PLANTER, TROPHY_HEAD, MIRROR, JEWELLERY_STAND -> LOOK;
            default -> null;
        };
    }
    public static FixtureActivity of(Furniture f) {
        return f.exists() && f.service==null && f.owner==0 ? activity(f.kind) : null;
    }

    /** What this one would do with it, wants and wallet included. Null: walks on by. */
    public static FixtureActivity of(Rpg g,Npc n,Furniture f) {
        FixtureActivity plain=of(f);
        if(plain!=null || !f.exists() || f.service==null) return plain;
        return switch(f.kind) {
            case VENDING -> n.hunger>.2f && snack(g,n,f)!=null ? SNACK : null;
            // not everybody. The quiet ones and the knackered ones sit it out
            case JUKEBOX -> f.state==0 ? g.city.money.pocketOf(n.id)>1 ? MUSIC : null
                    : n.fatigue<.6f && n.routine!=null && !"quiet".equals(n.routine.trait) && !"stern".equals(n.routine.trait) && g.city.smart.dancing.room(f,n) ? DANCE : null;
            case DUMBBELLS -> {
                var unit=g.city.leases.units.get(place(f));
                yield (unit==null || unit.access(n.id)) && n.fatigue<.6f && n.stamina>n.maxStamina()*.6f ? LIFT : null;
            }
            case COUNTER -> g.city.smart.counters.counter(f) && !g.city.smart.counters.shut(f) && g.city.smart.counters.room(f,n) && n.routine!=null
                    && g.state.minutes-n.routine.lastDrink>240 && g.city.smart.counters.drink(n,place(f))!=null ? ORDER : null;
            case DRESSER -> {
                var unit=g.city.leases.units.get(place(f));
                if(unit!=null && !unit.access(n.id) || f.interior==null) yield null;
                if(dark.world.Homes.ours(f.id) && !dark.world.Homes.lives(place(f),n.id)) yield null;
                yield switch(f.interior) {
                    case TV -> f.state==0 && g.city.smart.seatFor(n,f)!=null ? WATCH : null;
                    // one load a day does anybody
                    case WASHER -> f.state==2 ? g.city.smart.theirs(f,n) ? WASH : null
                            : f.state==0 && n.routine!=null && n.routine.washedOn!=(int)(g.state.minutes/1440) ? WASH : null;
                    default -> null;
                };
            }
            default -> "ATM".equals(f.name) && g.city.money.pocketOf(n.id)<40 && g.city.money.checkingOpen(n.id) && g.city.money.checkingOf(n.id)>=60 ? CASH : null;
        };
    }
    /** Mid-use the reason for it goes away (the song's on, the pocket's full). Don't drop it halfway because of that. */
    boolean still(Furniture f) { return f.exists() && (ordinal()>=SNACK.ordinal() ? f.service!=null : of(f)==this); }
    float seconds() { return switch(this) { case SNACK,MUSIC -> 4; case LIFT -> 14.5f; case CASH -> 7; case WATCH -> 2.2f; case WASH -> 3.4f; default -> 9; }; }
    private static String place(Furniture f) {
        for(var e:dark.world.CityFixtures.FURNITURE.entrySet()) if(e.getValue()==f) return e.getKey().substring(0,e.getKey().indexOf('/'));
        return "";
    }
    private static String snack(Rpg g,Npc n,Furniture f) {
        var shop=g.city.stores.get("vend_"+place(f));
        if(shop==null) return null;
        long cash=g.city.money.pocketOf(n.id);
        return shop.lines.values().stream().filter(l->l.qty>0 && l.price+2<=cash)
                .max(java.util.Comparator.comparingDouble(l->g.roll(n.id+l.sku.hashCode(),n.routine==null?0:n.routine.beats))).map(l->l.sku).orElse(null);
    }
    /** Same money, same stock, same machine as anybody else. */
    private Result working(Rpg g,Npc n,Furniture f) {
        switch(this) {
            case SNACK -> {
                String sku=snack(g,n,f);
                Runnable swear=()->g.ai.say(n,g.ai.fresh(n,"Sold out. Of course.","It's never got the one I want."));
                if(sku==null) { swear.run(); return Result.no("nothing left"); }
                g.city.smart.vend(n,f,()->{ boolean paid=g.city.trade.sell(n,"vend_"+place(f),sku,1)==null; if(!paid) swear.run(); return paid; },()->{
                n.hunger=Math.max(0,n.hunger-dark.item.CityItems.NUTRITION.getOrDefault(sku,.1f));
                if(n.routine!=null) { n.routine.beatSeat=0; n.routine.beatX=Float.NaN; n.routine.eatingUntil=g.time+13; }
                g.state.commit("NpcSnack",n.id,f.id,f.jurisdiction(),0,n.name+" bought "+sku+" from the machine");
                });
            }
            case MUSIC -> g.city.smart.press(n,f,()->{
                f.show(1);
                if(n.speech==null) g.ai.say(n,g.ai.fresh(n,"This one's good.","About time somebody put something on.","Better than nothing."));
                // somebody'll have an opinion
                for(Npc o:g.npcs) if(o!=n && o.alive && o.loaded && o.speech==null && o.fightTarget==0 && o.distTo(n)<7 && g.ai.canSee(o,n)) {
                    o.wantYaw=(float)Math.atan2(o.x-n.x,o.z-n.z);
                    g.ai.say(o,g.ai.fresh(o,"Good pick.","Oh, I know this one.","Not this again.","Turn it up!"));
                    break;
                }
            });
            case LIFT -> { n.wantYaw=n.yaw; g.city.smart.pump(n,f); g.city.life.drives.enjoyed(n); }
            case CASH -> {
                long want=Math.min(100,g.city.money.checkingOf(n.id)/20*20);
                if(want<20) { g.ai.say(n,"Declined? Come on."); return Result.no("declined"); }
                g.city.smart.press(n,f,()->{ if(!g.city.money.withdraw(n.id,want).ok()) g.ai.say(n,"Declined? Come on."); });
            }
            case WATCH -> g.city.smart.press(n,f,()->g.city.smart.telly(f,true));
            case WASH -> {
                boolean out=f.state==2;
                g.city.smart.press(n,f,()->{
                    g.city.smart.wash(n,f);
                    if(!out && n.routine!=null) n.routine.washedOn=(int)(g.state.minutes/1440);
                });
            }
            default -> { }
        }
        g.state.commit(g.state.newRequestId(),"FixtureUsed",n.id,f.id,f.jurisdiction(),0,doing);
        return Result.ok();
    }

    public Result use(Rpg g,Actor a,Furniture f,long request) {
        if(ordinal()>=SNACK.ordinal()) return a instanceof Npc n && !n.cs.busy() && n.restraint==0 && n.ragdoll==0 && g.city.life.scenarios.available(f,n) ? working(g,n,f) : Result.no("Unavailable");
        if(of(f)!=this || !g.city.life.scenarios.available(f,a)) return Result.no("In use");
        if(a.cs.busy() || a.restraint!=0 || a.ragdoll!=0) return Result.no("Busy");
        var scenarios=g.city.life.scenarios;
        if(a==g.player) scenarios.beginBreak(f);
        else if(a instanceof Npc n) {
            if(this==REST) n.fatigue=Math.max(0,n.fatigue-.04f);
        }
        else return Result.no("Unavailable");
        String note=switch(this) {
            case TIME -> g.state.clockText();
            case MAP -> {
                var place=dark.world.DevCity.PLACES.stream()
                        .filter(p->!p.inside(f.x,f.z) && p.has("gather"))
                        .min(java.util.Comparator.comparingDouble(p->Math.hypot(p.cx()-f.x,p.cz()-f.z))).orElse(null);
                if(place==null) yield f.label();
                double x=place.cx()-f.x,z=place.cz()-f.z;
                String direction=Math.abs(x)>Math.abs(z) ? x>0?"east":"west" : z>0?"south":"north";
                yield place.name+" is "+Math.round(Math.hypot(x,z))+" m "+direction+".";
            }
            case REST -> "Taking a breather. Move to finish.";
            case READ -> {
                var news=g.city.enforcement.notices;
                if(f.kind==Furniture.Kind.NEWS_BOX || f.kind==Furniture.Kind.NOTICE_BOARD)
                    yield news.isEmpty() ? "No new local alerts." : news.getLast();
                yield "Reading at the "+f.label()+".";
            }
            case LOOK -> {
                if(f.kind==Furniture.Kind.MIRROR && a==g.player) {
                    var clothes=g.city.wardrobe.garments.stream().filter(item->item.worn).map(item->item.name).toList();
                    if(!clothes.isEmpty()) yield String.join(", ",clothes);
                }
                int district=dark.law.Enforcement.district(f.x,f.z);
                yield f.label()+", "+dark.law.Enforcement.districtName(district);
            }
            default -> "";
        };
        if(a==g.player) g.city.say(note);
        else if ((this==MAP || this==TIME) && a instanceof Npc n && n.speech==null) g.ai.say(n,note);
        g.state.commit(request,"FixtureUsed",a.id,f.id,f.jurisdiction(),0,doing);
        return Result.ok();
    }
}
