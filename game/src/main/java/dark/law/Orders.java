package dark.law;

import rpg.ai.Npc;

/** One cooldown across all phrasings of the same instruction. */
enum Orders {
    MOVE("Moving!", "Bounding!", "Moving up!", "Cover me!", "On the move!"),
    COVER("Covering!", "Set!", "I've got you covered!", "In position!", "You're clear to move!"),
    CONTACT("Contact!", "Eyes on the suspect!", "Visual contact!", "I've got eyes on!", "Suspect in sight!"),
    HALT("Halt!", "Hands! Show me your hands!", "Get on the ground!", "Halt! Identify yourself!",
            "Stay where you are!", "Keep your hands clear!", "Hold there until police arrive!"),
    ESCAPE("Suspect's loose! Get after them!", "They're loose!", "Stop! Police!", "I lost my grip! Get them!"),
    RESIST("Stop resisting!", "Give me your hands!", "Stop pulling away!", "Quit fighting me!",
            "Stop resisting! Hands behind your back!", "Hold still! Let me see your hands!"),
    DISARMED("Weapon's down!", "It's down! Keep your hands clear!", "Weapon's on the ground!",
            "Leave it there! Keep your hands up!"),
    PATROL("Police! Lower your weapon!", "Put it down! Slowly!", "Can you hear me? Lower it!",
            "Point it at the ground!", "Drop the weapon!", "Put the weapon down for me!"),
    SWAT("SWAT! Drop it!", "Weapon down! Now!", "Get that weapon on the ground!",
            "Let go of the weapon!", "Drop it! Empty hands!", "Put it down and step back!"),
    MILITARY("Halt! Lower your weapon!", "Weapon down!", "Drop your weapon! Stand clear!",
            "Disarm now!", "Set it down and back away!", "Lower it! That's an order!");

    private final String[] lines;
    Orders(String... lines) { this.lines=lines; }
    boolean ready(Npc n,double now,double delay) {
        for(String line:lines) if(now-n.lastSaid(line)<=delay) return false;
        return true;
    }
    String pick(Npc n,double now) {
        int start=Math.floorMod(n.id+(long)now,lines.length);
        for(int i=0;i<lines.length;i++) {
            String line=lines[(start+i)%lines.length];
            if(now-n.lastSaid(line)>30) return line;
        }
        return lines[start];
    }
    static String challenge(Command.Force force,long speaker,int sequence) {
        Orders o=force==Command.Force.MILITARY ? MILITARY : force==Command.Force.SWAT ? SWAT : PATROL;
        return o.lines[Math.floorMod(speaker+sequence,o.lines.length)];
    }
}
