package idle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Version 0.337 : le jeu final ignore les arguments des outils de test. Sans affichage JavaFX. */
class JeuFinalTest {
    @Test
    void leJeuFinalIgnoreLesProfilsDeTest() {
        List<String> asked = List.of("--test", "--dossier=/tmp/x", "--test-ui", "--sans-sauvegarde");
        assertEquals(List.of("--dossier=/tmp/x", "--sans-sauvegarde"), UiLauncher.playerArguments(asked, true));
        assertEquals(asked, UiLauncher.playerArguments(asked, false), "hors du jeu final, tout compte");
    }

    @Test
    void sansLaProprieteCeNEstPasLeJeuFinal() {
        assertFalse(UiLauncher.release(), "les essais ne lancent pas le jeu final");
    }
}
