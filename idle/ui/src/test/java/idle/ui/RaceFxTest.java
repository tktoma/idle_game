package idle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.Game;
import idle.core.state.GameStats;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Version 0.326 : l'onglet Course à l'écran (JavaFX, sous xvfb en CI). */
class RaceFxTest {
    @BeforeAll
    static void setup() { FxTestSupport.start(); }

    /** Des actions de fenêtre qui ne font que noter. */
    private static final class Window implements RacePage.Actions {
        Race.Plan plan;
        int started;
        Race.Act startedFrom;
        double quitWith = -1;
        java.util.SortedMap<Race.Act, Double> bests = new java.util.TreeMap<>();
        List<Race.Run> runs = List.of();
        java.util.SortedMap<Race.Act, Double> kept = new java.util.TreeMap<>();
        boolean saved;
        Race.Run continued, resumed, deleted;
        Race.Act resumedAt;
        long replaced = -2;

        @Override
        public Race.Plan plan() { return plan; }

        @Override
        public boolean canSave() { return true; }

        @Override
        public void start(Race.Act from, long replaces) {
            started++;
            startedFrom = from;
            replaced = replaces;
        }

        @Override
        public java.util.SortedMap<Race.Act, Double> actBests() { return bests; }

        @Override
        public java.util.SortedMap<Race.Act, Double> runActs(Race.Run run) { return kept; }

        @Override
        public boolean runSaved(Race.Run run) { return saved; }

        @Override
        public void continueRun(Race.Run run) { continued = run; }

        @Override
        public void resume(Race.Run run, Race.Act act, long replaces) {
            replaced = replaces;
            resumed = run;
            resumedAt = act;
        }

        @Override
        public void delete(Race.Run run) { deleted = run; }

        @Override
        public List<Race.Run> history() { return runs; }

        @Override
        public void quit(double absence) { quitWith = absence; }

        @Override
        public boolean offline() { return true; }
    }

    @Test
    void leDepartDemandeDeuxClicsEtLeTableauSuitLaCourse() {
        FxTestSupport.fx(() -> {
            Game game = new Game(1L);
            game.start();
            Window window = new Window();
            RacePage page = new RacePage(game, window);
            page.refresh();
            assertEquals("Course", page.head().titleText());
            page.startButton().fire();
            assertEquals(0, window.started, "le premier clic arme seulement");
            page.startButton().fire();
            assertEquals(1, window.started);
            window.plan = new Race.Plan(Map.of("u1.FIRST_FUSION", 90.0), System.currentTimeMillis() - 3_600_000);
            page.refresh();
            List<String> rows = page.rows();
            assertEquals(GameStats.Step.values().length + 1, rows.size(), "un en-tête et une ligne par étape");
            assertTrue(rows.get(1).startsWith("▸ Première fusion | 1 min 30 s"), rows.get(1));
            assertTrue(rows.get(1).endsWith("−1 min 30 s") || rows.get(1).contains(" | −"), "en avance au départ : " + rows.get(1));
            assertFalse(page.startButton().isVisible());
            page.noneChoice().setSelected(true);
            assertEquals(0, page.chosenAbsence());
            page.backButton().fire();
            assertEquals(0, window.quitWith, 1e-9);
            return null;
        });
    }

    @Test
    void lHistoriqueMontreLesTempsAuClicEtLesActesSeProposent() {
        FxTestSupport.fx(() -> {
            Game game = new Game(1L);
            game.start();
            Window window = new Window();
            window.bests.put(new Race.Act(1, 2), 750.0);
            window.bests.put(new Race.Act(2, 1), 9_000.0);
            Race.Run slow = new Race.Run(1_000, 2_000, 9_000, true, null,
                    List.of(new Race.Split(GameStats.Step.FIRST_FUSION, 90, 80), new Race.Split(GameStats.Step.UNIVERSE, Double.NaN, 9_000)));
            Race.Run quick = new Race.Run(3_000, 4_000, 7_200, true, null, List.of(new Race.Split(GameStats.Step.UNIVERSE, 9_000, 7_200)));
            Race.Run stopped = new Race.Run(5_000, 6_000, 400, false, new Race.Act(1, 2), List.of());
            window.runs = List.of(stopped, quick, slow);
            RacePage page = new RacePage(game, window);
            page.refresh();
            List<String> lines = page.historyLines();
            assertEquals(3, lines.size());
            assertTrue(lines.get(1).startsWith("★ "), "la meilleure partie finie : " + lines);
            assertTrue(lines.get(0).contains("depuis l'acte 2 de l'univers 1") && lines.get(0).contains("arrêtée avant la première fusion"), lines.get(0));
            assertTrue(page.runRows().isEmpty(), "rien d'ouvert");
            page.openRun(2);
            List<String> rows = page.runRows();
            assertEquals("Étape | Record | Course | Écart", rows.get(0));
            assertEquals("Première fusion | 1 min 30 s | 1 min 20 s | −10 s", rows.get(1));
            page.openRun(2);
            assertTrue(page.runRows().isEmpty(), "un second clic referme");
            assertEquals("Commencer de zéro", page.startButton().getText(), "le choix : de zéro, ou depuis un acte");
            // Version 0.336 : un univers à la fois, choisi au menu ; le plus avancé d'abord.
            assertEquals(List.of(1, 2), page.startUniverse().getItems());
            assertEquals(2, page.startUniverse().getValue());
            assertTrue(page.startUniverse().getParent().isVisible(), "deux univers : le menu se montre");
            assertTrue(page.actButton(new Race.Act(2, 1)).getText().contains("acte 1 de l'univers 2 (2 h 30 min)"),
                    page.actButton(new Race.Act(2, 1)).getText());
            assertEquals(null, page.actButton(new Race.Act(1, 2)), "l'univers 1 attend son choix au menu");
            page.actButton(new Race.Act(2, 1)).fire();
            page.startUniverse().setValue(1);
            assertEquals(null, page.actButton(new Race.Act(2, 1)));
            assertTrue(page.actButton(new Race.Act(1, 2)).getText().contains("acte 2 de l'univers 1 (12 min 30 s)"));
            assertEquals(null, page.actButton(new Race.Act(1, 3)), "sans meilleur temps, pas de départ");
            page.actButton(new Race.Act(1, 2)).fire();
            assertEquals(0, window.started, "un autre bouton réarme, sans lancer");
            page.actButton(new Race.Act(1, 2)).fire();
            assertEquals(1, window.started);
            assertEquals(new Race.Act(1, 2), window.startedFrom);
            return null;
        });
    }

