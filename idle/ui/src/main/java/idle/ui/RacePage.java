package idle.ui;

import idle.core.Absence;
import idle.core.Game;
import idle.core.state.GameStats;
import idle.ui.common.Format;
import idle.ui.common.Labels;
import idle.ui.common.ResourceHead;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Version 0.326 : l'onglet Course. Une fois le jeu fini, il lance une partie neuve à côté de la partie principale ; le
 * chrono de la course est au-dessus, chaque étape datée dessous avec son record d'avant la course, son temps et
 * l'écart, en direct pour la prochaine. Quitter la course rend la partie principale, avec le choix de compter ou non
 * le temps passé hors d'elle comme une absence, et combien.
 */
final class RacePage extends VBox {
    /** La couleur de l'onglet : un vert citron de drapeau d'arrivée. */
    static final String COLOR = "#c6f07a";
    private static final String BUTTON_STYLE = "-fx-font-size: 13px; -fx-padding: 6 16; -fx-cursor: hand; -fx-background-radius: 6;"
            + " -fx-border-radius: 6; -fx-text-fill: #0b0e14; -fx-background-color: " + COLOR + "; -fx-border-color: #ffffff;";
    private static final String QUIET_STYLE = "-fx-font-size: 13px; -fx-padding: 6 16; -fx-cursor: hand; -fx-background-radius: 6;"
            + " -fx-border-radius: 6; -fx-text-fill: " + COLOR + "; -fx-background-color: #16202e; -fx-border-color: #3a4a5e;";
    private static final String CELL_STYLE = "-fx-font-size: 13px; -fx-text-fill: #cfd8e3;";
    private static final String HEAD_STYLE = "-fx-font-size: 12px; -fx-text-fill: #8fa3b8; -fx-font-weight: bold;";
    /** En avance, en retard : la couleur double le signe, elle ne le remplace pas. */
    private static final String AHEAD = "-fx-font-size: 13px; -fx-text-fill: #8ff0a4;";
    private static final String BEHIND = "-fx-font-size: 13px; -fx-text-fill: #ff9a8a;";
    /** Clics de confirmation : le départ met la partie principale de côté. */
    private static final double CONFIRM_SECONDS = 4;

    /** Ce que la fenêtre fait pour la page : savoir si une course est en cours, la lancer, la quitter. */
    interface Actions {
        /** La course en cours, ou {@code null}. */
        Race.Plan plan();

        /** Vrai si le jeu sauvegarde : sans sauvegarde, pas de course (la partie principale serait perdue). */
        boolean canSave();

        /**
         * Lance une course : la partie principale est écrite et mise de côté, une partie neuve commence ; depuis cet
         * acte (version 0.329), la partie de son meilleur temps reprend, chrono compris. {@code null} : de zéro.
         * Version 0.334 : {@code replaces}, la course de l'historique plein qu'elle remplacera en le quittant
         * ({@code -1} : aucune, l'historique a de la place).
         */
        void start(Race.Act from, long replaces);

        /** Les meilleurs temps d'arrivée aux actes, dont la partie est gardée (version 0.329 ; par univers depuis la 0.333). */
        java.util.SortedMap<Race.Act, Double> actBests();

        /** Les courses passées, de la plus récente à la plus ancienne (version 0.329). */
        List<Race.Run> history();

        /** Version 0.333 : les actes qu'une course a passés et dont elle garde la partie, avec leur temps. */
        java.util.SortedMap<Race.Act, Double> runActs(Race.Run run);

        /** Version 0.333 : vrai si la partie de la fin de cette course est gardée (elle peut continuer). */
        boolean runSaved(Race.Run run);

        /** Version 0.333 : continue cette course, de là où elle a été quittée. */
        void continueRun(Race.Run run);

        /**
         * Version 0.333 : une course nouvelle, depuis la partie que cette course a gardée à cet acte. Version 0.334 :
         * {@code replaces}, comme pour {@link #start}.
         */
        void resume(Race.Run run, Race.Act act, long replaces);

        /** Version 0.333 : efface cette course de l'historique, et ses parties gardées. */
        void delete(Race.Run run);

        /** Quitte la course et rend la partie principale ; {@code absence} secondes y sont rejouées (0 : rien). */
        void quit(double absence);

        /** Vrai si le temps hors ligne est rejoué (réglage « Sauvegarde et absence »). */
        boolean offline();
    }

