package idle.ui;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Version 0.324 : la recherche dans l'aide. Elle ne tient compte ni des majuscules ni des accents (« matiere »
 * trouve « Matière ») ; chaque mot cherché doit être là, dans n'importe quel ordre. Un paragraphe trouvé ne
 * montre que ses phrases qui répondent. Sans JavaFX.
 */
final class HelpSearch {
    private HelpSearch() {}

    /** Le texte sans majuscules ni accents, de la même longueur que l'original (une lettre accentuée reste une lettre). */
    static String plain(String text) {
        StringBuilder plain = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            String letter = Normalizer.normalize(String.valueOf(text.charAt(i)), Normalizer.Form.NFD);
            char base = letter.isEmpty() ? text.charAt(i) : letter.charAt(0);
            // « œ » et « æ » restent une lettre : la longueur ne change pas, et « oe » ne les trouve pas (c'est rare).
            plain.append(Character.toLowerCase(base));
        }
        return plain.toString();
    }

    /** Les mots de la recherche, sans majuscules ni accents ; aucun pour une recherche vide. */
    static List<String> words(String query) {
        List<String> words = new ArrayList<>();
        if (query == null) return words;
        for (String word : plain(query.strip()).split("\\s+")) if (!word.isEmpty()) words.add(word);
        return words;
    }

    /** Si ce texte contient chacun des mots cherchés ; vrai pour une recherche vide. */
    static boolean matches(String text, List<String> words) {
        String plain = plain(text);
        for (String word : words) if (!plain.contains(word)) return false;
        return true;
    }

    /**
     * Les phrases de ce texte qui contiennent au moins un des mots cherchés, dans l'ordre, reliées par « … » ; le
     * texte entier sans recherche. Un long paragraphe se réduit à ce qui répond.
     */
    static String excerpt(String text, List<String> words) {
        if (words.isEmpty()) return text;
        List<String> kept = new ArrayList<>();
        for (String sentence : text.split("(?<=[.!?])\\s+")) {
            String plain = plain(sentence);
            for (String word : words) {
                if (plain.contains(word)) {
                    kept.add(sentence);
                    break;
                }
            }
        }
        return kept.isEmpty() ? text : String.join(" … ", kept);
    }
}