    @Test
    void uneCourseOuverteSeContinueSeReprendOuSEfface() {
        FxTestSupport.fx(() -> {
            Game game = new Game(1L);
            game.start();
            Window window = new Window();
            Race.Run run = new Race.Run(1_000, 2_000, 9_000, false, null, List.of(new Race.Split(GameStats.Step.FIRST_FUSION, 90, 80)));
            window.runs = List.of(run);
            window.saved = true;
            window.kept.put(Race.Act.ZERO, 0.0);
            window.kept.put(new Race.Act(1, 2), 600.0);
            window.kept.put(new Race.Act(2, 1), 8_000.0);
            RacePage page = new RacePage(game, window);
            page.refresh();
            page.openRun(0);
            page.refresh();
            List<String> texts = page.runButtons().stream().map(javafx.scene.control.Button::getText).toList();
            assertEquals(List.of("Continuer cette course (2 h 30 min)", "Reprendre à l'acte 1 de l'univers 2 (2 h 13 min)",
                    "Supprimer cette course"), texts, "les reprises de l'univers choisi : le plus avancé d'abord");
            assertTrue(page.runUniverse().getParent().isVisible());
            page.runUniverse().setValue(1);
            texts = page.runButtons().stream().map(javafx.scene.control.Button::getText).toList();
            assertEquals(List.of("Continuer cette course (2 h 30 min)", "Reprendre à l'acte 1 de l'univers 1 (0 s)",
                    "Reprendre à l'acte 2 de l'univers 1 (10 min 00 s)", "Supprimer cette course"), texts);
            assertTrue(page.runButtons().get(3).getParent().isVisible(), "les boutons restent à l'écran");
            page.runUniverse().setValue(2);
            assertTrue(page.runButtons().get(0).isVisible());
            page.runButtons().get(0).fire();
            assertEquals(null, window.continued, "un clic arme");
            assertEquals("Cliquer encore pour continuer", page.runButtons().get(0).getText());
            page.runButtons().get(0).fire();
            assertEquals(run, window.continued);
            page.runButtons().get(1).fire();
            page.runButtons().get(1).fire();
            assertEquals(new Race.Act(2, 1), window.resumedAt);
            window.plan = new Race.Plan(Map.of(), System.currentTimeMillis());
            page.refresh();
            assertFalse(page.runButtons().get(2).getParent().isVisible(), "pendant une course, l'historique se lit seulement");
            assertFalse(page.runUniverse().getParent().isVisible());
            window.plan = null;
            page.refresh();
            page.runButtons().get(2).fire();
            page.runButtons().get(2).fire();
            assertEquals(run, window.deleted);
            return null;
        });
    }

