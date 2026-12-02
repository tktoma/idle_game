package idle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.Game;
import idle.core.state.GameStats;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Version 0.326 : le mode course, sans affichage. Les temps à battre figés au départ, les écarts (négatifs en avance,
 * positifs en retard, en direct pour la prochaine étape), le fichier de la course, les records battus qui reviennent
 * dans la partie principale, et la sauvegarde de la course à côté de celle de la partie.
 */
class CourseTest {
    @Test
    void lesTempsABattreSontLesRecordsDuDepart() {
        Game game = new Game(1L);
        game.start();
        game.state().setRecord(Game.recordKey(1, GameStats.Step.FIRST_FUSION), 90);
        game.state().setRecord(Game.recordKey(1, GameStats.Step.FIRST_BIG_BANG), 4 * 3600);
        game.state().setRecord(Game.recordKey(2, GameStats.Step.FIRST_FUSION), 30);
        game.state().setRecord("bizarre", 5);
        Race.Plan plan = Race.start(game, 1_000);
        assertEquals(90, plan.target(1, GameStats.Step.FIRST_FUSION));
        assertEquals(30, plan.target(2, GameStats.Step.FIRST_FUSION), "chaque univers a ses records");
        assertTrue(Double.isNaN(plan.target(1, GameStats.Step.GALAXY)), "sans record, rien à battre");
        assertTrue(Double.isNaN(plan.target(3, GameStats.Step.FIRST_FUSION)));
        assertEquals(3, plan.targets().size(), "un nom qui n'est pas un record est écarté");
        assertEquals(1_000, plan.startedAt());
        game.state().setRecord(Game.recordKey(1, GameStats.Step.FIRST_FUSION), 60);
        assertEquals(90, plan.target(1, GameStats.Step.FIRST_FUSION), "figés au départ");
    }

    @Test
    void lEcartDitLAvanceOuLeRetard() {
        Race.Split done = new Race.Split(GameStats.Step.FIRST_FUSION, 90, 75);
        assertEquals(-15, Race.gap(done, 500, false), "atteinte 15 s plus tôt");
        Race.Split next = new Race.Split(GameStats.Step.FIRST_EXPLOSION, 600, Double.NaN);
        assertEquals(-200, Race.gap(next, 400, true), "la prochaine bouge avec le chrono");
        assertEquals(30, Race.gap(next, 630, true), "et passe en retard");
        assertTrue(Double.isNaN(Race.gap(next, 400, false)), "une étape lointaine n'a pas d'écart");
        assertTrue(Double.isNaN(Race.gap(new Race.Split(GameStats.Step.GALAXY, Double.NaN, 10), 20, false)));
        assertEquals("−15 s", Race.signed(-15));
        assertEquals("+30 s", Race.signed(30));
        assertEquals("=", Race.signed(0.2));
        assertEquals("", Race.signed(Double.NaN));
    }

    @Test
    void lesEtapesDeLaCourseSeDatentDepuisSonDebut() {
        Game game = new Game(1L);
        game.start();
        Race.Plan plan = Race.start(game, 0);
        List<Race.Split> splits = Race.splits(game, plan);
        assertEquals(GameStats.Step.values().length, splits.size());
        for (Race.Split split : splits) assertFalse(split.done(), split.step().name());
        assertFalse(Race.finished(game));
        assertTrue(Race.time(game) >= 0);
    }

    @Test
    void leFichierDeLaCourseSeRelit() throws Exception {
        Race.Plan plan = new Race.Plan(Map.of("u1.FIRST_FUSION", 90.5, "u2.UNIVERSE", 72_000.0), 123_456);
        Race.Plan read = Race.read(Race.write(plan));
        assertEquals(plan, read);
        assertNull(Race.read("FIRST_FUSION=3\n"), "sans départ, pas de course");
        assertEquals(Map.of("u1.FIRST_FUSION", 3.0), Race.read("depart=5\nFIRST_FUSION=3\nINCONNU=4\nGALAXY=abc\nCLUSTER=-1\nu0.GALAXY=4\n").targets(),
                "les lignes inconnues ou abîmées sont écartées ; une course d'avant la 0.335 compte pour le premier univers");
        assertEquals(Map.of("u2.FIRST_FUSION", 3.0, "u3.GALAXY", 9.0),
                Race.read("depart=5\nacte=u2-a1\nFIRST_FUSION=3\nu3.GALAXY=9\n").targets(), "ou pour l'univers d'où elle part");
        Path folder = Files.createTempDirectory("course");
        Path file = folder.resolve("course-partie.txt");
        assertNull(Race.load(file));
        assertTrue(Race.save(file, plan));
        assertEquals(plan, Race.load(file));
        Race.forget(file);
        assertNull(Race.load(file));
    }