    private final Game game;
    private final Actions actions;
    private final ResourceHead head = ResourceHead.title("Course", COLOR);
    private final Label intro = new Label();
    private final Label chrono = new Label();
    /** Version 0.336 : l'univers où la course en est, sous le chrono. */
    private final Label universeLabel = new Label();
    /**
     * Version 0.336 : les temps par univers : un bouton ouvre un menu des univers et, dessous, les records de chaque
     * étape dans l'univers choisi.
     */
    private final Button timesButton = new Button("Voir les temps par univers");
    private final javafx.scene.control.ComboBox<Integer> timesUniverse = universeMenu();
    private final GridPane timesTable = new GridPane();
    private final VBox timesBox = new VBox(8);
    /** Version 0.336 : l'univers des départs depuis un acte, et celui des reprises de la course ouverte. */
    private final javafx.scene.control.ComboBox<Integer> startUniverse = universeMenu();
    private final javafx.scene.control.ComboBox<Integer> runUniverse = universeMenu();
    private final HBox startUniverseRow = menuRow(startUniverse);
    private final HBox runUniverseRow = menuRow(runUniverse);
    /** La page montrait-elle une course à la dernière mise à jour ({@code null} : pas encore montrée). */
    private Boolean shownRacing;
    /** Vrai pendant que la page remplit elle-même un menu : ce n'est pas un choix du joueur. */
    private boolean filling;
    /** La langue des menus, pour les retraduire quand elle change. */
    private idle.ui.common.Lang.Language menuLanguage = idle.ui.common.Lang.current();
    private final Label status = new Label();
    private final GridPane table = new GridPane();
    private final Button startButton = new Button("Commencer une course");
    private final Button quitButton = new Button("Quitter la course");
    private final VBox quitBox = new VBox(8);
    private final ToggleGroup absenceGroup = new ToggleGroup();
    private final RadioButton none = new RadioButton("Ne pas compter le temps passé hors de la partie principale");
    private final RadioButton all = new RadioButton();
    private final RadioButton some = new RadioButton("En compter :");
    private final Spinner<Integer> hours = new Spinner<>(0, (int) (Absence.MAX_SECONDS / 3600), 1);
    private final Spinner<Integer> minutes = new Spinner<>(0, 59, 0, 5);
    private final Label absenceNote = new Label();
    private final Button backButton = new Button("Revenir à la partie principale");
    private double startArmed = 0;
    /** Le bouton armé (version 0.333, un nom par bouton) : « zero », « best:u1-a2 », « continue », « resume:u2-a1 », « delete ». */
    private String armedKey;

    /**
     * Version 0.333 : un bouton à deux clics, son nom, son texte au repos et armé, et ce qu'il fait au second clic.
     */
    private record Choice(String key, Button button, String text, String armedText) {}

    /** Les départs depuis le meilleur temps de chaque acte de chaque univers, avec leurs temps lus en dernier. */
    private final List<Choice> startChoices = new java.util.ArrayList<>();
    private java.util.SortedMap<Race.Act, Double> shownBests = new java.util.TreeMap<>();
    private final Label actNote = new Label("Ou depuis votre meilleur temps à un acte :");
    private final javafx.scene.layout.FlowPane actRow = new javafx.scene.layout.FlowPane(8, 6);
    /** Version 0.333 : ce qu'on peut faire de la course ouverte : la continuer, la reprendre à un acte, l'effacer. */
    private final List<Choice> runChoices = new java.util.ArrayList<>();
    private final javafx.scene.layout.FlowPane runActions = new javafx.scene.layout.FlowPane(8, 6);
    private final Label runNote = new Label();
    /**
     * Version 0.334 : l'historique plein, une course nouvelle en remplacera une. Le départ attend le choix : il reçoit
     * la course choisie ; {@code null} quand rien n'attend.
     */
    private java.util.function.LongConsumer pendingStart;
    private final List<Choice> replaceChoices = new java.util.ArrayList<>();
    private final Label replaceNote = new Label();
    private final VBox replaceList = new VBox(4);
    private final Button cancelReplace = new Button("Annuler");
    private final VBox replaceBox = new VBox(8, replaceNote, replaceList, cancelReplace);
    /** L'historique : un bouton par course passée, et les temps de celle qu'on a cliquée. */
    private final Label historyTitle = new Label("Courses passées");
    private final VBox historyList = new VBox(4);
    private final Label runSummary = new Label();
    private final GridPane runTable = new GridPane();
    private List<Race.Run> runs = List.of();
    private Race.Run selectedRun;
    private long historyReadAt;
    /** Version 0.334 : la course de l'historique que la course en cours remplacera, telle que montrée ({@code -1} : aucune). */
    private long shownReplaces = -1;

