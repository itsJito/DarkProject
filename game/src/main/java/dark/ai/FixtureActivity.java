package dark.ai;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.objects.Furniture;
import rpg.interact.Result;

/** Low-priority uses. Existing shops, locks and other services keep first choice. */
public enum FixtureActivity {
    REST("Take a breather","resting",Npc.Leisure.NONE),
    READ("Take a reading break","reading",Npc.Leisure.READ),
    MAP("Check directions","checking directions",Npc.Leisure.MAP),
    TIME("Check the time","checking the time",Npc.Leisure.NONE),
    LOOK("Take a closer look","looking around",Npc.Leisure.NONE);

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

    public Result use(Rpg g,Actor a,Furniture f,long request) {
        if(of(f)!=this || !g.city.life.scenarios.available(f,a)) return Result.no("It's in use.");
        if(a.cs.busy() || a.restraint!=0 || a.ragdoll!=0) return Result.no("You're busy.");
        var scenarios=g.city.life.scenarios;
        if(a==g.player) scenarios.beginBreak(f);
        else if(a instanceof Npc n) {
            if(this==REST) n.fatigue=Math.max(0,n.fatigue-.04f);
        }
        else return Result.no("Unavailable.");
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
        };
        if(a==g.player) g.city.say(note);
        else if ((this==MAP || this==TIME) && a instanceof Npc n && n.speech==null) g.ai.say(n,note);
        g.state.commit(request,"FixtureUsed",a.id,f.id,f.jurisdiction(),0,doing);
        return Result.ok();
    }
}