    @Test
    void lesTempsSeVoientParUniversEtLaCourseDitSonUnivers() {
        FxTestSupport.fx(() -> {
            Game game = new Game(1L);
            game.start();
            game.state().setRecord(Game.recordKey(1, GameStats.Step.FIRST_FUSION), 300);
            game.state().setRecord(Game.recordKey(3, GameStats.Step.FIRST_FUSION), 45);
            game.state().setRecord(Game.recordKey(3, GameStats.Step.FIRST_EXPLOSION), 900);
            Window window = new Window();
            RacePage page = new RacePage(game, window);
            page.refresh();
            assertFalse(page.universeLabel().isVisible(), "hors course, pas d'univers sous le chrono");
            assertFalse(page.timesUniverse().getParent().getParent().isVisible(), "les temps attendent le bouton");
            assertEquals("Voir les temps par univers", page.timesButton().getText());
            page.timesButton().fire();
            assertEquals("Cacher les temps par univers", page.timesButton().getText());
            assertEquals(List.of(1, 3), page.timesUniverse().getItems(), "les univers qui ont des records, et celui de la partie");
            assertEquals(1, page.timesUniverse().getValue(), "celui de la partie d'abord");
            assertEquals("Première fusion | 5 min 00 s", page.timesLines().get(0));
            assertEquals("Première explosion | —", page.timesLines().get(1));
            assertEquals(GameStats.Step.values().length, page.timesLines().size());
            page.timesUniverse().setValue(3);
            assertEquals("Première fusion | 45 s", page.timesLines().get(0));
            assertEquals("Première explosion | 15 min 00 s", page.timesLines().get(1));
            window.plan = new Race.Plan(Map.of(), System.currentTimeMillis());
            page.refresh();
            assertTrue(page.universeLabel().isVisible());
            assertEquals(1, page.timesUniverse().getValue(), "la course commence : les temps repartent de son univers");
            assertEquals("Première fusion | 5 min 00 s", page.timesLines().get(0));
            assertEquals("Univers 1", page.universeLabel().getText());
            assertTrue(page.timesButton().isVisible(), "pendant la course aussi");
            page.timesButton().fire();
            assertFalse(page.timesUniverse().getParent().getParent().isVisible());
            return null;
        });
    }

    @Test
    void lHistoriquePleinDemandeQuelleCourseRemplacer() {
        FxTestSupport.fx(() -> {
            Game game = new Game(1L);
            game.start();
            Window window = new Window();
            List<Race.Run> runs = new java.util.ArrayList<>();
            for (int i = 0; i < Race.MAX_RUNS; i++) runs.add(new Race.Run(100 + i, 1_000 + i, 50 + i, false, null, List.of()));
            window.runs = runs;
            window.saved = true;
            window.kept.put(new Race.Act(1, 2), 600.0);
            RacePage page = new RacePage(game, window);
            page.refresh();
            page.startButton().fire();
            page.startButton().fire();
            assertEquals(0, window.started, "l'historique plein : le départ attend le choix");
            assertEquals(Race.MAX_RUNS, page.replaceButtons().size());
            assertTrue(page.replaceButtons().get(0).getParent().getParent().isVisible(), "la page prévient");
            page.cancelReplace().fire();
            assertTrue(page.replaceButtons().isEmpty(), "annulé : rien n'attend");
            assertEquals(0, window.started);
            page.startButton().fire();
            page.startButton().fire();
            page.replaceButtons().get(3).fire();
            assertEquals(0, window.started, "un clic arme");
            assertTrue(page.replaceButtons().get(3).getText().startsWith("Cliquer encore"));
            page.replaceButtons().get(3).fire();
            assertEquals(1, window.started);
            assertEquals(runs.get(3).startedAt(), window.replaced, "la course choisie sera remplacée");
            window.plan = new Race.Plan(Map.of(), System.currentTimeMillis()).replacing(runs.get(3).startedAt());
            page.refresh();
            assertTrue(page.historyLines().get(3).endsWith(" · remplacée quand vous quitterez la course"), page.historyLines().get(3));
            assertFalse(page.historyLines().get(2).contains("remplacée"));
            window.plan = null;
            page.refresh();
            assertFalse(page.historyLines().get(3).contains("remplacée"), "la course quittée : plus rien à dire");
            page.openRun(0);
            page.refresh();
            page.runButtons().get(0).fire();
            page.runButtons().get(0).fire();
            assertEquals(runs.get(0), window.continued, "continuer garde sa place : rien à remplacer");
            page.runButtons().get(1).fire();
            page.runButtons().get(1).fire();
            assertEquals(null, window.resumed, "reprendre fait une course nouvelle : le choix d'abord");
            page.replaceButtons().get(5).fire();
            page.replaceButtons().get(5).fire();
            assertEquals(runs.get(0), window.resumed);
            assertEquals(runs.get(5).startedAt(), window.replaced);
            window.runs = runs.subList(1, runs.size());
            page.startButton().fire();
            page.startButton().fire();
            assertEquals(2, window.started, "de la place : la course part");
            assertEquals(-1, window.replaced);
            return null;
        });
    }

    @Test
    void uneCourseDAvantNeProposeQueDeSEffacer() {
        FxTestSupport.fx(() -> {
            Game game = new Game(1L);
            game.start();
            Window window = new Window();
            window.runs = List.of(new Race.Run(1_000, 2_000, 400, false, null, List.of()));
            RacePage page = new RacePage(game, window);
            page.refresh();
            page.openRun(0);
            page.refresh();
            assertEquals(List.of("Supprimer cette course"), page.runButtons().stream().map(javafx.scene.control.Button::getText).toList());
            assertTrue(page.runNote().isVisible());
            assertTrue(page.runNote().getText().contains("0.333"));
            assertEquals("Commencer une course", page.startButton().getText(), "sans meilleur temps : un seul départ");
            return null;
        });
    }
}