    RacePage(Game game, Actions actions) {
        super(14);
        this.game = game;
        this.actions = actions;
        setAlignment(Pos.TOP_CENTER);
        setStyle("-fx-padding: 18 24 24 24;");
        Labels.note(intro, 640);
        chrono.setStyle("-fx-font-size: 40px; -fx-font-weight: bold; -fx-text-fill: " + COLOR + ";");
        Labels.note(status, 640);
        universeLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: " + COLOR + ";");
        timesButton.setFocusTraversable(false);
        timesButton.setStyle(QUIET_STYLE);
        timesButton.setOnAction(event -> {
            boolean open = !timesBox.isVisible();
            timesBox.setVisible(open);
            timesBox.setManaged(open);
            if (open) {
                fillTimesMenu();
                showTimes();
            }
            refresh();
        });
        timesUniverse.valueProperty().addListener((property, before, now) -> { if (!filling) showTimes(); });
        timesTable.setHgap(28);
        timesTable.setVgap(5);
        timesTable.setAlignment(Pos.TOP_CENTER);
        timesBox.getChildren().addAll(menuRow(timesUniverse), timesTable);
        timesBox.setAlignment(Pos.TOP_CENTER);
        timesBox.setVisible(false);
        timesBox.setManaged(false);
        startUniverse.valueProperty().addListener((property, before, now) -> {
            if (filling) return;
            rebuildStarts(shownBests);
            refresh();
        });
        runUniverse.valueProperty().addListener((property, before, now) -> { if (!filling) showResumes(); });
        table.setHgap(28);
        table.setVgap(5);
        table.setAlignment(Pos.TOP_CENTER);
        startButton.setFocusTraversable(false);
        startButton.setOnAction(event -> arm("zero", () -> begin(replaces -> actions.start(null, replaces))));
        actNote.setStyle(CELL_STYLE);
        actRow.setAlignment(Pos.CENTER);
        actRow.setPrefWrapLength(640);
        actRow.setMaxWidth(680);
        runActions.setAlignment(Pos.CENTER);
        runActions.setPrefWrapLength(640);
        runActions.setMaxWidth(680);
        Labels.note(runNote, 640);
        Labels.note(replaceNote, 640);
        replaceNote.setStyle(CELL_STYLE);
        replaceList.setAlignment(Pos.TOP_CENTER);
        replaceBox.setAlignment(Pos.TOP_CENTER);
        replaceBox.setStyle("-fx-padding: 10; -fx-border-color: " + COLOR + "; -fx-border-radius: 6;");
        replaceBox.setMaxWidth(720);
        replaceBox.setVisible(false);
        replaceBox.setManaged(false);
        cancelReplace.setFocusTraversable(false);
        cancelReplace.setStyle(QUIET_STYLE);
        cancelReplace.setOnAction(event -> {
            pendingStart = null;
            refresh();
        });
        historyTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-padding: 10 0 0 0; -fx-text-fill: " + COLOR + ";");
        historyList.setAlignment(Pos.TOP_CENTER);
        Labels.note(runSummary, 640);
        runTable.setHgap(28);
        runTable.setVgap(5);
        runTable.setAlignment(Pos.TOP_CENTER);
        quitButton.setFocusTraversable(false);
        quitButton.setStyle(QUIET_STYLE);
        quitButton.setOnAction(event -> {
            boolean open = !quitBox.isVisible();
            quitBox.setVisible(open);
            quitBox.setManaged(open);
            refresh();
        });
        for (RadioButton choice : List.of(none, all, some)) {
            choice.setToggleGroup(absenceGroup);
            choice.setFocusTraversable(false);
            choice.setStyle(CELL_STYLE);
        }
        all.setSelected(true);
        hours.setPrefWidth(70);
        minutes.setPrefWidth(70);
        hours.setEditable(true);
        minutes.setEditable(true);
        hours.valueProperty().addListener((property, before, now) -> some.setSelected(true));
        minutes.valueProperty().addListener((property, before, now) -> some.setSelected(true));
        Label h = new Label("h");
        h.setStyle(CELL_STYLE);
        Label min = new Label("min");
        min.setStyle(CELL_STYLE);
        HBox someRow = new HBox(6, some, hours, h, minutes, min);
        someRow.setAlignment(Pos.CENTER_LEFT);
        Labels.note(absenceNote, 560);
        backButton.setFocusTraversable(false);
        backButton.setStyle(BUTTON_STYLE);
        backButton.setOnAction(event -> {
            double absence = chosenAbsence();
            quitBox.setVisible(false);
            quitBox.setManaged(false);
            actions.quit(absence);
        });
        VBox choices = new VBox(6, none, all, someRow);
        choices.setMaxWidth(USE_PREF_SIZE);
        quitBox.getChildren().addAll(choices, absenceNote, backButton);
        quitBox.setAlignment(Pos.TOP_CENTER);
        quitBox.setVisible(false);
        quitBox.setManaged(false);
        getChildren().addAll(intro, chrono, universeLabel, status, table, startButton, actNote, startUniverseRow, actRow, replaceBox,
                quitButton, quitBox, timesButton, timesBox, historyTitle, historyList, runSummary, runTable, runUniverseRow,
                runActions, runNote);
    }

    /**
     * Un clic sur un bouton à deux clics : le premier l'arme, le second (sur le même, dans les quelques secondes)
     * fait ce qu'il dit. Un départ met la partie principale de côté ; un effacement ne se défait pas.
     */
    private void arm(String key, Runnable action) {
        if (startArmed > 0 && key.equals(armedKey)) {
            startArmed = 0;
            armedKey = null;
            action.run();
        } else {
            startArmed = CONFIRM_SECONDS;
            armedKey = key;
        }
        refresh();
    }

    /**
     * Version 0.334 : un départ de course nouvelle. Si l'historique a de la place, la course part ; s'il est plein, la
     * page prévient et demande laquelle la nouvelle remplacera : le départ attend ce choix.
     */
    private void begin(java.util.function.LongConsumer start) {
        List<Race.Run> now = actions.history();
        if (!Race.full(now)) {
            start.accept(-1);
            return;
        }
        pendingStart = start;
        replaceChoices.clear();
        replaceList.getChildren().clear();
        replaceNote.setText(idle.ui.common.Lang.tr("L'historique est plein (" + Race.MAX_RUNS + " courses) : la nouvelle course "
                + "en remplacera une, effacée avec ses parties gardées quand vous quitterez la nouvelle. Laquelle ?"));
        Race.Run best = Race.best(now);
        for (Race.Run run : now) {
            choice(replaceChoices, replaceList, "replace:" + run.startedAt(), runLine(run, run.equals(best)),
                    "Cliquer encore pour remplacer cette course",
                    "La nouvelle course prendra sa place dans l'historique quand vous la quitterez ; celle-ci sera effacée, "
                            + "avec ses parties gardées.", () -> {
                        java.util.function.LongConsumer waiting = pendingStart;
                        pendingStart = null;
                        if (waiting != null) waiting.accept(run.startedAt());
                    });
        }
    }

