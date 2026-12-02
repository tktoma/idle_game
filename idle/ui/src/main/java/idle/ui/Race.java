package idle.ui;

import idle.core.Game;
import idle.core.state.GameStats;
import idle.ui.common.Format;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Version 0.326 : le mode course. Une fois le jeu fini, une partie neuve se court à côté de la partie principale, chrono
 * en main : chaque étape datée ({@link GameStats.Step}) est comparée en direct aux records d'avant la course. La partie
 * principale reste dans son fichier ; la course a le sien ({@link SaveStore#race()}), et un petit fichier
 * ({@link SaveStore#racePlanFile()}) dit qu'elle est en cours et contre quels temps. Sans JavaFX.
 */
final class Race {
    private Race() {}

    /**
     * Une course : les temps à battre, figés à son départ, et l'instant du départ.
     *
     * @param targets   le record de chaque étape au départ de la course, en secondes de partie (les étapes sans record n'y
     *                  sont pas) ; depuis la version 0.335, de chaque univers, sous le nom du record (« u2.FIRST_FUSION »,
     *                  {@link Game#recordKey})
     * @param startedAt l'instant du départ, en millisecondes depuis 1970
     * @param from      l'acte d'où elle part (version 0.329 ; son univers depuis la 0.333), ou {@code null} pour une partie neuve
     * @param id        la course de l'historique qu'elle court (version 0.333) : son premier départ ; une course
     *                  continuée garde celui de sa première fois, une autre a le sien ({@code startedAt})
     * @param replaces  la course de l'historique qu'elle remplacera en le quittant, l'historique étant plein (version
     *                  0.334, choisie au départ) ; {@code -1} : aucune
     */
    record Plan(Map<String, Double> targets, long startedAt, Act from, long id, long replaces) {
        Plan {
            targets = Collections.unmodifiableMap(new java.util.TreeMap<>(targets));
        }

        /** Une course depuis une partie neuve. */
        Plan(Map<String, Double> targets, long startedAt) { this(targets, startedAt, null, startedAt); }

        /** Une course nouvelle, depuis cet acte ({@code null} : de zéro). */
        Plan(Map<String, Double> targets, long startedAt, Act from) { this(targets, startedAt, from, startedAt); }

        /** Une course qui ne remplace rien. */
        Plan(Map<String, Double> targets, long startedAt, Act from, long id) { this(targets, startedAt, from, id, -1); }

        /** La même course, qui remplacera celle-ci de l'historique ({@code -1} : aucune). */
        Plan replacing(long run) { return new Plan(targets, startedAt, from, id, run); }

        /** Le temps à battre de cette étape dans cet univers (version 0.335), {@code NaN} si elle n'en avait pas. */
        double target(int universe, GameStats.Step step) { return targets.getOrDefault(Game.recordKey(universe, step), Double.NaN); }
    }

    /**
     * Une étape de la course.
     *
     * @param step    l'étape
     * @param target  son temps à battre, {@code NaN} sans record
     * @param reached son temps dans la course, {@code NaN} tant qu'elle n'est pas atteinte
     */
    record Split(GameStats.Step step, double target, double reached) {
        boolean done() { return !Double.isNaN(reached); }
    }

    /** Le départ d'une course : les records de la partie, maintenant. */
    static Plan start(Game game, long now) { return start(game, now, null); }

    /** Le départ d'une course depuis cet acte ({@code null} : une partie neuve), contre les records de la partie. */
    static Plan start(Game game, long now, Act from) {
        Map<String, Double> targets = new java.util.TreeMap<>();
        // Version 0.335 : les records de chaque univers, pour que chaque univers de la course ait les siens.
        game.state().records().forEach((key, seconds) -> { if (recordStep(key) != null) targets.put(key, seconds); });
        return new Plan(targets, now, from);
    }

    /**
     * Version 0.329 : les actes d'où une course peut partir, par l'étape qui les ouvre : l'acte 2 à la première
     * explosion, l'acte 3 au premier Big Bang.
     */
    static final List<GameStats.Step> ACTS = List.of(GameStats.Step.FIRST_EXPLOSION, GameStats.Step.FIRST_BIG_BANG);

    /** Le numéro de l'acte qu'ouvre cette étape : 2 ou 3. */
    static int actNumber(GameStats.Step step) { return ACTS.indexOf(step) + 2; }

    /**
     * Version 0.333 : un acte d'un univers, d'où une course peut repartir. L'acte 1 s'ouvre au début de l'univers,
     * l'acte 2 à sa première explosion, l'acte 3 à son premier Big Bang. Écrit « u2-a3 » dans les fichiers ; les
     * fichiers d'avant (« FIRST_EXPLOSION », « FIRST_BIG_BANG ») se relisent comme les actes 2 et 3 du premier univers.
     *
     * @param universe le numéro de l'univers, à partir de 1 (celui qu'on construit avant la première formation)
     * @param number   le numéro de l'acte : 1, 2 ou 3
     */
    record Act(int universe, int number) implements Comparable<Act> {
        /** L'acte 1 du premier univers : une partie neuve. */
        static final Act ZERO = new Act(1, 1);

        /** L'acte qu'ouvre cette étape ({@link #ACTS}) dans cet univers. */
        static Act of(int universe, GameStats.Step step) { return new Act(universe, actNumber(step)); }

        /** Son nom dans les fichiers : « u2-a3 ». */
        String key() { return "u" + universe + "-a" + number; }

        /** Relit un nom de fichier, d'aujourd'hui ou d'avant la 0.333 ; {@code null} s'il ne se lit pas. */
        static Act parse(String text) {
            String key = text.strip();
            if (key.equals(GameStats.Step.FIRST_EXPLOSION.name())) return new Act(1, 2);
            if (key.equals(GameStats.Step.FIRST_BIG_BANG.name())) return new Act(1, 3);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("u(\\d{1,4})-a([123])").matcher(key);
            if (!m.matches()) return null;
            int universe = Integer.parseInt(m.group(1));
            return universe < 1 ? null : new Act(universe, Integer.parseInt(m.group(2)));
        }

        /** En toutes lettres : « l'acte 2 de l'univers 1 ». */
        String label() { return "l'acte " + number + " de l'univers " + universe; }

        @Override
        public int compareTo(Act other) {
            return universe != other.universe ? Integer.compare(universe, other.universe) : Integer.compare(number, other.number);
        }
    }

    /**
     * Une course quittée, gardée dans l'historique (version 0.329).
     *
     * @param startedAt son départ, en millisecondes depuis 1970
     * @param endedAt   l'instant où elle a été quittée
     * @param time      son chrono à la fin, en secondes de partie
     * @param finished  vrai si l'univers a été formé
     * @param from      l'acte d'où elle est partie, {@code null} pour une partie neuve
     * @param splits    ses étapes, avec leur temps à battre et leur temps atteint
     */
    record Run(long startedAt, long endedAt, double time, boolean finished, Act from, List<Split> splits) {
        Run {
            splits = List.copyOf(splits);
        }

        /** La dernière étape atteinte, ou {@code null}. */
        GameStats.Step reached() {
            GameStats.Step last = null;
            for (Split split : splits) if (split.done()) last = split.step();
            return last;
        }
    }

    /** La course qui se termine maintenant, pour l'historique. */
    static Run run(Game game, Plan plan, long now) {
        return new Run(plan.id(), now, time(game), finished(game), plan.from(), splits(game, plan));
    }

    /** Une course de l'historique sur une ligne : ses nombres, puis une étape par champ. */
    static String line(Run run) {
        StringBuilder text = new StringBuilder("course;").append(run.startedAt()).append(';').append(run.endedAt()).append(';')
                .append(run.time()).append(';').append(run.finished()).append(';').append(run.from() == null ? "-" : run.from().key());
        for (Split split : run.splits()) {
            text.append(';').append(split.step().name()).append('=').append(split.target()).append('/').append(split.reached());
        }
        return text.toString();
    }

    /** Relit une ligne de l'historique ; {@code null} si elle ne se lit pas. Une étape inconnue est écartée. */
    static Run parseRun(String line) {
        String[] fields = line.strip().split(";");
        if (fields.length < 6 || !fields[0].equals("course")) return null;
        try {
            Act from = fields[5].equals("-") ? null : Act.parse(fields[5]);
            if (from == null && !fields[5].equals("-")) return null;
            List<Split> splits = new ArrayList<>();
            for (int i = 6; i < fields.length; i++) {
                int equal = fields[i].indexOf('='), slash = fields[i].indexOf('/');
                if (equal <= 0 || slash < equal) continue;
                try {
                    splits.add(new Split(GameStats.Step.valueOf(fields[i].substring(0, equal)),
                            Double.parseDouble(fields[i].substring(equal + 1, slash)), Double.parseDouble(fields[i].substring(slash + 1))));
                } catch (IllegalArgumentException unknown) {
                    // une étape d'une autre version : écartée
                }
            }
            return new Run(Long.parseLong(fields[1]), Long.parseLong(fields[2]), Double.parseDouble(fields[3]),
                    Boolean.parseBoolean(fields[4]), from, splits);
        } catch (IllegalArgumentException unreadable) {
            return null;
        }
    }

    /**
     * Le plus grand nombre de courses gardées. Depuis la 0.334, une course nouvelle quand l'historique est plein demande
     * laquelle elle remplacera ; sans choix (une course d'avant), les plus anciennes partent, sauf la meilleure partie finie.
     */
    static final int MAX_RUNS = 30;

    /** Version 0.334 : vrai si une course nouvelle devra en remplacer une de cet historique. */
    static boolean full(List<Run> runs) { return runs.size() >= MAX_RUNS; }

    /** L'historique de ce fichier, de la plus récente à la plus ancienne ; vide s'il n'existe pas. */
    static List<Run> history(Path file) {
        List<Run> runs = new ArrayList<>();
        try {
            if (!Files.isRegularFile(file)) return runs;
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                Run run = parseRun(line);
                if (run != null) runs.add(run);
            }
        } catch (IOException | RuntimeException unreadable) {
            return runs;
        }
        runs.sort((a, b) -> Long.compare(b.endedAt(), a.endedAt()));
        return runs;
    }

    /**
     * Ajoute cette course en tête de l'historique, qui garde ses {@link #MAX_RUNS} plus récentes et sa meilleure ; une
     * course continuée (version 0.333) remplace sa ligne d'avant. Les dossiers des courses qui sortent de l'historique
     * sont effacés de {@code folders} ({@code null} : aucun). Vrai si c'est écrit.
     */
    static boolean remember(Path file, Path folders, Run run) { return remember(file, folders, run, -1); }

    /**
     * Version 0.334 : de même, la course {@code replaces} (choisie au départ, l'historique étant plein) cédant sa place
     * avec son dossier ; {@code -1} : la plus ancienne part, comme avant.
     */
    static boolean remember(Path file, Path folders, Run run, long replaces) {
        List<Run> runs = history(file);
        runs.removeIf(each -> each.startedAt() == run.startedAt());
        if (replaces >= 0 && replaces != run.startedAt() && runs.removeIf(each -> each.startedAt() == replaces) && folders != null) {
            deleteFolder(folders.resolve(String.valueOf(replaces)));
        }
        runs.add(0, run);
        Run best = best(runs);
        List<Run> kept = new ArrayList<>(runs.subList(0, Math.min(MAX_RUNS, runs.size())));
        if (best != null && !kept.contains(best)) kept.set(kept.size() - 1, best);
        if (!writeHistory(file, kept)) return false;
        for (Run each : runs) if (!kept.contains(each) && folders != null) deleteFolder(folders.resolve(String.valueOf(each.startedAt())));
        return true;
    }

    /** Version 0.333 : efface cette course de l'historique, et son dossier de {@code folders}. Vrai si c'est écrit. */
    static boolean forgetRun(Path file, Path folders, long id) {
        List<Run> runs = history(file);
        runs.removeIf(each -> each.startedAt() == id);
        if (!writeHistory(file, runs)) return false;
        deleteFolder(folders.resolve(String.valueOf(id)));
        return true;
    }

    private static boolean writeHistory(Path file, List<Run> runs) {
        StringBuilder text = new StringBuilder();
        for (Run each : runs) text.append(line(each)).append('\n');
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text.toString(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException unwritable) {
            return false;
        }
    }

    /** Efface un dossier de course et ce qu'il contient (des fichiers, sans sous-dossier) ; rien s'il n'existe pas. */
    static void deleteFolder(Path folder) {
        try {
            if (!Files.isDirectory(folder)) return;
            try (java.util.stream.Stream<Path> files = Files.list(folder)) {
                for (Path each : files.toList()) Files.deleteIfExists(each);
            }
            Files.deleteIfExists(folder);
        } catch (IOException | RuntimeException ignored) {
            // un fichier reste : il ne gêne rien, l'historique ne le montre plus
        }
    }

    /**
     * Version 0.333 : les temps à battre d'une course de l'historique, pour la continuer contre les mêmes ; depuis la
     * 0.335, comptés pour cet univers. Pour une course de la 0.333, dont le dossier n'a pas gardé son fichier.
     */
    static Map<String, Double> targets(Run run, int universe) {
        Map<String, Double> targets = new java.util.TreeMap<>();
        for (Split split : run.splits()) {
            if (!Double.isNaN(split.target())) targets.put(Game.recordKey(universe, split.step()), split.target());
        }
        return targets;
    }

    /** Version 0.335 : le fichier d'une course dans son dossier, d'où elle peut continuer contre ses temps à battre d'alors. */
    static final String RUN_PLAN = "course.txt";

    /** L'étape d'un nom de record (« u2.FIRST_FUSION »), ou {@code null} s'il ne se lit pas. */
    static GameStats.Step recordStep(String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("u[1-9]\\d{0,3}\\.([A-Z_]+)").matcher(key);
        if (!m.matches()) return null;
        try {
            return GameStats.Step.valueOf(m.group(1));
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /** La meilleure partie : la course finie la plus rapide, partie de zéro ; {@code null} s'il n'y en a pas. */
    static Run best(List<Run> runs) {
        Run best = null;
        for (Run run : runs) {
            if (!run.finished() || run.from() != null) continue;
            if (best == null || run.time() < best.time()) best = run;
        }
        return best;
    }

    /**
     * Les temps d'arrivée aux actes, relus de ce fichier (« u1-a2=812.5 », ou « FIRST_EXPLOSION=812.5 » d'avant la
     * 0.333), en secondes de partie depuis son début ; dans l'ordre des univers puis des actes. Vide s'il n'existe pas.
     */
    static java.util.SortedMap<Act, Double> actBests(Path file) {
        java.util.SortedMap<Act, Double> bests = new java.util.TreeMap<>();
        try {
            if (!Files.isRegularFile(file)) return bests;
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                int equal = line.indexOf('=');
                if (equal <= 0) continue;
                Act act = Act.parse(line.substring(0, equal));
                try {
                    double seconds = Double.parseDouble(line.substring(equal + 1).strip());
                    if (act != null && seconds >= 0 && !Double.isInfinite(seconds)) bests.put(act, seconds);
                } catch (IllegalArgumentException unreadable) {
                    // une ligne abîmée : écartée
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            return bests;
        }
        return bests;
    }

    /**
     * Garde la sauvegarde de cet acte si son temps bat le meilleur (ou s'il n'y en avait pas) : le texte de la
     * sauvegarde dans {@code save}, le temps dans {@code bests}. Vrai si c'est un nouveau meilleur, écrit.
     */
    static boolean keepAct(Path bests, Path save, Act act, double seconds, String saveText) {
        Map<Act, Double> known = actBests(bests);
        Double before = known.get(act);
        if (before != null && seconds >= before) return false;
        known.put(act, seconds);
        return writeAct(bests, save, known, saveText);
    }

    private static boolean writeAct(Path times, Path save, Map<Act, Double> known, String saveText) {
        StringBuilder text = new StringBuilder();
        known.forEach((each, time) -> text.append(each.key()).append('=').append(time).append('\n'));
        try {
            Files.createDirectories(save.getParent());
            Files.writeString(save, saveText, StandardCharsets.UTF_8);
            Files.writeString(times, text.toString(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException unwritable) {
            return false;
        }
    }

    /**
     * Version 0.333 : le dossier d'une course garde sa partie à chaque acte passé ({@link #actSave}, leurs temps dans
     * {@link #RUN_ACTS}) et sa partie à la fin ({@link #END_SAVE}), d'où elle peut être continuée ou reprise.
     */
    static final String RUN_ACTS = "actes.txt";

    /** La partie d'une course au moment où on l'a quittée, dans son dossier. */
    static final String END_SAVE = "fin.sav";

    /** La partie gardée de cet acte, dans le dossier d'une course. */
    static Path actSave(Path folder, Act act) { return folder.resolve(act.key() + ".sav"); }

    /** Garde la partie de cet acte dans le dossier d'une course, et son temps. Vrai si c'est écrit. */
    static boolean keepRunAct(Path folder, Act act, double seconds, String saveText) {
        Map<Act, Double> known = actBests(folder.resolve(RUN_ACTS));
        known.put(act, seconds);
        return writeAct(folder.resolve(RUN_ACTS), actSave(folder, act), known, saveText);
    }

    /** Les actes qu'une course a passés et dont la partie est gardée, avec leur temps ; vide pour une course d'avant la 0.333. */
    static java.util.SortedMap<Act, Double> runActs(Path folder) {
        java.util.SortedMap<Act, Double> acts = actBests(folder.resolve(RUN_ACTS));
        acts.keySet().removeIf(act -> !Files.isRegularFile(actSave(folder, act)));
        return acts;
    }

    /** Garde la partie de la fin d'une course dans son dossier. Vrai si c'est écrit. */
    static boolean keepEnd(Path folder, String saveText) {
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(END_SAVE), saveText, StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException unwritable) {
            return false;
        }
    }

    /** Le temps de la course, en secondes de partie : la partie en cours depuis son début. */
    static double time(Game game) {
        double time = game.runTimePlayed();
        return Double.isNaN(time) ? 0 : Math.max(0, time);
    }

    /** Les étapes de la course, dans l'ordre, avec leur temps à battre et leur temps atteint. */
    static List<Split> splits(Game game, Plan plan) {
        List<Split> splits = new ArrayList<>();
        double start = game.state().stats().universeStart();
        for (GameStats.Step step : GameStats.Step.values()) {
            double at = game.state().stats().reachedThisUniverseAt(step);
            double reached = Double.isNaN(at) || Double.isNaN(start) ? Double.NaN : Math.max(0, at - start);
            splits.add(new Split(step, plan.target(game.universeNumber(), step), reached));
        }
        return splits;
    }

    /**
     * L'écart d'une étape à son temps à battre, en secondes : négatif en avance, positif en retard. Une étape atteinte
     * garde le sien ; la prochaine étape le voit bouger avec le chrono ; les autres, et celles sans record, n'en ont pas
     * ({@code NaN}).
     */
    static double gap(Split split, double now, boolean next) {
        if (Double.isNaN(split.target())) return Double.NaN;
        if (split.done()) return split.reached() - split.target();
        return next ? now - split.target() : Double.NaN;
    }

    /** Vrai une fois l'univers formé : la course est courue. */
    static boolean finished(Game game) { return game.state().stats().reachedThisUniverse(GameStats.Step.UNIVERSE); }

    /** Un écart écrit avec son signe : « −3 min 10 s » en avance, « +12 s » en retard, « = » à la seconde près. */
    static String signed(double seconds) {
        if (Double.isNaN(seconds)) return "";
        if (Math.abs(seconds) < 0.5) return "=";
        return (seconds < 0 ? "−" : "+") + Format.duration(Math.abs(seconds));
    }

    /** Le temps passé hors de la partie principale, en secondes : depuis sa dernière sauvegarde, au départ de la course. */
    static double outside(long mainSavedAt, long now) {
        return mainSavedAt <= 0 ? 0 : Math.max(0, (now - mainSavedAt) / 1000.0);
    }

    /** Le fichier d'une course : son départ, puis un temps à battre par ligne. */
    static String write(Plan plan) {
        StringBuilder text = new StringBuilder("depart=").append(plan.startedAt()).append('\n');
        if (plan.id() != plan.startedAt()) text.append("course=").append(plan.id()).append('\n');
        if (plan.from() != null) text.append("acte=").append(plan.from().key()).append('\n');
        if (plan.replaces() >= 0) text.append("remplace=").append(plan.replaces()).append('\n');
        plan.targets().forEach((key, seconds) -> text.append(key).append('=').append(seconds).append('\n'));
        return text.toString();
    }

    /** Relit le fichier d'une course ; {@code null} s'il ne dit pas son départ. Une ligne inconnue est écartée. */
    static Plan read(String text) {
        long startedAt = -1;
        long id = -1;
        long replaces = -1;
        Act from = null;
        Map<String, Double> targets = new java.util.TreeMap<>();
        // Avant la 0.335, un temps à battre n'avait que son étape : il vaut pour l'univers d'où la course part.
        Map<String, Double> before = new java.util.TreeMap<>();
        for (String line : text.split("\n")) {
            int equal = line.indexOf('=');
            if (equal <= 0) continue;
            String key = line.substring(0, equal).strip();
            String value = line.substring(equal + 1).strip();
            try {
                if (key.equals("depart")) startedAt = Long.parseLong(value);
                else if (key.equals("course")) id = Long.parseLong(value);
                else if (key.equals("remplace")) replaces = Long.parseLong(value);
                else if (key.equals("acte")) from = Act.parse(value);
                else {
                    double seconds = Double.parseDouble(value);
                    if (seconds < 0 || Double.isInfinite(seconds)) continue;
                    if (recordStep(key) != null) targets.put(key, seconds);
                    else before.put(GameStats.Step.valueOf(key).name(), seconds);
                }
            } catch (IllegalArgumentException unreadable) {
                // une ligne d'une autre version, ou abîmée : écartée
            }
        }
        int universe = from == null ? 1 : from.universe();
        before.forEach((step, seconds) -> targets.putIfAbsent(idle.core.state.GameState.recordKey(universe, step), seconds));
        return startedAt < 0 ? null : new Plan(targets, startedAt, from, id < 0 ? startedAt : id, replaces);
    }

    /** La course de ce fichier, ou {@code null} s'il n'y en a pas (ou s'il ne se relit pas). */
    static Plan load(Path file) {
        try {
            return Files.isRegularFile(file) ? read(Files.readString(file, StandardCharsets.UTF_8)) : null;
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /** Écrit la course dans ce fichier ; vrai si elle est écrite. */
    static boolean save(Path file, Plan plan) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, write(plan), StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException unwritable) {
            return false;
        }
    }

    /** Efface le fichier de la course : elle n'est plus en cours. */
    static void forget(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException | RuntimeException ignored) {
            // le fichier reste : la course se relira au lancement, et pourra être quittée de nouveau
        }
    }

    /**
     * Les records que la course a battus, à reporter dans la partie principale : pour chaque étape, le temps de la
     * course s'il est plus court que celui de la partie principale (ou si elle n'en avait pas).
     */
    static Map<String, Double> beaten(Map<String, Double> race, Map<String, Double> main) {
        Map<String, Double> beaten = new java.util.TreeMap<>();
        race.forEach((step, seconds) -> {
            Double before = main.get(step);
            if (before == null || seconds < before) beaten.put(step, seconds);
        });
        return beaten;
    }
}
