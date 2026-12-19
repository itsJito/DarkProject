package dark;

import dark.econ.Drug;
import dark.econ.Market;
import dark.econ.Market.Dealer;
import dark.econ.Market.Quote;
import rpg.Rpg;
import rpg.item.ItemStack;
import rpg.ui.Dialog;
import java.util.LinkedHashSet;

/** The tray is a preview. Only the final button moves anything. */
public final class MarketBoard {
    private final City city;
    private final Rpg g;
    private final Market market;
    private final Dealer dealer;
    private final Services host;
    public record Panel(boolean sale, String heading, String detail, String balance, ItemStack sample,
                        double deadline, String metric) {}
    public MarketBoard(Rpg g,City city,Dealer dealer,Services host) {
        this.g=g; this.city=city; this.dealer=dealer; this.host=host;
        market=city.market;
    }
    private Dialog page(boolean sale,String title,String detail,ItemStack sample,double deadline,String metric) {
        Dialog d=new Dialog(dealer.name,detail);
        d.npc=market.npc(dealer).id;
        d.market=new Panel(sale,title,detail,"$"+city.money.pocketOf(city.me)+"   /   POCKET CASH",sample,deadline,metric);
        return d;
    }
    public void browse(boolean sale) {
        String why=market.unavailable(dealer);
        if(why!=null) { city.notices.critical(why); return; }
        var d=page(sale,sale?"Order book":"Supply list",sale?"Choose a customer order":"Choose a supplier lot",null,0,
                market.freeCells()+"   FREE CELLS");
        for(String id:dealer.catalog) {
            var c=market.commodities.get(id);
            var q=market.quote(dealer,id);
            int n=sale?market.payable(dealer,q):market.stock(dealer,id);
            var drug=Drug.of(c.def());
            String label=c.name()+"    /    "+drug.measure(n)+(sale?" eligible":" in stock")+"    /    $"+(sale?q.sell:q.buy)+" each";
            d.choice(label,()->{
                if(n==0) {
                    city.notices.critical(sale?"No payable stock. Check both cash balances and your inventory.":"Sold out.");
                    browse(sale);
                } else if(sale) {
                    int amount=1+Math.floorMod(q.index+id.hashCode()+dealer.key.hashCode(),Math.min(5,n));
                    tray(q,amount,0,g.time+30);
                } else packages(q,"Select a package");
            });
        }
        d.choice(sale?"Switch to buying":"Switch to selling",()->browse(!sale));
        d.closeChoice("Leave",()->{});
        host.open(d);
    }
    private ItemStack sample(Quote q,int amount,boolean buying) {
        var c=market.commodities.get(q.commodity);
        var lots=market.preview(dealer,c,amount,buying);
        return lots==null || lots.isEmpty()?null:lots.get(0);
    }
    private void packages(Quote q,String hint) {
        var c=market.commodities.get(q.commodity);
        market.bargaining(dealer);
        int stock=market.stock(dealer,c.id());
        if(stock<=0) { browse(false); return; }
        var d=page(false,c.name(),hint,sample(q,1,true),0,dealer.tokens+" / 3   PROPOSALS");
        var options=new LinkedHashSet<Integer>();
        for(int qty:new int[]{1,3,5}) options.add(Math.min(qty,stock));
        for(int n:options) {
            int cut=market.discount(dealer,q,n);
            d.choice(Drug.of(c.def()).measure(n)+"    /    $"+market.total(q,n,true,cut)+(cut>0?"    /    "+cut+"% off":""),
                ()->review(q,n,true));
        }
        d.choice("Back to stock",()->browse(false));
        host.open(d);
    }
    private void tray(Quote q,int n,int filled,double deadline) {
        if(g.time>=deadline) { city.notices.critical("Order expired. No goods moved."); browse(true); return; }
        if(filled==n) { review(q,n,false); return; }
        var c=market.commodities.get(q.commodity);
        Drug drug=Drug.of(c.def());
        Dialog d=page(true,c.name()+"   /   $"+market.total(q,n,false,0),
            "Requested "+drug.measure(n)+"    /    Tray "+drug.measure(filled),filled==0?null:sample(q,filled,false),
            deadline,"ON HAND   "+drug.measure(market.carried(c.id())));
        for(int step:new int[]{1,2,3}) if(filled+step<=market.carried(c.id()))
            d.choice("Add "+drug.measure(step),()->tray(q,n,filled+step,deadline));
        if(filled>0) d.choice("Remove one",()->tray(q,n,filled-1,deadline));
        if(filled>1) d.choice("Empty tray",()->tray(q,n,0,deadline));
        d.choice("Cancel order",()->browse(true));
        host.open(d);
    }
    private void review(Quote q,int n,boolean buying) {
        var c=market.commodities.get(q.commodity);
        int cut=buying?market.discount(dealer,q,n):0;
        long total=market.total(q,n,buying,cut);
        var lots=market.preview(dealer,c,n,buying);
        if(lots==null || lots.stream().mapToInt(s->s.amount).sum()!=n) { browse(!buying); return; }
        String detail=Drug.of(c.def()).measure(n)+"    /    "+(lots.size()>1?"Mixed lots":Drug.grade(lots.get(0)))+"    /    Until midnight";
        Dialog d=page(!buying,c.name()+"   /   $"+total,detail,lots.get(0),0,
                buying?dealer.tokens+" / 3   PROPOSALS":"TRAY COMPLETE");
        long request=g.state.newRequestId();
        d.closeChoice((buying?"Confirm purchase     -$":"Confirm sale     +$")+total,()->{
            var current=market.preview(dealer,c,n,buying);
            boolean same=current!=null && current.size()==lots.size();
            for(int i=0;same && i<lots.size();i++) same=lots.get(i).sameKind(current.get(i)) && lots.get(i).amount==current.get(i).amount;
            if(!same || buying && cut!=market.discount(dealer,q,n)) city.notices.critical("Offer changed. Review the new terms.");
            else {
                var result=buying?market.buy(dealer,q.id,n,request):market.sell(dealer,q.id,n,request);
                if(result.ok()) {
                    if(!buying) market.completedOrder(dealer,q,n);
                    city.say(result.message());
                    return;
                }
                city.notices.critical(result.message());
            }
            browse(!buying);
        });
        if(buying && dealer.tokens>0) for(int percent:new int[]{5,10}) if(percent>cut)
            d.choice("Offer $"+market.total(q,n,true,percent)+"    /    "+percent+"% off    /    1 proposal",()->{
                if(market.propose(dealer,q,n,percent)) review(q,n,true);
                else packages(q,"Refused. Build more trust first.");
            });
        d.choice("Cancel",()->{ if(buying) packages(q,"Select a package"); else browse(true); });
        host.open(d);
    }
}