    @Test
    void lesEtapesDeLaCourseSeComparentAuxRecordsDeLeurUnivers() {
        Game game = new Game(1L);
        game.start();
        Race.Plan plan = new Race.Plan(Map.of("u1.FIRST_FUSION", 90.0, "u2.FIRST_FUSION", 30.0), 0);
        assertEquals(90, Race.splits(game, plan).get(0).target(), "univers 1");
        game.testFormUniverse();
        assertEquals(2, game.universeNumber());
        assertEquals(30, Race.splits(game, plan).get(0).target(), "univers 2 : ses records à lui");
    }

    @Test
    void lesRecordsBattusReviennentDansLaPartie() {
        Map<String, Double> race = Map.of("FIRST_FUSION", 60.0, "FIRST_EXPLOSION", 900.0, "GALAXY", 100.0);
        Map<String, Double> main = Map.of("FIRST_FUSION", 90.0, "FIRST_EXPLOSION", 600.0);
        assertEquals(Map.of("FIRST_FUSION", 60.0, "GALAXY", 100.0), Race.beaten(race, main));
    }

    @Test
    void leTempsHorsDeLaPartieEtLaSauvegardeDeLaCourse() throws Exception {
        assertEquals(3600, Race.outside(1_000, 3_601_000), 1e-9);
        assertEquals(0, Race.outside(0, 5_000), "sans départ connu, rien");
        Path folder = Files.createTempDirectory("course");
        SaveStore main = SaveStore.of(List.of("--dossier=" + folder));
        SaveStore race = main.race();
        assertTrue(race.isRace() && !main.isRace());
        assertSame(race, race.race(), "une course d'une course reste la même");
        assertEquals(main.racePlanFile(), race.racePlanFile(), "un seul fichier de course par partie");
        Game game = new Game(2L);
        game.start();
        assertTrue(main.save(game));
        assertTrue(race.save(new Game(3L)));
        assertTrue(Files.isRegularFile(folder.resolve("partie.sav")));
        assertTrue(Files.isRegularFile(folder.resolve("course-partie.sav")), "la course a son fichier, à côté");
        assertTrue(race.erase());
        assertFalse(Files.exists(folder.resolve("course-partie.sav")));
        assertTrue(Files.isRegularFile(folder.resolve("partie.sav")), "la partie principale reste");
    }

    @Test
    void lHistoriqueGardeSesCoursesEtSaMeilleure() throws Exception {
        Path file = Files.createTempDirectory("course").resolve("courses-partie.txt");
        assertTrue(Race.history(file).isEmpty());
        Race.Run best = new Race.Run(0, 1_000, 3_600, true, null, List.of(new Race.Split(GameStats.Step.UNIVERSE, Double.NaN, 3_600)));
        assertEquals(best, Race.parseRun(Race.line(best)), "une ligne se relit");
        assertNull(Race.parseRun("n'importe quoi"));
        assertTrue(Race.remember(file, null, best));
        for (int i = 1; i <= Race.MAX_RUNS + 5; i++) {
            assertTrue(Race.remember(file, null, new Race.Run(i, 1_000 + i, 9_000 + i, i % 2 == 0, i % 3 == 0 ? new Race.Act(1, 3) : null, List.of())));
        }
        List<Race.Run> runs = Race.history(file);
        assertEquals(Race.MAX_RUNS, runs.size(), "les plus anciennes partent");
        assertEquals(1_000 + Race.MAX_RUNS + 5, runs.get(0).endedAt(), "la plus récente en tête");
        assertTrue(runs.contains(best), "la meilleure partie reste");
        assertEquals(best, Race.best(runs));
        assertNull(Race.best(List.of(new Race.Run(0, 1, 10, true, new Race.Act(1, 2), List.of()))),
                "une course partie d'un acte n'est pas une partie entière");
    }

    @Test
    void chaqueActeGardeSaMeilleureArriveeEtSaPartie() throws Exception {
        Path folder = Files.createTempDirectory("course");
        Path bests = folder.resolve("courses-partie-actes.txt"), save = folder.resolve("acte2.sav");
        Race.Act two = new Race.Act(1, 2);
        assertTrue(Race.keepAct(bests, save, two, 900, "partie A"));
        assertFalse(Race.keepAct(bests, save, two, 950, "partie B"), "plus lent : rien");
        assertEquals("partie A", Files.readString(save));
        assertTrue(Race.keepAct(bests, save, two, 800, "partie C"));
        assertEquals("partie C", Files.readString(save));
        assertEquals(Map.of(two, 800.0), Race.actBests(bests));
        assertEquals(2, Race.actNumber(GameStats.Step.FIRST_EXPLOSION));
        assertEquals(3, Race.actNumber(GameStats.Step.FIRST_BIG_BANG));
        Race.Plan fromAct = new Race.Plan(Map.of(), 7, new Race.Act(2, 3));
        assertEquals(fromAct, Race.read(Race.write(fromAct)), "l'acte de départ se relit");
        SaveStore main = SaveStore.of(List.of("--dossier=" + folder));
        assertEquals(main.raceActsFile(), main.race().raceActsFile(), "la course et la partie partagent leurs meilleurs actes");
        assertEquals(main.raceLogFile(), main.race().raceLogFile());
        assertTrue(main.raceActFile(two).getFileName().toString().endsWith("partie-u1-a2.sav"));
    }

