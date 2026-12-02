package idle.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.Game;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Version 0.324 : la recherche de l'aide à l'écran, et son glossaire (JavaFX, sous xvfb en CI). */
class AideRechercheFxTest {
    @BeforeAll
    static void setup() { FxTestSupport.start(); }

    @Test
    void laRechercheNeGardeQueCeQuiRepond() {
        FxTestSupport.fx(() -> {
            Game game = new Game(1L);
            game.start();
            HelpPane help = new HelpPane(game, Settings.load(new NotificationsEtSignesTest.MemoryPreferences()));
            help.open();
            String all = help.shownText();
            assertTrue(all.contains("Glossaire") && all.contains("Particule : "), "le glossaire suit l'aide");
            assertTrue(all.contains("Raccourcis clavier"));
            help.search().setText("FUSIONNENT");
            String found = help.shownText();
            assertTrue(found.contains("Particules"), found);
            assertFalse(found.contains("Raccourcis clavier"), "un paragraphe sans le mot disparaît");
            help.search().setText("motquinexistepas");
            assertTrue(help.shownText().isEmpty());
            help.close();
            help.open();
            assertTrue(help.search().getText().isEmpty(), "la recherche repart vide");
            return null;
        });
    }
}
