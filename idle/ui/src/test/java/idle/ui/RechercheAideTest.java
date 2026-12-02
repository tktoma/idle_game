package idle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.Game;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Version 0.324 : la recherche dans l'aide et le petit glossaire. Sans majuscules ni accents, chaque mot cherché doit
 * être là ; un paragraphe trouvé se réduit à ses phrases qui répondent ; le glossaire ne nomme que ce que la partie a
 * montré. Sans affichage JavaFX.
 */
class RechercheAideTest {
    @Test
    void niMajusculesNiAccents() {
        assertEquals(List.of("matiere", "noire"), HelpSearch.words("  Matière   NOIRE "));
        assertTrue(HelpSearch.words("   ").isEmpty());
        assertTrue(HelpSearch.matches("La Matière noire grossit.", HelpSearch.words("matiere")));
        assertTrue(HelpSearch.matches("La Matière noire grossit.", HelpSearch.words("noire MATIÈRE")), "dans n'importe quel ordre");
        assertFalse(HelpSearch.matches("La Matière noire grossit.", HelpSearch.words("matière blanche")), "chaque mot doit être là");
        assertTrue(HelpSearch.matches("rien", List.of()), "sans recherche, tout répond");
        assertEquals("electron", HelpSearch.plain("Électron"));
    }

    @Test
    void unParagrapheTrouveSeReduitASesPhrases() {
        String text = "Les atomes paient des améliorations. Le tableau s'ouvre à 10.5 atomes. La fusion repart de zéro.";
        assertEquals(text, HelpSearch.excerpt(text, List.of()), "sans recherche, tout le texte");
        assertEquals("Le tableau s'ouvre à 10.5 atomes.", HelpSearch.excerpt(text, HelpSearch.words("tableau")),
                "une décimale ne coupe pas la phrase");
        assertEquals("Les atomes paient des améliorations. … La fusion repart de zéro.",
                HelpSearch.excerpt(text, HelpSearch.words("ameliorations fusion")));
        assertEquals(text, HelpSearch.excerpt(text, HelpSearch.words("zzz")), "aucune phrase : le texte entier, jamais vide");
    }

    @Test
    void leGlossaireAttendCeQuIlNomme() {
        Game game = new Game(1L);
        game.start();
        Set<String> shown = new HashSet<>();
        for (Glossary.Entry entry : Glossary.shown(game)) shown.add(entry.term());
        assertTrue(shown.contains("Particule") && shown.contains("Fusion"));
        for (String hidden : List.of("Matière noire", "Big Bang", "Collisionneur", "Univers", "Vide", "Hadron", "Galaxie", "Atome")) {
            assertFalse(shown.contains(hidden), "pas encore vu : " + hidden);
        }
        game.state().setExplosions(1);
        Set<String> after = new HashSet<>();
        for (Glossary.Entry entry : Glossary.shown(game)) after.add(entry.term());
        assertTrue(after.contains("Matière noire") && after.contains("Défi"), "l'explosion ouvre ses mots");
        assertFalse(after.contains("Big Bang"));
    }

    @Test
    void chaqueMotUneFoisEtUnePhrase() {
        Set<String> terms = new HashSet<>();
        for (Glossary.Entry entry : Glossary.ENTRIES) {
            assertTrue(terms.add(entry.term()), "deux fois : " + entry.term());
            assertTrue(entry.definition().endsWith("."), entry.term());
            assertFalse(entry.definition().contains("  "), entry.term());
        }
    }
}