    @Test
    void unActeSeNommeParUniversEtLesNomsDAvantSeRelisent() {
        assertEquals(new Race.Act(1, 2), Race.Act.parse("FIRST_EXPLOSION"), "les fichiers de la 0.329");
        assertEquals(new Race.Act(1, 3), Race.Act.parse("FIRST_BIG_BANG"));
        assertEquals(new Race.Act(12, 1), Race.Act.parse(" u12-a1 "));
        assertEquals("u12-a1", new Race.Act(12, 1).key());
        for (String bad : List.of("u0-a1", "u1-a4", "u1-a0", "UNIVERSE", "u-a2", "")) assertNull(Race.Act.parse(bad), bad);
        assertEquals(new Race.Act(2, 3), Race.Act.of(2, GameStats.Step.FIRST_BIG_BANG));
        assertEquals("l'acte 3 de l'univers 2", new Race.Act(2, 3).label());
        List<Race.Act> acts = new java.util.ArrayList<>(List.of(new Race.Act(2, 1), new Race.Act(1, 3), new Race.Act(1, 2)));
        java.util.Collections.sort(acts);
        assertEquals(List.of(new Race.Act(1, 2), new Race.Act(1, 3), new Race.Act(2, 1)), acts, "par univers, puis par acte");
    }

    @Test
    void lesFichiersDAvantLaVersion333SeRelisent() throws Exception {
        Race.Run old = Race.parseRun("course;5;9;600.0;false;FIRST_EXPLOSION;FIRST_FUSION=90.0/80.0");
        assertEquals(new Race.Act(1, 2), old.from());
        assertEquals(5, old.startedAt());
        Race.Plan plan = Race.read("depart=5\nacte=FIRST_BIG_BANG\nFIRST_FUSION=90.0\n");
        assertEquals(new Race.Act(1, 3), plan.from());
        assertEquals(5, plan.id(), "une course d'avant : son départ est son nom");
        Path folder = Files.createTempDirectory("course");
        Files.writeString(folder.resolve("courses-partie-actes.txt"), "FIRST_EXPLOSION=812.5\nFIRST_BIG_BANG=2000\nabîmé\n");
        assertEquals(Map.of(new Race.Act(1, 2), 812.5, new Race.Act(1, 3), 2000.0), Race.actBests(folder.resolve("courses-partie-actes.txt")));
        SaveStore main = SaveStore.of(List.of("--dossier=" + folder));
        Files.writeString(folder.resolve("partie.sav"), "");
        Files.writeString(folder.resolve("courses-partie-first_explosion.sav"), "ancienne");
        assertTrue(main.raceActFile(new Race.Act(1, 2)).getFileName().toString().endsWith("first_explosion.sav"), "l'ancienne relue");
        assertTrue(main.raceActFile(new Race.Act(1, 3)).getFileName().toString().endsWith("u1-a3.sav"), "rien d'ancien : la nouvelle");
        assertTrue(main.raceActFile(new Race.Act(2, 2)).getFileName().toString().endsWith("u2-a2.sav"));
        Files.writeString(main.raceActSave(new Race.Act(1, 2)), "nouvelle");
        assertTrue(main.raceActFile(new Race.Act(1, 2)).getFileName().toString().endsWith("u1-a2.sav"), "la nouvelle l'emporte");
    }

    @Test
    void uneCourseContinueeGardeSonNomEtSesTemps() {
        Race.Plan plan = new Race.Plan(Map.of("u2.FIRST_FUSION", 90.0), 2_000, new Race.Act(2, 1), 1_000);
        Race.Plan read = Race.read(Race.write(plan));
        assertEquals(plan, read);
        assertEquals(1_000, read.id());
        Race.Plan fresh = new Race.Plan(Map.of(), 3_000);
        assertEquals(3_000, Race.read(Race.write(fresh)).id());
        assertEquals(-1, fresh.replaces());
        Race.Plan replacing = fresh.replacing(42);
        assertEquals(replacing, Race.read(Race.write(replacing)), "la course à remplacer se relit");
        assertEquals(42, Race.read(Race.write(replacing)).replaces());
        assertFalse(Race.write(fresh).contains("course="), "une course nouvelle n'écrit pas son nom en double");
        Race.Run run = new Race.Run(1_000, 5_000, 300, false, null,
                List.of(new Race.Split(GameStats.Step.FIRST_FUSION, 90, 80), new Race.Split(GameStats.Step.UNIVERSE, Double.NaN, Double.NaN)));
        assertEquals(Map.of("u3.FIRST_FUSION", 90.0), Race.targets(run, 3), "les étapes sans record n'en ont pas");
    }