    /** Version 0.336 : un menu déroulant d'univers, chacun écrit « Univers N » dans la langue du jeu. */
    private static javafx.scene.control.ComboBox<Integer> universeMenu() {
        javafx.scene.control.ComboBox<Integer> menu = new javafx.scene.control.ComboBox<>();
        menu.setFocusTraversable(false);
        menu.setConverter(universeNames());
        return menu;
    }

    private static javafx.util.StringConverter<Integer> universeNames() {
        return new javafx.util.StringConverter<>() {
            @Override
            public String toString(Integer universe) { return universe == null ? "" : idle.ui.common.Lang.tr("Univers " + universe); }

            @Override
            public Integer fromString(String text) { return null; }
        };
    }

    /** Un menu d'univers précédé de son nom. */
    private static HBox menuRow(javafx.scene.control.ComboBox<Integer> menu) {
        Label name = new Label("Univers :");
        name.setStyle(CELL_STYLE);
        HBox row = new HBox(8, name, menu);
        row.setAlignment(Pos.CENTER);
        return row;
    }

    /**
     * Remplit un menu d'univers sans que ce soit un choix du joueur ; garde l'univers choisi s'il y est encore, sinon
     * prend {@code fallback} (ou le premier). Caché s'il n'y a qu'un univers à choisir.
     */
    private void offer(javafx.scene.control.ComboBox<Integer> menu, HBox row, java.util.Collection<Integer> universes, int fallback) {
        List<Integer> items = universes.stream().distinct().sorted().toList();
        filling = true;
        if (!menu.getItems().equals(items)) menu.getItems().setAll(items);
        Integer chosen = menu.getValue();
        if (chosen == null || !items.contains(chosen)) {
            Integer pick = items.contains(fallback) ? Integer.valueOf(fallback) : items.isEmpty() ? null : items.get(0);
            menu.setValue(pick);
        }
        filling = false;
        boolean shown = items.size() > 1;
        row.setVisible(shown);
        row.setManaged(shown);
    }

    /** Les univers qui ont un record (et celui de la partie en cours), dans le menu des temps. */
    private void fillTimesMenu() {
        java.util.Set<Integer> universes = new java.util.TreeSet<>();
        universes.add(game.universeNumber());
        game.state().records().keySet().forEach(key -> {
            if (Race.recordStep(key) != null) universes.add(Integer.parseInt(key.substring(1, key.indexOf('.'))));
        });
        offer(timesUniverse, (HBox) timesBox.getChildren().get(0), universes, game.universeNumber());
        // Le menu des temps reste visible même pour un seul univers : il dit duquel sont les temps.
        timesBox.getChildren().get(0).setVisible(true);
        timesBox.getChildren().get(0).setManaged(true);
    }

    /** Les records de chaque étape dans l'univers choisi. */
    private void showTimes() {
        timesTable.getChildren().clear();
        Integer universe = timesUniverse.getValue();
        if (universe == null) return;
        String[] heads = {"Étape", "Record"};
        for (int c = 0; c < heads.length; c++) {
            Label head = new Label(idle.ui.common.Lang.tr(heads[c]));
            head.setStyle(HEAD_STYLE);
            timesTable.add(head, c, 0);
        }
        int row = 1;
        for (GameStats.Step step : GameStats.Step.values()) {
            double record = game.recordOf(universe, step);
            Label name = new Label(idle.ui.common.Lang.tr(step.label()));
            name.setStyle(CELL_STYLE);
            Label time = new Label(Double.isNaN(record) ? "—" : idle.ui.common.Lang.tr(Format.duration(record)));
            time.setStyle(CELL_STYLE);
            timesTable.add(name, 0, row);
            timesTable.add(time, 1, row);
            row++;
        }
    }

    /** Un bouton à deux clics, rangé dans {@code list} et dans {@code row}. */
    private void choice(List<Choice> list, javafx.scene.layout.Pane row, String key, String text, String armedText, String tip,
            Runnable action) {
        Button button = new Button();
        button.setFocusTraversable(false);
        button.setOnAction(event -> arm(key, action));
        Labels.tip(button, tip);
        list.add(new Choice(key, button, text, armedText));
        row.getChildren().add(button);
    }

    /** Les textes des boutons à deux clics, armés ou non. */
    private void showChoices(List<Choice> list) {
        for (Choice choice : list) {
            boolean armed = startArmed > 0 && choice.key().equals(armedKey);
            String text = idle.ui.common.Lang.tr(armed ? choice.armedText() : choice.text());
            if (!text.equals(choice.button().getText())) choice.button().setText(text);
            String style = armed ? BUTTON_STYLE : QUIET_STYLE;
            if (!style.equals(choice.button().getStyle())) choice.button().setStyle(style);
        }
    }

