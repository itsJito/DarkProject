package dark.econ;

import rpg.item.ItemDef;
import rpg.item.ItemStack;
import java.util.TreeMap;

/** Stock units are grams or individual pieces. Capacities and valuation use mg or pieces. */
public enum Drug {
    WEED("Cannabis",25,1000,28350,226796,453592,25,150,600,1200),
    PILLS("Controlled prescription medication",50,1,5,20,40,50,300,1200,2400),
    ACID("LSD",100,1,5,20,40,100,600,2400,4800),
    ECSTASY("MDMA",200,1,5,20,40,175,1050,4200,8400),
    COCAINE("Cocaine",400,1000,5000,20000,40000,300,1800,5400,8500),
    HEROIN("Heroin",800,1000,5000,20000,40000,500,3000,6500,9000);

    public final String formal;
    public final int fine;
    private final int[] cap, price;
    Drug(String formal,int fine,int a,int b,int c,int d,int e,int f,int g,int h) {
        this.formal=formal; this.fine=fine;
        cap=new int[]{0,a,b,c,d}; price=new int[]{0,e,f,g,h};
    }
    public static Drug of(ItemDef d) {
        if(d==null || !d.id.startsWith("package_") || d.id.length()!=9) return null;
        int i=d.id.charAt(8)-'a';
        return i>=0 && i<6 ? values()[i] : null;
    }
    public int tier(int units) {
        long q=(long)units*cap[1];
        return q<=0?0:q<=cap[1]?1:q<=cap[2]?2:q<=cap[3]?3:4;
    }
    public int maxUnits() { return cap[4]/cap[1]; }
    public int multiplier(int units) { return units<=0?0:1<<(tier(units)-1); }
    public String measure(int units) { return units+(cap[1]==1?" pcs":" g"); }
    public double value(int units) {
        if(units<=0) return 0;
        long n=(long)units*cap[1], r=n%cap[4];
        int i=1;
        while(r>cap[i]) i++;
        return (double)(n/cap[4])*price[4]+price[i-1]+(r-cap[i-1])*(double)(price[i]-price[i-1])/(cap[i]-cap[i-1]);
    }
    public enum Grade { BASIC, STANDARD, PREMIUM }
    public static Grade grade(ItemStack s) {
        String v=s.mods==null?null:s.mods.get("grade");
        return "PREMIUM".equals(v)?Grade.PREMIUM:"BASIC".equals(v)?Grade.BASIC:Grade.STANDARD;
    }
    public static boolean loose(ItemStack s) { return s.mods!=null && "yes".equals(s.mods.get("loose")); }
    public static void toggle(ItemStack s) {
        if(s.mods==null) s.mods=new TreeMap<>();
        if(loose(s)) s.mods.remove("loose"); else s.mods.put("loose","yes");
        if(s.mods.isEmpty()) s.mods=null;
    }
    public static ItemStack lot(ItemDef def,int amount,String faction) {
        ItemStack s=new ItemStack(def,amount);
        if(!"crew".equals(faction)) {
            s.mods=new TreeMap<>();
            s.mods.put("grade","mafia".equals(faction)?"PREMIUM":"BASIC");
        }
        return s;
    }
    public String describe(ItemStack s) {
        return measure(s.amount)+" / "+grade(s)+" / "+(loose(s)?s.amount==1?"single":"loose":"sealed")+" / Tier "+tier(s.amount);
    }
}
