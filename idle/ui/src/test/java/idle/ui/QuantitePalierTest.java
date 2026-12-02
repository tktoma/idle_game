package idle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.Game;
import idle.core.math.BigNum;
import org.junit.jupiter.api.Test;

/**
 * Version 0.323 : la quantité « palier » de la rangée Quantité. La carte montre tout le chemin jusqu'au palier et
 * ne s'éclaire qu'une fois tout payable ; ×1, ×10 et max gardent leur façon de faire. Sans affichage JavaFX.
 */
class QuantitePalierTest {
    @Test
    void quatreQuantitesDansLOrdre() {
        assertEquals(4, Settings.BuyAmount.values().length);
        assertEquals("palier", Settings.BuyAmount.NEXT.label());
        assertTrue(Settings.BuyAmount.NEXT.tip().contains("25 niveaux"));
        for (Settings.BuyAmount amount : Settings.BuyAmount.values()) assertFalse(amount.tip().isBlank(), amount.name());
    }

    @Test
    void laCarteMontreToutLeCheminEtAttendDePouvoirLePayer() {
        Game game = new Game(1L);
        game.start();
        int steps = game.levelsToNextStep("speed");
        assertEquals(steps, Settings.BuyAmount.NEXT.levels(game, "speed"), "le prix de tout le chemin, même pas encore payable");
        assertEquals(1, Settings.BuyAmount.TEN.levels(game, "speed"), "×10 sans particules : un niveau montré");
        game.state().setParticles(game.costOf("speed", steps - 1));
        assertTrue(Settings.BuyAmount.ONE.affordable(game, "speed"));
        assertFalse(Settings.BuyAmount.NEXT.affordable(game, "speed"), "il manque un niveau");
        assertEquals(0, Settings.BuyAmount.NEXT.buy(game, "speed"));
        game.state().setParticles(BigNum.of(1, 60));
        assertTrue(Settings.BuyAmount.NEXT.affordable(game, "speed"));
        assertEquals(steps, Settings.BuyAmount.NEXT.buy(game, "speed"));
        assertEquals(1, Settings.BuyAmount.ONE.buy(game, "speed"), "×1 achète toujours un niveau");
    }
}