    /** Le bandeau de l'onglet : son titre. */
    ResourceHead head() { return head; }

    /** Vrai si l'onglet a lieu d'être : le jeu fini, ou une course en cours. */
    static boolean open(Game game, Race.Plan plan) { return plan != null || game.isGameFinished(); }

    /** Le temps d'absence choisi en quittant, en secondes, borné à ce que le jeu rejoue. */
    double chosenAbsence() {
        Race.Plan plan = actions.plan();
        double outside = plan == null ? 0 : Race.outside(plan.startedAt(), System.currentTimeMillis());
        double chosen;
        if (none.isSelected()) chosen = 0;
        else if (all.isSelected()) chosen = outside;
        else chosen = hours.getValue() * 3600.0 + minutes.getValue() * 60.0;
        return Math.max(0, Math.min(chosen, Absence.MAX_SECONDS));
    }

    /** Fait vieillir la confirmation du départ. */
    void tick(double dt) {
        if (startArmed <= 0) return;
        startArmed = Math.max(0, startArmed - dt);
        if (startArmed == 0) refresh();
    }

    /** Remet la page à jour : le chrono et les écarts bougent à chaque image. */
    void refresh() {
        Race.Plan plan = actions.plan();
        boolean racing = plan != null;
        intro.setText(idle.ui.common.Lang.tr(racing
                ? "Une course en cours : la partie principale attend, intacte. Pendant la course, l'import et les points de "
                        + "reprise attendent aussi, et « Recommencer de zéro » ne fait repartir que la course."
                : "Une course repart d'une partie neuve, chrono en main, à côté de votre partie : celle-ci est écrite et mise "
                        + "de côté, puis rendue quand vous quittez la course. Chaque étape se compare en direct à son record. "
                        + "Les records battus pendant la course restent. Une course quittée entre dans l'historique, dessous, "
                        + "avec sa partie à chaque acte passé et à la fin : elle peut continuer, ou repartir d'un de ses actes. "
                        + "La plus rapide à chaque acte de chaque univers garde aussi sa partie, d'où une course peut partir."));
        chrono.setVisible(racing);
        chrono.setManaged(racing);
        universeLabel.setVisible(racing);
        universeLabel.setManaged(racing);
        if (racing) universeLabel.setText(idle.ui.common.Lang.tr("Univers " + game.universeNumber()));
        if (shownRacing == null || shownRacing != racing) {
            // La course commence ou finit : la partie change, les temps repartent de l'univers où elle en est.
            shownRacing = racing;
            if (timesBox.isVisible()) {
                filling = true;
                timesUniverse.setValue(null);
                filling = false;
                fillTimesMenu();
                showTimes();
            }
        }
        timesButton.setText(idle.ui.common.Lang.tr(timesBox.isVisible() ? "Cacher les temps par univers" : "Voir les temps par univers"));
        if (idle.ui.common.Lang.current() != menuLanguage) {
            menuLanguage = idle.ui.common.Lang.current();
            for (var menu : List.of(timesUniverse, startUniverse, runUniverse)) menu.setConverter(universeNames());
            if (timesBox.isVisible()) showTimes();
        }
        table.setVisible(racing);
        table.setManaged(racing);
        startButton.setVisible(!racing);
        startButton.setManaged(!racing);
        quitButton.setVisible(racing);
        quitButton.setManaged(racing);
        if (!racing) {
            quitBox.setVisible(false);
            quitBox.setManaged(false);
            boolean can = actions.canSave();
            startButton.setDisable(!can);
            java.util.SortedMap<Race.Act, Double> bests = can ? actions.actBests() : new java.util.TreeMap<>();
            if (!bests.equals(shownBests)) rebuildStarts(bests);
            boolean zero = startArmed > 0 && "zero".equals(armedKey);
            startButton.setText(idle.ui.common.Lang.tr(zero ? "Cliquer encore pour commencer"
                    : bests.isEmpty() ? "Commencer une course" : "Commencer de zéro"));
            startButton.setStyle(zero ? BUTTON_STYLE : QUIET_STYLE);
            showChoices(startChoices);
            actNote.setVisible(!bests.isEmpty());
            actNote.setManaged(!bests.isEmpty());
            if (bests.isEmpty()) {
                startUniverseRow.setVisible(false);
                startUniverseRow.setManaged(false);
            }
            actRow.setVisible(!bests.isEmpty());
            actRow.setManaged(!bests.isEmpty());
            boolean asking = pendingStart != null;
            replaceBox.setVisible(asking);
            replaceBox.setManaged(asking);
            showChoices(replaceChoices);
            status.setText(idle.ui.common.Lang.tr(can ? "" : "Jeu lancé sans sauvegarde : la partie principale ne pourrait pas être mise de côté."));
            status.setManaged(!can);
            status.setVisible(!can);
            showHistory();
            return;
        }
        actNote.setVisible(false);
        actNote.setManaged(false);
        startUniverseRow.setVisible(false);
        startUniverseRow.setManaged(false);
        pendingStart = null;
        replaceBox.setVisible(false);
        replaceBox.setManaged(false);
        actRow.setVisible(false);
        actRow.setManaged(false);
        showHistory();
        double now = Race.time(game);
        chrono.setText(idle.ui.common.Lang.tr(Format.duration(now)));
        List<Race.Split> splits = Race.splits(game, plan);
        GameStats.Step next = game.nextStep();
        fill(splits, now, next);
        boolean finished = Race.finished(game);
        double total = splits.get(splits.size() - 1).reached();
        status.setText(idle.ui.common.Lang.tr(finished ? "Course finie en " + Format.duration(total) + "." : next == null ? "" : "Prochaine étape : " + next.label() + "."));
        status.setManaged(!status.getText().isEmpty());
        status.setVisible(!status.getText().isEmpty());
        quitButton.setText(idle.ui.common.Lang.tr(quitBox.isVisible() ? "Rester dans la course" : "Quitter la course"));
        double outside = Race.outside(plan.startedAt(), System.currentTimeMillis());
        all.setText(idle.ui.common.Lang.tr("Le compter en entier : " + Format.duration(Math.min(outside, Absence.MAX_SECONDS))
                + (outside > Absence.MAX_SECONDS ? " (au plus " + (int) (Absence.MAX_SECONDS / 3600) + " h sont rejouées)" : "")));
        absenceNote.setText(idle.ui.common.Lang.tr(actions.offline()
                ? "Le temps compté est rejoué dans la partie principale comme une absence, avec son bilan, au rythme de l'absence."
                : "Le temps hors ligne est coupé dans les réglages : rien ne sera rejoué, quel que soit le choix."));
    }