    @Test
    void chaqueCourseGardeSesActesSaFinEtSEfface() throws Exception {
        Path folder = Files.createTempDirectory("course");
        SaveStore main = SaveStore.of(List.of("--dossier=" + folder));
        Path log = main.raceLogFile(), runs = main.raceRunsFolder();
        assertEquals(runs, main.race().raceRunsFolder(), "la course et la partie partagent les dossiers");
        Path one = main.raceRunFolder(1_000);
        assertTrue(Race.runActs(one).isEmpty(), "rien de gardé");
        assertTrue(Race.keepRunAct(one, Race.Act.ZERO, 0, "départ"));
        assertTrue(Race.keepRunAct(one, new Race.Act(2, 1), 7_200, "univers 2"));
        assertTrue(Race.keepRunAct(one, new Race.Act(1, 2), 600, "explosion"));
        assertTrue(Race.keepEnd(one, "fin"));
        assertEquals(List.of(Race.Act.ZERO, new Race.Act(1, 2), new Race.Act(2, 1)), List.copyOf(Race.runActs(one).keySet()));
        assertEquals("univers 2", Files.readString(Race.actSave(one, new Race.Act(2, 1))));
        assertEquals("fin", Files.readString(one.resolve(Race.END_SAVE)));
        Files.delete(Race.actSave(one, new Race.Act(1, 2)));
        assertFalse(Race.runActs(one).containsKey(new Race.Act(1, 2)), "sans sa partie, l'acte ne se propose plus");
        Race.Run first = new Race.Run(1_000, 2_000, 300, false, null, List.of());
        assertTrue(Race.remember(log, runs, first));
        Race.Run continued = new Race.Run(1_000, 3_000, 500, false, null, List.of());
        assertTrue(Race.remember(log, runs, continued));
        assertEquals(List.of(continued), Race.history(log), "une course continuée remplace sa ligne");
        assertTrue(Files.isDirectory(one), "et garde son dossier");
        assertTrue(Race.keepEnd(main.raceRunFolder(9), "vieille"));
        assertTrue(Race.remember(log, runs, new Race.Run(9, 10, 50, false, null, List.of())));
        for (int i = 0; i < Race.MAX_RUNS; i++) assertTrue(Race.remember(log, runs, new Race.Run(10_000 + i, 20_000 + i, 50, false, null, List.of())));
        assertFalse(Files.exists(main.raceRunFolder(9)), "une course sortie de l'historique perd son dossier");
        assertTrue(Race.forgetRun(log, runs, 10_000 + Race.MAX_RUNS - 1));
        assertEquals(Race.MAX_RUNS - 1, Race.history(log).size());
        Race.keepEnd(main.raceRunFolder(10_000), "x");
        assertTrue(Race.forgetRun(log, runs, 10_000));
        assertFalse(Files.exists(main.raceRunFolder(10_000)), "effacée avec ses parties");
        assertTrue(Race.history(log).stream().noneMatch(run -> run.startedAt() == 10_000));
    }

    @Test
    void lHistoriquePleinRemplaceLaCourseChoisie() throws Exception {
        Path folder = Files.createTempDirectory("course");
        SaveStore main = SaveStore.of(List.of("--dossier=" + folder));
        Path log = main.raceLogFile(), runs = main.raceRunsFolder();
        for (int i = 0; i < Race.MAX_RUNS; i++) {
            assertTrue(Race.keepEnd(main.raceRunFolder(100 + i), "partie " + i));
            assertTrue(Race.remember(log, runs, new Race.Run(100 + i, 1_000 + i, 50, false, null, List.of())));
        }
        assertTrue(Race.full(Race.history(log)));
        assertTrue(Race.remember(log, runs, new Race.Run(500, 5_000, 50, false, null, List.of()), 110));
        List<Race.Run> after = Race.history(log);
        assertEquals(Race.MAX_RUNS, after.size());
        assertTrue(after.stream().noneMatch(run -> run.startedAt() == 110), "la course choisie part");
        assertFalse(Files.exists(main.raceRunFolder(110)), "avec ses parties");
        assertTrue(after.stream().anyMatch(run -> run.startedAt() == 100), "la plus ancienne reste");
        assertTrue(Files.exists(main.raceRunFolder(100)));
        assertTrue(Race.remember(log, runs, new Race.Run(500, 6_000, 60, false, null, List.of()), 500),
                "une course ne se remplace pas elle-même");
        assertEquals(Race.MAX_RUNS, Race.history(log).size());
        assertFalse(Race.full(List.of()));
    }
}
