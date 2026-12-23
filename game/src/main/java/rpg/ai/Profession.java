package rpg.ai;

import rpg.skill.Skill;

/**
 * Concrete occupations, never a permission to perform every job in a family. Each is worked by {@link Jobs}: a small
 * task network of the calling's steps, retried and rested as the world allows.
 */
public enum Profession {
    RIVER_FISHERMAN("River Fisherman", Npc.Role.FISHERMAN, Skill.FISHING),
    COASTAL_FISHERMAN("Coastal Fisherman", Npc.Role.FISHERMAN, Skill.FISHING),
    DEEP_WATER_FISHERMAN("Deep-Water Fisherman", Npc.Role.FISHERMAN, Skill.FISHING),
    SHELLFISH_GATHERER("Shellfish Gatherer", Npc.Role.FISHERMAN, Skill.FISHING),
    LAKE_NET_FISHERMAN("Lake Net Fisherman", Npc.Role.FISHERMAN, Skill.FISHING),
    CARPENTER("Carpenter", Npc.Role.TRADESPERSON, Skill.CONSTRUCTION),
    CROP_FARMER("Crop Farmer", Npc.Role.FARMER, Skill.HARVESTING),
    ORCHARD_KEEPER("Orchard Keeper", Npc.Role.FARMER, Skill.HARVESTING),
    SHEPHERD("Shepherd", Npc.Role.FARMER, Skill.HUNTING);

    public final String title;
    public final Npc.Role family;
    public final Skill skill;
    Profession(String title, Npc.Role family, Skill skill) { this.title=title; this.family=family; this.skill=skill; }
    public void assign(Npc npc) {
        if(npc.role!=family)throw new IllegalArgumentException(title+" does not belong to "+npc.role);
        if(npc.job!=null)npc.job.cancel(); npc.job=null;
        npc.profession=this; npc.title=title; npc.dutyPhase=0; npc.nextThink=0;
    }
}