    /**
     * Version 0.329 : l'historique des courses, relu au plus une fois par seconde. Un clic sur une course montre ses
     * temps dessous ; un second clic les cache.
     */
    private void showHistory() {
        long now = System.nanoTime();
        long replacing = actions.plan() == null ? -1 : actions.plan().replaces();
        if (now - historyReadAt > 1_000_000_000L || historyReadAt == 0 || replacing != shownReplaces) {
            historyReadAt = now;
            List<Race.Run> read = actions.history();
            if (!read.equals(runs) || replacing != shownReplaces) {
                shownReplaces = replacing;
                runs = read;
                if (selectedRun != null && !runs.contains(selectedRun)) selectedRun = null;
                rebuildHistory();
            }
        }
        boolean any = !runs.isEmpty();
        historyTitle.setVisible(any);
        historyTitle.setManaged(any);
        historyList.setVisible(any);
        historyList.setManaged(any);
        boolean open = selectedRun != null;
        runSummary.setVisible(open);
        runSummary.setManaged(open);
        runTable.setVisible(open);
        runTable.setManaged(open);
        // Version 0.333 : pendant une course, l'historique se lit seulement.
        boolean acts = open && actions.plan() == null && !runChoices.isEmpty();
        boolean menu = acts && runUniverse.getItems().size() > 1;
        runUniverseRow.setVisible(menu);
        runUniverseRow.setManaged(menu);
        runActions.setVisible(acts);
        runActions.setManaged(acts);
        boolean note = open && actions.plan() == null && !runNote.getText().isEmpty();
        runNote.setVisible(note);
        runNote.setManaged(note);
        showChoices(runChoices);
    }

    /** Les actes gardés de la course ouverte, et la place de ses reprises parmi ses boutons. */
    private java.util.SortedMap<Race.Act, Double> shownActs = new java.util.TreeMap<>();
    private int resumeAt;

    /** Version 0.336 : les reprises de la course ouverte, dans l'univers choisi au menu. */
    private void addResumes() {
        Race.Run run = selectedRun;
        Integer universe = runUniverse.getValue();
        shownActs.forEach((act, seconds) -> {
            if (universe != null && act.universe() != universe) return;
            choice(runChoices, runActions, "resume:" + act.key(),
                    "Reprendre à l'acte " + act.number() + " de l'univers " + act.universe() + " (" + Format.duration(seconds) + ")",
                    "Cliquer encore pour reprendre à l'acte " + act.number() + " de l'univers " + act.universe(),
                    "Une course nouvelle, depuis la partie de cette course à " + act.label() + ", chrono à " + Format.duration(seconds)
                            + ". Cette course-ci reste dans l'historique.", () -> begin(replaces -> actions.resume(run, act, replaces)));
        });
    }

    /** L'univers des reprises a changé : leurs boutons sont refaits, les autres restent. */
    private void showResumes() {
        if (selectedRun == null) return;
        for (int i = runChoices.size() - 1; i >= 0; i--) {
            if (runChoices.get(i).key().startsWith("resume:")) {
                runActions.getChildren().remove(runChoices.get(i).button());
                runChoices.remove(i);
            }
        }
        List<Choice> tail = new java.util.ArrayList<>(runChoices.subList(resumeAt, runChoices.size()));
        runChoices.removeAll(tail);
        runActions.getChildren().removeAll(tail.stream().map(Choice::button).toList());
        addResumes();
        runChoices.addAll(tail);
        tail.forEach(choice -> runActions.getChildren().add(choice.button()));
        refresh();
    }

