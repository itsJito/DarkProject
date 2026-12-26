package dark.ai;

import static org.junit.jupiter.api.Assertions.*;

import dark.role.Roles.Role;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;

class GangTalkTest {
    @Test void knowsAskingFromMoaning() {
        for (String s : List.of("Somebody call the cops! This guy's waving a weapon around!", "Help! Somebody call the police!", "Police!", "I'd better call the police.", "Where's a cop when you need one?",
                "Officer! That one's been following me!", "I need the police - I was just held up!", "I'm not going over there. Police!")) assertTrue(GangTalk.wantsCops(s), s);
        for (String s : List.of("You trying to bring the cops to my door?", "You don't call the police.", "Cops everywhere.", "The police are looking for you.", "You've got cops looking for you. I respect it.",
                "Did you tell the police about me?", "Police! They're at the door!", "Back up off me.")) assertFalse(GangTalk.wantsCops(s), s);
    }
    @Test void nobodysOwnVersionAsksForTheLaw() throws IOException {
        try (var r = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of("src/main/resources/data/gangtalk.txt"), StandardCharsets.UTF_8)) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank() || l.startsWith("#") || l.startsWith("~")) continue;
                String[] c = l.split(" \\| ");
                for (int i = 1; i < 4; i++) for (String s : c[i].split(" / ")) assertFalse(GangTalk.wantsCops(s), s);
            }
        }
    }
}
