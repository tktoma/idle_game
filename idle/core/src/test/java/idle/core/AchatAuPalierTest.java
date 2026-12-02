package idle.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.math.BigNum;
import org.junit.jupiter.api.Test;

/**
 * Version 0.323 : l'achat jusqu'au prochain palier. La vitesse va à son palier (tous les 25 niveaux, offerts compris),
 * les générateurs au groupe complet suivant, les autres améliorations à la dizaine ; tout d'un coup, ou rien.
 */
class AchatAuPalierTest {
    private static Game started() {
        Game game = new Game(1L);
        game.start();
        return game;
    }

    @Test
    void laVitesseVaJusquASonPalier() {
        Game game = started();
        int toMilestone = game.nextSpeedMilestone("speed") - game.speedLevels("speed");
        assertEquals(toMilestone, game.levelsToNextStep("speed"));
        game.state().setParticles(BigNum.of(1, 60));
        assertEquals(toMilestone, game.buyToNextStep("speed"));
        assertEquals(0, game.speedLevels("speed") % 25, "pile sur un palier : " + game.speedLevels("speed"));
        assertEquals(25, game.levelsToNextStep("speed"), "le suivant, 25 niveaux plus loin");
    }

    @Test
    void rienTantQueToutNEstPasPayable() {
        Game game = started();
        int steps = game.levelsToNextStep("speed");
        assertTrue(steps > 1, "il faut plusieurs niveaux pour l'essai : " + steps);
        BigNum oneShort = game.costOf("speed", steps - 1);
        game.state().setParticles(oneShort);
        int before = game.levelOf("speed");
        assertEquals(0, game.buyToNextStep("speed"), "un palier à moitié atteint ne rapporte rien de plus");
        assertEquals(before, game.levelOf("speed"));
        assertEquals(oneShort, game.state().particles(), "rien n'est dépensé");
    }

    @Test
    void lesGenerateursVontAuGroupeSuivant() {
        Game game = started();
        int group = game.generatorsPerAtom();
        int expected = group - Math.floorMod(game.generatorCount(), group);
        int left = game.maxGeneratorCount() - game.generatorCount();
        assertEquals(Math.max(1, Math.min(expected, left)), game.levelsToNextStep("generator"));
        game.state().setParticles(BigNum.of(1, 300));
        game.buyToNextStep("generator");
        assertTrue(game.generatorCount() % group == 0 || game.generatorCount() == game.maxGeneratorCount(),
                "un groupe complet : " + game.generatorCount());
    }

    @Test
    void lesAutresVontALaDizaine() {
        Game game = started();
        assertEquals(Math.min(10, game.upgrade("coupling").maxLevel()), game.levelsToNextStep("coupling"));
        game.state().setParticles(BigNum.of(1, 300));
        game.buy("coupling", 3);
        assertEquals(Math.min(7, game.upgrade("coupling").maxLevel() - 3), game.levelsToNextStep("coupling"));
    }

    @Test
    void auMaximumIlNeResteRien() {
        Game game = started();
        game.state().setParticles(BigNum.of(1, 3000));
        game.buy("coupling", Integer.MAX_VALUE);
        assertTrue(game.isMaxed("coupling"));
        assertEquals(0, game.levelsToNextStep("coupling"));
        assertEquals(0, game.buyToNextStep("coupling"));
    }
}