    /** Version 0.333 : un départ par acte qui a un meilleur temps, dans l'ordre des univers puis des actes. */
    private void rebuildStarts(java.util.SortedMap<Race.Act, Double> bests) {
        shownBests = bests;
        startChoices.clear();
        actRow.getChildren().clear();
        // Version 0.336 : les départs d'un univers à la fois, choisi dans le menu (le plus avancé d'abord).
        List<Integer> universes = bests.keySet().stream().map(Race.Act::universe).toList();
        offer(startUniverse, startUniverseRow, universes, universes.isEmpty() ? 1 : universes.get(universes.size() - 1));
        Integer universe = startUniverse.getValue();
        bests.forEach((act, best) -> { if (universe == null || act.universe() == universe) choice(startChoices, actRow, "best:" + act.key(),
                "Commencer à l'acte " + act.number() + " de l'univers " + act.universe() + " (" + Format.duration(best) + ")",
                "Cliquer encore pour commencer à l'acte " + act.number() + " de l'univers " + act.universe(),
                "Reprend la partie de votre meilleure arrivée à " + act.label() + ", chrono à " + Format.duration(best) + ".",
                () -> begin(replaces -> actions.start(act, replaces))); });
    }

    private void rebuildHistory() {
        historyList.getChildren().clear();
        Race.Run best = Race.best(runs);
        for (Race.Run run : runs) {
            // Version 0.334 : la course que la course en cours remplacera le dit.
            String doomed = run.startedAt() == shownReplaces ? " · remplacée quand vous quitterez la course" : "";
            Button button = new Button(idle.ui.common.Lang.tr(runLine(run, run.equals(best)) + doomed));
            button.setFocusTraversable(false);
            button.setStyle(run.equals(selectedRun) ? BUTTON_STYLE : QUIET_STYLE);
            button.setOnAction(event -> {
                selectedRun = run.equals(selectedRun) ? null : run;
                rebuildHistory();
                showRun();
                showHistory();
            });
            historyList.getChildren().add(button);
        }
        showRun();
    }

    /** Une course de l'historique en une ligne : sa date, son chrono, comment elle s'est arrêtée. */
    static String runLine(Race.Run run, boolean best) {
        String date = java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm")
                .format(java.time.Instant.ofEpochMilli(run.endedAt()).atZone(java.time.ZoneId.systemDefault()));
        GameStats.Step last = run.reached();
        String end = run.finished() ? "finie" : last == null ? "arrêtée avant la première fusion" : "arrêtée après « " + last.label() + " »";
        return (best ? "★ " : "") + date + " · " + Format.duration(run.time()) + " · " + end
                + (run.from() == null ? "" : " · depuis " + run.from().label());
    }

    /** Les temps de la course cliquée : l'étape, son temps à battre d'alors, son temps, l'écart. */
    private void showRun() {
        runTable.getChildren().clear();
        runChoices.clear();
        runActions.getChildren().clear();
        runNote.setText("");
        if (selectedRun == null) return;
        Race.Run run = selectedRun;
        if (actions.runSaved(run)) {
            choice(runChoices, runActions, "continue", "Continuer cette course (" + Format.duration(run.time()) + ")",
                    "Cliquer encore pour continuer",
                    "Reprend cette course là où vous l'avez quittée, chrono compris, contre ses temps à battre d'alors. "
                            + "Votre partie est mise de côté, intacte.", () -> actions.continueRun(run));
        }
        shownActs = actions.runActs(run);
        List<Integer> universes = shownActs.keySet().stream().map(Race.Act::universe).toList();
        offer(runUniverse, runUniverseRow, universes, universes.isEmpty() ? 1 : universes.get(universes.size() - 1));
        resumeAt = runChoices.size();
        addResumes();
        choice(runChoices, runActions, "delete", "Supprimer cette course", "Cliquer encore pour supprimer",
                "Efface la course de l'historique, et ses parties gardées. Les meilleurs temps aux actes restent.",
                () -> {
                    selectedRun = null;
                    historyReadAt = 0;
                    actions.delete(run);
                    rebuildHistory();
                });
        if (runChoices.size() == 1) {
            runNote.setText(idle.ui.common.Lang.tr("Cette course date d'avant la version 0.333 : sa partie n'a pas été gardée, "
                    + "elle ne peut ni continuer ni reprendre."));
        }
        runSummary.setText(idle.ui.common.Lang.tr("Course du " + runLine(selectedRun, false) + "."));
        String[] heads = {"Étape", "Record", "Course", "Écart"};
        for (int c = 0; c < heads.length; c++) {
            Label label = new Label(heads[c]);
            label.setStyle(HEAD_STYLE);
            runTable.add(label, c, 0);
        }
        int row = 1;
        for (Race.Split split : selectedRun.splits()) {
            double gap = Race.gap(split, 0, false);
            String[] cells = {split.step().label(), Double.isNaN(split.target()) ? "—" : Format.duration(split.target()),
                    split.done() ? Format.duration(split.reached()) : "", Race.signed(gap)};
            for (int c = 0; c < cells.length; c++) {
                Label label = new Label(cells[c]);
                label.setStyle(c == 3 && !Double.isNaN(gap) ? (gap < 0 ? AHEAD : BEHIND) : CELL_STYLE);
                runTable.add(label, c, row);
            }
            row++;
        }
    }

