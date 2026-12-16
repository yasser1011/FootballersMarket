package com.yasser.footballersmarket.player;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

// whether two names, typically api-football's and 365scores', are the same club. strict: the names
// must agree word for word once normalised, so a near miss reads as different rather than as a guess
// (the pending player job flags it for a manual look; the details page shows the club as not updated).
// a pair that fails for a real club gets one entry below, pinned by a case in ClubNamesTest
public final class ClubNames {

    // abbreviations, word by word
    private static final Map<String, String> WORD_EXPANSIONS = Map.of(
            "utd", "united",
            "man", "manchester",
            "munchen", "munich",
            "psg", "paris saint germain"
    );

    // filler that one side writes and the other does not: legal-form prefixes (SC Freiburg, VfB
    // Stuttgart, OGC Nice), particles (Olympique de Marseille, Deportivo La Coruna / A Coruña),
    // "united" (Leeds, Newcastle, West Ham United) and youth sides. numbers are dropped too
    // (SV 07 Elversberg, 1899 Hoffenheim, Mainz 05)
    private static final Set<String> IGNORED_WORDS = Set.of(
            "fc", "cf", "club", "afc", "sc", "sv", "vfb", "fsv", "ogc",
            "united", "de", "la", "a",
            "u19", "u18", "u17", "u16"
    );

    // clubs the two services name differently, by their normalised names
    private static final Map<String, String> CLUB_ALIASES = Map.of(
            "athletic bilbao", "athletic",          // api-football: Athletic Club
            "inter milan", "inter",                 // api-football: Inter
            "brestois stade", "brest",              // api-football: Stade Brestois 29
            "marseille olympique", "marseille"      // 365: Olympique de Marseille
    );

    private ClubNames() {}

    public static boolean sameClub(String first, String second) {
        if (first == null || second == null) return false;
        return normalize(first).equals(normalize(second));
    }

    static String normalize(String name) {
        // remove accents (München -> Munchen)
        String plain = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");

        List<String> words = new ArrayList<>();
        for (String word : plain.toLowerCase().trim().split("[\\s-]+")) {
            word = word.replaceAll("\\.+$", "");                 // "1." in 1. FC Köln
            if (word.isEmpty() || IGNORED_WORDS.contains(word) || word.chars().allMatch(Character::isDigit)) continue;
            String expanded = WORD_EXPANSIONS.getOrDefault(word, word);
            for (String part : expanded.split(" ")) {
                if (!IGNORED_WORDS.contains(part)) words.add(part);   // man utd -> manchester (united dropped)
            }
        }
        Collections.sort(words);
        String key = String.join(" ", words);
        return CLUB_ALIASES.getOrDefault(key, key);
    }
}
