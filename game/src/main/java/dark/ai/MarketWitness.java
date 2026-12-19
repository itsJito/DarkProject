package dark.ai;

import dark.klasp.Social;
import rpg.Rpg;
import rpg.ai.Memory;
import rpg.ai.Npc;

/** One reaction per personal observation. Rumours never take this path. */
public final class MarketWitness {
    private MarketWitness() {}
    public static boolean trade(String kind) {
        return "POSSESSION".equals(kind) || "DEALING".equals(kind);
    }
    public static String react(Rpg g,Npc witness,Memory account) {
        var city=g.city;
        boolean deal=account.kind.equals("DEALING");
        if(witness.watch()) return deal?"I saw the exchange. Stay there.":"Hands in sight. What have you got there?";
        if(witness.duty!=null || witness.fightTarget!=0 || city.ems.out(witness)) return null;
        var temper=Social.temper(witness);
        boolean familiar=account.subject==city.me && (city.relations.partner(witness.id)
                || city.relations.of(witness.id,city.me)>=.45f);
        boolean discreet=city.market.dealerFor(witness)!=null ||
                city.roles.record(witness.id,dark.role.Roles.Role.MAFIA)!=null;
        if(discreet || familiar && temper!=Social.Temper.OFFICIAL) account.withheld=true;
        witness.lookAt=account.subject;
        witness.lookUntil=g.time+(temper==Social.Temper.TIMID?.65:2);
        city.life.scenarios.interrupt(witness);
        if(discreet) return deal?"Keep me out of your business.":"Put that away. People are watching.";
        if(familiar && account.withheld) return deal?"You could have told me what was going on.":"Hey. Are you doing okay?";
        return switch(temper) {
            case WARM -> deal?"Was that cash for a packet?":"Hey, you all right over there?";
            case HOTHEADED -> deal?"Take your business somewhere else.":"Get that stuff away from me.";
            case OFFICIAL -> deal?"I saw money change hands. I'm reporting it.":"Put it down. I'm calling this in.";
            case TIMID -> deal?"I really don't want to get involved.":"Please give me some space.";
            case CALM -> deal?"I saw what you handed over.":"Easy there. Do you need help?";
            default -> deal?"What just changed hands?":"What have you got there?";
        };
    }

    public static Memory recent(Rpg g,Npc n) {
        for(int i=n.memories.size()-1;i>=0;i--) {
            Memory m=n.memories.get(i);
            if(trade(m.kind) && !m.settled && m.subject==g.player.id && m.confidence>=.25f
                    && g.state.minutes-m.minutes<360) return m;
        }
        return null;
    }
}
