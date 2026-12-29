package dark.econ;

import astratto.util.Json;
import dark.Data;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * The drugs. Everything about them that's a number or a name is in data/drugs.json; what's here is what they do.
 * Stock units are grams or individual pieces. Capacities and valuation use mg or pieces.
 */
public enum Drug {
    // Chris: meth's last because the letter on the item is the place in this list. How bad it is to be caught with is in the file
    WEED, PILLS, ACID, ECSTASY, COCAINE, HEROIN, METH;

    public final String id, formal, family;
    public final int fine, risk;
    private final int[] cap, price;
    Drug() {
        Map<String,Object> m=Book.row(name());
        id=Data.str(m,"id","?"); formal=Data.str(m,"formal",""); family=Data.str(m,"family","");
        fine=(int)Data.lng(m,"fine",0); risk=(int)Data.lng(m,"risk",1);
        cap=four(m,"capacity"); price=four(m,"value");
        if(!id.equals("package_"+(char)('a'+ordinal()))) throw new IllegalStateException("drugs.json: "+name()+" is saved as "+id);
    }
    private static int[] four(Map<String,Object> m,String key) {
        var l=Data.raw(m,key); int[] a=new int[5];
        for(int i=0;i<4;i++) a[i+1]=((Number)l.get(i)).intValue();
        return a;
    }
    /** The file, read once. */
    private static final class Book {
        static final Map<String,Object> ALL=read();
        private static Map<String,Object> read() {
            try(var in=Drug.class.getResourceAsStream("/data/drugs.json")) {
                return Json.parseObject(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
            } catch(java.io.IOException e) { throw new IllegalStateException("data/drugs.json: "+e.getMessage(),e); }
        }
        static Map<String,Object> row(String kind) {
            for(var c:Data.list(ALL,"commodities")) if(kind.equals(Data.str(c,"kind",""))) return c;
            throw new IllegalStateException("data/drugs.json has no "+kind);
        }
    }
    /** In the order they're listed in the file, least risk first. */
    public static List<Map<String,Object>> listed() { return Data.list(Book.ALL,"commodities"); }

    static Map<String,Object> rules() { return Data.obj(Book.ALL,"haggle"); }
    /** What using it does. Habits does the rest. */
    public static Map<String,Object> use() { return Data.obj(Book.ALL,"use"); }

    public static Drug of(ItemDef d) {
        if(d==null || !d.id.startsWith("package_") || d.id.length()!=9) return null;
        int i=d.id.charAt(8)-'a';
        return i>=0 && i<KINDS.length ? KINDS[i] : null;
    }
    private static final Drug[] KINDS=values();
    public int tier(int units) {
        long q=(long)units*cap[1];
        return q<=0?0:q<=cap[1]?1:q<=cap[2]?2:q<=cap[3]?3:4;
    }
    public int maxUnits() { return cap[4]/cap[1]; }
    public int multiplier(int units) { return units<=0?0:1<<(tier(units)-1); }
    public String measure(int units) { return units+(cap[1]==1?" pcs":" g"); }
    /** Standard stuff, this much of it. */
    public double value(int units) {
        if(units<=0) return 0;
        long n=(long)units*cap[1], r=n%cap[4];
        int i=1;
        while(r>cap[i]) i++;
        return (double)(n/cap[4])*price[4]+price[i-1]+(r-cap[i-1])*(double)(price[i]-price[i-1])/(cap[i]-cap[i-1]);
    }
    /** These actual packages, each at what its grade's worth. The bulk discount runs across the lot, so adding to a deal never makes it worth less. */
    public double value(List<ItemStack> lots) {
        double v=0; int n=0;
        for(var s:lots) { v+=grade(s).value*(value(n+s.amount)-value(n)); n+=s.amount; }
        return v;
    }

    public enum Grade {
        ROUGH, STANDARD, FINE, PRIME;
        public final String title; public final int from, color; public final double value;
        Grade() {
            Map<String,Object> m=null;
            for(var x:Data.list(Book.ALL,"grades")) if(name().equals(Data.str(x,"id",""))) m=x;
            if(m==null) throw new IllegalStateException("data/drugs.json has no grade "+name());
            title=Data.str(m,"name",name()); from=(int)Data.lng(m,"from",0); color=(int)Data.lng(m,"color",0xFFFFFF); value=Data.num(m,"value",1);
        }
        public static Grade at(int score) { Grade g=ROUGH; for(Grade x:values()) if(score>=x.from) g=x; return g; }
        @Override public String toString() { return title; }
    }
    /** Nobody wrote it down: middling. */
    private static final int MIDDLING=50;
    public static int quality(ItemStack s) {
        String v=s.mods==null?null:s.mods.get("q");
        return v==null?MIDDLING:Integer.parseInt(v);
    }
    public static void quality(ItemStack s,int score) {
        if(s.mods==null) s.mods=new TreeMap<>();
        s.mods.put("q",String.valueOf(Math.clamp(score,0,100)));
    }
    public static Grade grade(ItemStack s) { return Grade.at(quality(s)); }
    /** Same grade, same wrapping: that's one package. Fine never goes in with rough. */
    public static boolean same(ItemStack a,ItemStack b) { return grade(a)==grade(b) && loose(a)==loose(b); }
    /** Two of a grade go together at what they average, which is still that grade. */
    public static void blend(ItemStack into,ItemStack from) {
        int a=quality(into), b=quality(from);
        if(a!=b && into.amount+from.amount>0) quality(into,(int)Math.round((a*(double)into.amount+b*(double)from.amount)/(into.amount+from.amount)));
    }
    public static boolean loose(ItemStack s) { return s.mods!=null && "yes".equals(s.mods.get("loose")); }
    public static void toggle(ItemStack s) {
        if(s.mods==null) s.mods=new TreeMap<>();
        if(loose(s)) s.mods.remove("loose"); else s.mods.put("loose","yes");
        if(s.mods.isEmpty()) s.mods=null;
    }
    /** Theirs, as good as theirs usually is. */
    public static ItemStack lot(ItemDef def,int amount,String faction) {
        var by=Data.obj(Book.ALL,"madeBy");
        ItemStack s=new ItemStack(def,amount);
        quality(s,(int)Data.lng(by,faction==null?"other":faction.toLowerCase(Locale.ROOT),Data.lng(by,"other",MIDDLING)));
        return s;
    }
    public String describe(ItemStack s) {
        return measure(s.amount)+" / "+grade(s)+" / "+(loose(s)?s.amount==1?"single":"loose":"sealed")+" / Tier "+tier(s.amount);
    }
}