    /** Les lignes de l'historique affichées, pour les vérifications. */
    List<String> historyLines() {
        return historyList.getChildren().stream().map(node -> ((Button) node).getText()).toList();
    }

    /** Ouvre les temps d'une course de l'historique, pour les vérifications. */
    void openRun(int index) { ((Button) historyList.getChildren().get(index)).fire(); }

    /** Les temps de la course ouverte, ligne par ligne. */
    List<String> runRows() {
        List<String> rows = new java.util.ArrayList<>();
        for (int i = 0; i + 4 <= runTable.getChildren().size(); i += 4) {
            StringBuilder row = new StringBuilder();
            for (int c = 0; c < 4; c++) row.append(c > 0 ? " | " : "").append(((Label) runTable.getChildren().get(i + c)).getText());
            rows.add(row.toString());
        }
        return rows;
    }

    /** Le bouton de départ depuis le meilleur temps de cet acte, pour les vérifications ; {@code null} s'il n'y en a pas. */
    Button actButton(Race.Act act) {
        for (Choice choice : startChoices) if (choice.key().equals("best:" + act.key())) return choice.button();
        return null;
    }

    /** Les boutons de la course ouverte (continuer, reprendre, supprimer), pour les vérifications. */
    List<Button> runButtons() { return runChoices.stream().map(Choice::button).toList(); }

    /** Version 0.334 : les courses proposées au remplacement, l'historique plein ; vide si rien n'attend. */
    List<Button> replaceButtons() { return pendingStart == null ? List.of() : replaceChoices.stream().map(Choice::button).toList(); }

    /** Le bouton qui renonce au départ en attente, pour les vérifications. */
    Button cancelReplace() { return cancelReplace; }

    /** Version 0.336 : les menus d'univers et les temps par univers, pour les vérifications. */
    javafx.scene.control.ComboBox<Integer> startUniverse() { return startUniverse; }

    javafx.scene.control.ComboBox<Integer> runUniverse() { return runUniverse; }

    javafx.scene.control.ComboBox<Integer> timesUniverse() { return timesUniverse; }

    Button timesButton() { return timesButton; }

    Label universeLabel() { return universeLabel; }

    /** Les temps par univers, une ligne par étape : « étape | record ». */
    List<String> timesLines() {
        List<String> lines = new java.util.ArrayList<>();
        for (int i = 2; i + 1 < timesTable.getChildren().size(); i += 2) {
            lines.add(((Label) timesTable.getChildren().get(i)).getText() + " | " + ((Label) timesTable.getChildren().get(i + 1)).getText());
        }
        return lines;
    }

    /** La note de la course ouverte, pour les vérifications. */
    Label runNote() { return runNote; }

    /** Le tableau des étapes : l'étape, son record, son temps dans la course, l'écart. */
    private void fill(List<Race.Split> splits, double now, GameStats.Step next) {
        if (table.getChildren().isEmpty()) {
            String[] heads = {"Étape", "Record", "Course", "Écart"};
            for (int c = 0; c < heads.length; c++) {
                Label label = new Label(heads[c]);
                label.setStyle(HEAD_STYLE);
                table.add(label, c, 0);
            }
            for (int r = 0; r < splits.size(); r++) {
                for (int c = 0; c < heads.length; c++) table.add(new Label(), c, r + 1);
            }
        }
        for (int r = 0; r < splits.size(); r++) {
            Race.Split split = splits.get(r);
            boolean isNext = split.step() == next;
            double gap = Race.gap(split, now, isNext);
            set(r, 0, (isNext ? "▸ " : "") + split.step().label(), isNext ? "-fx-font-size: 13px; -fx-text-fill: " + COLOR + ";" : CELL_STYLE);
            set(r, 1, Double.isNaN(split.target()) ? "—" : Format.duration(split.target()), CELL_STYLE);
            set(r, 2, split.done() ? Format.duration(split.reached()) : isNext ? Format.duration(now) : "", CELL_STYLE);
            set(r, 3, Race.signed(gap), Double.isNaN(gap) ? CELL_STYLE : gap < 0 ? AHEAD : BEHIND);
        }
    }

    private void set(int row, int column, String text, String style) {
        Label label = (Label) table.getChildren().get(4 + row * 4 + column);
        if (!idle.ui.common.Lang.tr(text).equals(label.getText())) label.setText(idle.ui.common.Lang.tr(text));
        if (!style.equals(label.getStyle())) label.setStyle(style);
    }

    /** Les textes du tableau, ligne par ligne, pour les vérifications. */
    List<String> rows() {
        List<String> rows = new java.util.ArrayList<>();
        int columns = 4;
        for (int i = 0; i + columns <= table.getChildren().size(); i += columns) {
            StringBuilder row = new StringBuilder();
            for (int c = 0; c < columns; c++) row.append(c > 0 ? " | " : "").append(((Label) table.getChildren().get(i + c)).getText());
            rows.add(row.toString());
        }
        return rows;
    }

    /** Les boutons et les choix, pour les vérifications. */
    Button startButton() { return startButton; }

    Button backButton() { return backButton; }

    RadioButton noneChoice() { return none; }
}
