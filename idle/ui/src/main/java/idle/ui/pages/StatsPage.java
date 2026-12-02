package idle.ui.pages;

import idle.core.Game;
import idle.core.Multipliers;
import idle.core.state.GameStats;
import idle.core.state.StatsHistory;
import idle.core.bigbang.BangChallenge;
import idle.core.collider.ColliderAchievement;
import idle.core.collider.Quark;
import idle.core.darkmatter.Challenge;
import idle.core.math.BigNum;
import idle.ui.Seen;
import idle.ui.common.ElementText;
import idle.ui.common.Format;
import idle.ui.common.Labels;
import idle.ui.common.SubTabs;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.TextAlignment;

/**
 * Contenu de l'onglet « Statistiques » : tout ce que le jeu compte, rangé en sous-pages, une par ressource. Chaque
 * sous-page n'apparaît qu'avec la ressource dont elle parle :
 * <ul>
 * <li>« Général » : toujours là ;</li>
 * <li>« Achats » : dès le premier générateur ;</li>
 * <li>« Particules » : dès le premier générateur ;</li>
 * <li>« Atomes » : dès la première fusion ;</li>
 * <li>« Automatisation » : dès qu'un automatisme est débloqué ;</li>
 * <li>« Tableau périodique » : dès que le tableau est ouvert ;</li>
 * <li>« Matière noire » : dès la première explosion ;</li>
 * <li>« Big Bang » : dès le premier Big Bang ;</li>
 * <li>« Collisionneur » : dès la première explosion, avec lui ;</li>
 * <li>« Records » : toujours là, acte par acte.</li>
 * </ul> Le journal des annonces, longtemps la dernière sous-page, est passé dans l'onglet Profil (version 0.147, {@link
 * ProfilePage}). Une sous-page débloquée le reste, même si une explosion fait disparaître la ressource. À l'intérieur
 * d'une sous-page, certaines lignes n'apparaissent elles aussi qu'en avançant : le multiplicateur des éléments n'a pas
 * de sens avant le tableau périodique.
 *
 * <p>Chaque sous-page commence par ses courbes : un menu déroulant propose toutes les statistiques de la sous-page qui
 * évoluent avec le temps, et le graphique ({@link ChartPane}) trace celle qui est choisie. Les courbes viennent de
 * l'historique que tient le jeu ({@link StatsHistory}), qui relève une valeur par statistique suivie. Une courbe n'est
 * proposée qu'une fois sa statistique apparue dans la partie. Après la première explosion, deux boutons choisissent la
 * période : tout le jeu, ou la partie en cours.
 *
 * <p>Les succès ont leur propre onglet ({@link AchievementsPage}) ; seule leur courbe est ici, dans la vue d'ensemble
 * de « Général ».
 *
 * <p>Sous les courbes, les valeurs du moment, une ligne chacune. Une ligne dont la statistique a une courbe se clique :
 * le menu passe à cette courbe. Ce qui ne se trace pas reste en lignes seulement : les records, les réglages, le détail
 * par famille.
 *
 * <p>Rien n'est calculé ici : les compteurs viennent de {@link GameStats}, les valeurs du moment de {@link Game}. Seule
 * la sous-page affichée est mise à jour.
 *
 * <p>Le code est rangé en parties : une chaîne de classes abstraites, une par thème, dont celle-ci est le bout ; le
 * reste du programme ne voit que {@code StatsPage}. De la base au bout : {@link StatsPageBase}, {@link StatsPageLines}.
 * Quand une partie a besoin d'une méthode définie plus loin dans la chaîne, elle la déclare abstraite en tête, sous «
 * Ce que fournissent les parties suivantes ».
 */
public final class StatsPage extends StatsPageLines {
    public StatsPage(Game game, idle.core.history.PurchaseHistory purchaseHistory, idle.core.history.Pace pace) {
        super(game, purchaseHistory, pace);
    }

    // ------------------------------------------------------------------
    // Construction et affichage
    // ------------------------------------------------------------------

    /** Le collisionneur : son énergie, ses croisements et ses collisions, ses quarks, ses générateurs. */
    void collider() {
        page("Collisionneur", "#6fe3ff", game::isColliderUnlocked, "à la première explosion");
        curves();
        colliderEnergy();
        log("Énergie par seconde", "ce que produisent les faisceaux croisés", ChartPane.GREEN, StatsHistory.Stat.COLLIDER_ENERGY_RATE, () -> true);
        log("Énergie en réserve", "ce que les achats n'ont pas encore dépensé", ChartPane.TEAL, StatsHistory.Stat.COLLIDER_ENERGY, () -> true);
        count("Collisions", "depuis le début", ChartPane.ORANGE, StatsHistory.Stat.COLLISIONS, game::isCollisionsUnlocked);
        count("Quarks en réserve", "toutes saveurs ensemble", ChartPane.MAGENTA, StatsHistory.Stat.QUARKS, game::isCollisionsUnlocked);
        section("Énergie");
        charted("Énergie en réserve", row("Énergie possédée", () -> Format.big(BigNum.of(game.colliderEnergy()))));
        charted("Énergie par seconde", row("Production", () -> Format.big(BigNum.of(game.colliderEnergyPerSecond())) + " par seconde"));
        charted("Énergie produite au collisionneur", row("Produite depuis le début", () -> Format.big(BigNum.of(game.colliderEnergyProduced()))));
        section("Croisements et collisions");
        row("Croisements", () -> Format.whole(game.state().colliderCrossings()));
        row("Un croisement toutes les", () -> ElementText.number(game.colliderPeriod()) + " s");
        row("Chance de collision", () -> ElementText.percent(game.collisionChance()), game::isCollisionsUnlocked);
        charted("Collisions", row("Collisions", () -> Format.whole(game.state().collisionRuns()), game::isCollisionsUnlocked));
        row("Captés à la main de suite", () -> Format.whole(game.catchStreak()), () -> game.catchStreak() > 0);
        section("Quarks");
        for (Quark quark : Quark.values()) {
            row(quark.symbol() + "  " + quark.label(), () -> Format.whole(game.quarks(quark)), () -> game.isQuarkOpen(quark) || game.quarks(quark) > 0);
        }
        charted("Quarks en réserve", row("Tous les quarks", () -> Format.whole(game.totalQuarks()), game::isCollisionsUnlocked));
        row("Quark top en attente", () -> "encore " + Format.wait(game.topLeft()), game::hasTop);
        row("Surchauffe", () -> "particules ×" + (int) Game.OVERHEAT_FACTOR + ", encore " + Format.wait(game.overheatLeft()), () -> game.overheatLeft() > 0);
        section("Générateurs et succès");
        row("Générateurs achetés", () -> Format.whole(game.colliderGeneratorsBoughtTotal()));
        row("Succès du collisionneur", () -> game.colliderAchievements() + " / " + ColliderAchievement.values().length);
        // Ce que le collisionneur, les hadrons et le vide font au reste du jeu.
        section("Ce qu'ils font au reste du jeu");
        row("Le collisionneur", () -> impacts(game, Multipliers.Aspect.COLLIDER, Multipliers.Quantity.COLLIDER_ENERGY));
        row("Les hadrons", () -> impacts(game, Multipliers.Aspect.HADRONS), game::isHadronsUnlocked);
        row("Le vide raccourcit", () -> idle.ui.vacuum.VoidPage.actThreeCuts(game), game::isVoidUnlocked);
        row("Le vide prend", () -> voidCosts(game), game::isVoidUnlocked);
        row("Le vide a payé", () -> bubblesPaid(game), () -> game.state().voidAccumulated() > 0);
    }

    /**
     * « particules par seconde ×3,2e4 (18 %) ; atomes par fusion ×12 (4 %) » : ce qu'un aspect multiplie hors de ses
     * propres grandeurs, et sa part des ordres de grandeur de chacune ; « rien encore » sinon.
     */
    static String impacts(Game game, Multipliers.Aspect aspect, Multipliers.Quantity... own) {
        List<String> parts = new ArrayList<>();
        for (Multipliers.Impact impact : Multipliers.impactsOf(game, aspect, own)) {
            String label = impact.quantity().label();
            parts.add(Character.toLowerCase(label.charAt(0)) + label.substring(1) + " " + Format.multiplier(BigNum.pow10(impact.log10()))
                    + (impact.share() > 0 ? " (" + Math.round(impact.share() * 100) + " %)" : ""));
        }
        return parts.isEmpty() ? "rien encore" : String.join(" ; ", parts);
    }

    /** « 12 % de l'énergie du collisionneur, 3 % de l'espace » : ce que les paires du vide prennent en ce moment. */
    static String voidCosts(Game game) {
        return percent(game.voidColliderShare()) + " de l'énergie du collisionneur, " + percent(game.voidSpaceShare()) + " de l'espace";
    }

    /** « 6 bulles, 41 000 énergie du vide gardée des univers formés » : ce que le vide a rapporté à l'arbre. */
    static String bubblesPaid(Game game) {
        int bought = 0;
        for (Game.TreeBubble bubble : Game.TreeBubble.values()) bought += game.state().treeBubbleLevel(bubble.ordinal());
        return bought + (bought > 1 ? " niveaux de bulles" : " niveau de bulle") + ", sur "
                + Format.count(BigNum.of(game.state().voidAccumulated())) + " d'énergie du vide gardée des univers formés";
    }

    /** « 12 % », « 0,4 % » : une part, en pour cent. */
    private static String percent(double share) {
        double value = share * 100;
        return (value >= 10 || value == 0 ? String.valueOf(Math.round(value))
                : String.format(java.util.Locale.ROOT, "%.1f", value)) + " %";
    }

    /** Le détail des multiplicateurs : ce qui fait grandir chaque grandeur, aspect par aspect. */
    void multipliers() {
        page("Multiplicateurs", "#ffd27f", game::isStarted, "en créant le premier générateur");
        Label intro = new Label("D'où vient chaque grandeur : la part de chaque aspect du jeu dans ses ordres de grandeur, "
                + "comme le détail des multiplicateurs d'Antimatter Dimensions.");
        intro.setStyle(NAME_STYLE);
        intro.setWrapText(true);
        intro.setMaxWidth(MAX_WIDTH);
        building.content.getChildren().add(intro);
        multiplierPane = new MultiplierPane(game);
        building.content.getChildren().add(multiplierPane);
        building.updaters.add(multiplierPane::refresh);
        multiplierPage = building;
    }

    /**
     * Vos achats : la prochaine étape et le temps qu'elle demande, ce qui a fait gagner le plus de temps,
     * et les derniers achats avec leur prix, leur poids et le temps gagné ({@link PurchasesPane}).
     */
    void purchases() {
        page("Achats", "#9fd0ff", game::isStarted, "en créant le premier générateur");
        Label intro = new Label("Vos achats de la session, notés comme le bot analyste les note : ce qu'ils ont coûté, ce qu'ils "
                + "multiplient, et le temps qu'ils font gagner vers la prochaine étape (une estimation haute, au rythme des dix "
                + "dernières minutes). Leur valeur durable dit jusqu'où ils tiennent et ce qu'ils font gagner sur toute leur durée "
                + "de vie, estimée par la dernière partie du même genre. Ceux des automatismes n'y sont pas.");
        intro.setStyle(NAME_STYLE);
        intro.setWrapText(true);
        intro.setMaxWidth(MAX_WIDTH);
        building.content.getChildren().add(intro);
        purchasesPane = new PurchasesPane(game, purchaseHistory, pace);
        building.content.getChildren().add(purchasesPane);
        building.updaters.add(purchasesPane::refresh);
    }

    /**
     * La chronologie : la durée de chaque univers formé et de ses phases, le temps de chaque dimension,
     * les paliers de la graine et le défi final ({@link TimelinePane}).
     */
    void timeline() {
        page("Chronologie", "#ffd27f", () -> game.universes() > 0, "au premier univers formé");
        Label intro = new Label("La courbe de votre partie : combien de temps chaque univers a pris, phase par phase, à la même "
                + "échelle ; puis quand chaque dimension s'est ouverte, combien de temps vous l'avez jouée, son seuil et son palier "
                + "final, et sa part de la partie. Ce journal commence à la version 0.168.");
        intro.setStyle(NAME_STYLE);
        intro.setWrapText(true);
        intro.setMaxWidth(MAX_WIDTH);
        building.content.getChildren().add(intro);
        timelinePane = new TimelinePane(game);
        building.content.getChildren().add(timelinePane);
        building.updaters.add(timelinePane::refresh);
    }

    /** Les lignes de la chronologie au dernier dessin : pour les vérifications. */
    public List<String> timelineLines() { return timelinePane.shown(); }

    /** Le skin de la frise des univers en place, ou {@code null} : pour les vérifications. */
    public idle.core.universe.Skin timelineSkin() { return timelinePane.skin(); }

    /** Le nombre de nœuds dans les lignes des univers de la frise : pour les vérifications. */
    public int timelineUniverseNodes() { return timelinePane.universeNodes(); }

    // Sans valeur de départ : ils sont posés pendant la construction de la page, appelée par le constructeur de la base.
    private TimelinePane timelinePane;
    private PurchasesPane purchasesPane;
    private MultiplierPane multiplierPane;
    private SubPage multiplierPage;

    /** Ouvre la sous-page des multiplicateurs : pour les vérifications. */
    public void openMultipliers() {
        select(multiplierPage);
        refresh();
    }

    /** Les lignes du détail affiché, « aspect | valeur | part » : pour les vérifications. */
    public List<String> multiplierLines() { return multiplierPane.shownLines(); }

    /** Choisit la grandeur détaillée : pour les vérifications. */
    public void chooseMultiplier(idle.core.Multipliers.Quantity quantity) { multiplierPane.choose(quantity); }

    /** Nombre de lignes du détail, facteurs dépliés compris : pour les vérifications. */
    public int multiplierLineCount() { return multiplierPane.lineCount(); }

    /**
     * Les records, acte par acte. Les temps des étapes traversent la remise à zéro
     * du jeu ; les autres valent depuis le début de la partie.
     */
    void records() {
        page("Records", "#ffd27f", () -> true, "");
        Label note = new Label("Les temps des étapes sont les meilleurs de toutes les parties dans l'univers en cours : chaque "
                + "univers a les siens, et la remise à zéro les garde. Les autres records valent depuis le début de la partie.");
        note.setStyle(NAME_STYLE);
        note.setWrapText(true);
        note.setMaxWidth(MAX_WIDTH);
        building.content.getChildren().add(note);
        // Version 0.335 : les records des étapes sont ceux de cet univers.
        row("Univers de ces records", () -> String.valueOf(game.universeNumber()), () -> true);
        row("Écart sur la prochaine étape", () -> {
            double gap = game.recordGap();
            return gap <= 0 ? Format.duration(-gap) + " d'avance" : Format.duration(gap) + " de retard";
        }, () -> !Double.isNaN(game.recordGap()));

        // Chaque record a sa ligne dès le début, « pas encore » tant qu'il n'est pas tenu : on voit ce qu'il reste à battre.
        section("Premier acte : particules et atomes");
        stepRecord(GameStats.Step.FIRST_FUSION);
        row("Fusion la plus rapide", () -> time(stats().fastestFusionTime()));
        row("Meilleure production", () -> stats().bestProduction().isZero() ? NOT_YET
                : Format.amount(stats().bestProduction()) + " particules par seconde");
        row("Le plus d'atomes en une fusion", () -> stats().bestAtomsPerFusion().isZero() ? NOT_YET : Format.amount(stats().bestAtomsPerFusion()));

        // Version 0.318 : les actes et les records jamais vus ne se montrent pas, pas même « pas encore ».
        BooleanSupplier explosion = seen(Seen.EXPLOSION);
        section("Deuxième acte : matière noire", explosion);
        stepRecord(GameStats.Step.FIRST_EXPLOSION, explosion);
        row("Explosion la plus rapide", () -> time(stats().fastestExplosionTime()), explosion);
        for (Challenge challenge : game.challenges()) {
            row("Défi « " + challenge.name() + " »", () -> time(game.state().challengeTimes().getOrDefault(challenge.id(), 0.0)), explosion);
        }

        BooleanSupplier bang = seen(Seen.BIG_BANG);
        section("Troisième acte : Big Bang", bang);
        for (GameStats.Step step : GameStats.Step.values()) {
            if (step.ordinal() < GameStats.Step.FIRST_BIG_BANG.ordinal()) continue;
            stepRecord(step, step.ordinal() > GameStats.Step.GALAXY.ordinal() ? seen(Seen.GALAXY) : bang);
        }
        row("Big Bang le plus rapide", () -> time(stats().fastestBigBangTime()), bang);
        row("La plus grosse création de molécules", () -> stats().biggestCreation() > 0 ? Format.whole(stats().biggestCreation()) : NOT_YET, bang);
        for (BangChallenge challenge : game.bangChallenges()) {
            row("Défi « " + challenge.label() + " »", () -> time(game.state().bangChallengeTimes().getOrDefault(challenge.name(), 0.0)), bang);
        }

        BooleanSupplier collider = seen(Seen.COLLIDER);
        section("Collisionneur", collider);
        row("Énergie produite", () -> game.colliderEnergyProduced() > 0 ? Format.big(BigNum.of(game.colliderEnergyProduced())) : NOT_YET, collider);
        row("Collisions", () -> game.state().collisionRuns() > 0 ? Format.whole(game.state().collisionRuns()) : NOT_YET, collider);
        row("Succès du collisionneur", () -> game.colliderAchievements() + " / " + ColliderAchievement.values().length, collider);
    }

    /** Vrai quand le joueur a vu cette étape, maintenant ou une fois. */
    private BooleanSupplier seen(Seen step) { return () -> seen.has(step, game); }

    /** Le souvenir de ce que le joueur a vu, gardé dans les réglages. */
    public void setSeen(Seen.Memory memory) { this.seen = memory; }

    /** Un titre de section qui ne se montre qu'à cette condition. */
    void section(String title, BooleanSupplier visible) {
        section(title);
        Node header = building.content.getChildren().get(building.content.getChildren().size() - 1);
        gatedSections.put(header, visible);
    }

    /** Ce qu'affiche un record pas encore tenu. */
    private static final String NOT_YET = "pas encore";

    /** Une durée record, ou « pas encore » (0 : jamais fait). */
    private static String time(double seconds) { return seconds > 0 ? Format.duration(seconds) : NOT_YET; }

    /** Le record d'une étape, toutes parties confondues, ou « pas encore ». */
    private void stepRecord(GameStats.Step step) { stepRecord(step, () -> true); }

    private void stepRecord(GameStats.Step step, BooleanSupplier visible) {
        row(step.label(), () -> Double.isNaN(game.recordOf(step)) ? NOT_YET : Format.duration(game.recordOf(step)), visible);
    }

    void page(String name, String color, BooleanSupplier unlocked, String howToUnlock) {
        SubPage page = new SubPage(name, color, unlocked, howToUnlock);
        page.content.setAlignment(Pos.TOP_CENTER);
        page.content.setPadding(new Insets(8, 0, 12, 0));
        Labels.transparent(page.scroll);
        page.tab.setOnAction(event -> {
            select(page);
            refresh();
        });
        pages.add(page);
        subTabs.getChildren().add(page.tab);
        stack.getChildren().add(page.scroll);
        building = page;
    }

    void section(String title) {
        Label header = new Label(title);
        header.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-padding: 12 0 2 0; -fx-text-fill: " + building.color + ";");
        header.setMaxWidth(MAX_WIDTH);
        building.content.getChildren().add(header);
    }

    /**
     * Ouvre la section des courbes de la sous-page en construction : le menu déroulant, puis la
     * place du graphique choisi. Les courbes s'y ajoutent ensuite avec {@link #curve}, {@link #log}
     * et {@link #count}, dans l'ordre où le menu les proposera ; la première est celle affichée d'abord.
     */
    void curves() {
        section("Évolution");
        SubPage page = building;
        // Le menu prend les couleurs du jeu : un fond sombre, et la couleur de la sous-page pour le choix en cours.
        page.choice.setStyle("-fx-font-size: 13px; -fx-base: #16202e; -fx-background: #16202e;"
                + " -fx-control-inner-background: #121821; -fx-control-inner-background-alt: #121821;"
                + " -fx-accent: " + page.color + "; -fx-focus-color: " + page.color + "; -fx-faint-focus-color: transparent;"
                + " -fx-selection-bar: " + page.color + "; -fx-selection-bar-non-focused: " + page.color + ";");
        page.choice.setPrefWidth(360);
        page.choice.setMaxWidth(MAX_WIDTH);
        page.choice.setVisibleRowCount(14);
        page.choice.setConverter(idle.ui.common.LangScene.converter());
        page.choice.setFocusTraversable(false);    // les flèches du clavier ne doivent pas changer de courbe par accident
        page.choice.setOnAction(event -> {
            if (updating) return;
            show(page, page.choice.getValue());
        });
        Label label = new Label("Courbe");
        label.setStyle(NAME_STYLE);
        page.chooser.getChildren().add(label);
        page.chooser.getChildren().add(page.choice);
        page.chooser.setAlignment(Pos.CENTER);
        page.holder.setMaxWidth(MAX_WIDTH);
        page.content.getChildren().add(page.chooser);
        page.content.getChildren().add(page.holder);
    }

    /** Affiche la courbe de ce nom sur une sous-page, si elle en a une ; le haut de la page, où elle est, revient à l'écran. */
    private void show(SubPage page, String name) {
        for (Graph graph : page.graphs) {
            if (!graph.name.equals(name)) continue;
            page.shown = graph;
            page.scroll.setVvalue(0);
            refresh();
            return;
        }
    }

    /**
     * Ajoute une courbe qui suit le temps : ses séries sont lues dans l'historique de la période choisie.
     *
     * @param name      son nom dans le menu déroulant
     * @param available vrai quand elle a quelque chose à montrer ; avant, le menu ne la propose pas
     * @param maker     comment construire son graphique, le jour où elle est choisie
     * @param lines     une ou deux séries, lues dans chaque relevé
     */
    void curve(String name, BooleanSupplier available, Supplier<ChartPane> maker, Line... lines) {
        building.graphs.add(new Graph(name, available, maker, () -> {
            List<StatsHistory.Sample> samples = samples();
            List<ChartPane.Series> series = new ArrayList<>();
            for (Line line : lines) {
                double[] x = new double[samples.size()];
                double[] y = new double[samples.size()];
                for (int i = 0; i < x.length; i++) {
                    x[i] = samples.get(i).time();
                    y[i] = line.value().applyAsDouble(samples.get(i));
                }
                series.add(new ChartPane.Series(line.name(), line.color(), x, y));
            }
            return series;
        }, true));
    }

    /** Une courbe en échelle logarithmique, pour une quantité que l'historique note en puissance de dix. */
    void log(String name, String unit, String color, StatsHistory.Stat stat, BooleanSupplier available) {
        curve(name, available,
                () -> new ChartPane(name, (unit.isEmpty() ? "" : unit + " · ") + "échelle logarithmique",
                        true, Format::clock, StatsPage::power, true, Double.NaN, Double.NaN),
                new Line(name, color, sample -> sample.value(stat)));
    }

    /** Une courbe pour un compteur : des entiers, à partir de zéro. */
    void count(String name, String unit, String color, StatsHistory.Stat stat, BooleanSupplier available) {
        curve(name, available,
                () -> new ChartPane(name, unit, true, Format::clock, value -> Format.whole(Math.round(value)),
                        true, 0, Double.NaN),
                new Line(name, color, sample -> sample.value(stat)));
    }

    Row row(String name, Supplier<String> text) { return row(name, text, () -> true); }

    Row row(String name, Supplier<String> text, BooleanSupplier visible) {
        Label label = new Label(name);
        label.setStyle(NAME_STYLE);
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        Label value = new Label();
        value.setStyle(VALUE_STYLE);
        value.setWrapText(true);
        value.setTextAlignment(TextAlignment.RIGHT);
        HBox box = new HBox(12, label, value);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setStyle(ROW_STYLE);
        box.setMaxWidth(MAX_WIDTH);
        Row row = new Row(name, box, value, text, visible);
        building.rows.add(row);
        building.content.getChildren().add(box);
        return row;
    }

    /**
     * Relie une ligne à la courbe de sa statistique : un clic sur la ligne choisit cette courbe
     * dans le menu. La ligne s'éclaire sous la souris pour le faire savoir.
     */
    void charted(String graph, Row row) {
        SubPage page = building;
        Node box = row.box();
        box.setStyle(ROW_STYLE + " -fx-cursor: hand;");
        box.setOnMouseEntered(event -> box.setStyle(ROW_HOVER_STYLE));
        box.setOnMouseExited(event -> box.setStyle(ROW_STYLE + " -fx-cursor: hand;"));
        box.setOnMouseClicked(event -> show(page, graph));
        Tooltip.install(box, new Tooltip(idle.ui.common.Lang.tr("Voir la courbe : " + graph)));
    }

    /** Les noms des sous-pages débloquées, dans l'ordre des onglets : pour les vérifications. */
    public List<String> openSubPages() {
        List<String> names = new ArrayList<>();
        for (SubPage page : pages) if (page.unlocked.getAsBoolean()) names.add(page.name);
        return names;
    }

    /** Ouvre la sous-page de ce nom et la met à jour ; faux si elle n'existe pas ou n'est pas débloquée : pour les vérifications. */
    public boolean openSubPage(String name) {
        for (SubPage page : pages) {
            if (!page.name.equals(name) || !page.unlocked.getAsBoolean()) continue;
            select(page);
            refresh();
            return true;
        }
        return false;
    }

    /** Les lignes visibles de la sous-page à l'écran, « nom : valeur » : pour les vérifications. */
    public List<String> shownRows() {
        List<String> lines = new ArrayList<>();
        for (Row row : selected.rows) if (row.box().isVisible()) lines.add(row.name() + " : " + row.value().getText());
        return lines;
    }

    /** Les courbes que le menu de la sous-page à l'écran propose : pour les vérifications. */
    public List<String> offeredGraphs() { return List.copyOf(selected.offered); }

    /** Passe à la sous-page ouverte suivante ou précédente, en boucle. */
    public void step(int direction) {
        int index = pages.indexOf(selected);
        for (int tries = 0; tries < pages.size(); tries++) {
            index = Math.floorMod(index + direction, pages.size());
            if (pages.get(index).unlocked.getAsBoolean()) {
                select(pages.get(index));
                refresh();
                return;
            }
        }
    }

    void select(SubPage page) {
        selected = page;
        for (SubPage each : pages) {
            each.scroll.setVisible(each == page);
            each.tab.setStyle(SubTabs.style(SubTabs.NARROW_STYLE, each == page, each.color));
        }
    }

    private static String rangeStyle(boolean chosen) {
        return "-fx-font-size: 12px; -fx-padding: 4 12; -fx-cursor: hand; -fx-background-radius: 12; -fx-border-radius: 12;"
                + (chosen ? " -fx-text-fill: #0b0e14; -fx-background-color: " + STATS_COLOR + "; -fx-border-color: " + STATS_COLOR + ";"
                : " -fx-text-fill: #b9c7d6; -fx-background-color: #16202e; -fx-border-color: #3a4a5e;");
    }

    /**
     * Met à jour le menu déroulant d'une sous-page et trace la courbe choisie. Le menu ne propose
     * que les courbes dont la statistique existe déjà ; si celle qui était affichée disparaît
     * (après une remise à zéro), la première disponible la remplace.
     */
    private void refreshCurves(SubPage page) {
        List<String> names = new ArrayList<>();
        Graph first = null;
        boolean keep = false;
        for (Graph graph : page.graphs) {
            if (!graph.available.getAsBoolean()) continue;
            names.add(graph.name);
            if (first == null) first = graph;
            keep |= graph == page.shown;
        }
        if (!keep) page.shown = first;
        boolean any = page.shown != null;
        page.chooser.setVisible(any);
        page.chooser.setManaged(any);
        page.holder.setVisible(any);
        page.holder.setManaged(any);
        if (!any) return;

        // Remplir le menu ou y reporter le choix déclenche son action : ce n'est pas le joueur qui choisit.
        updating = true;
        if (!names.equals(page.offered)) {
            page.offered = names;
            page.choice.getItems().setAll(names);
        }
        if (!Objects.equals(page.choice.getValue(), page.shown.name)) page.choice.setValue(page.shown.name);
        updating = false;

        Graph graph = page.shown;
        if (graph.pane == null) graph.pane = graph.maker.get();
        if (page.holder.getChildren().size() != 1 || page.holder.getChildren().get(0) != graph.pane) {
            page.holder.getChildren().clear();
            page.holder.getChildren().add(graph.pane);
        }
        graph.pane.show(graph.series.get());
    }

    /** Affiche les sous-pages débloquées et met à jour la courbe et les lignes de celle qui est à l'écran. */
    public void refresh() {
        current = game.stats();   // relève au passage le record de production
        // Les skins des graphiques et de la frise, communs à tous, pris au prochain dessin.
        ChartPane.setSkins(game.chosenSkin(idle.core.universe.SkinVisual.CHART), game.chosenSkin(idle.core.universe.SkinVisual.CHART_PALETTE));
        timelinePane.setSkin(game.chosenSkin(idle.core.universe.SkinVisual.TIMELINE));
        SubPage nextLocked = null;
        for (SubPage page : pages) {
            boolean unlocked = page.unlocked.getAsBoolean();
            page.tab.setVisible(unlocked);
            page.tab.setManaged(unlocked);
            if (!unlocked && nextLocked == null) nextLocked = page;
        }
        // Une remise à zéro peut refermer la sous-page affichée.
        if (!selected.unlocked.getAsBoolean()) select(pages.get(0));

        refreshCurves(selected);
        // Le choix de la période n'a de sens qu'après une explosion, et pour une courbe qui suit le temps.
        boolean range = exploded() && selected.shown != null && selected.shown.timeline;
        rangeRow.setVisible(range);
        rangeRow.setManaged(range);
        wholeButton.setStyle(rangeStyle(!runOnly));
        runButton.setStyle(rangeStyle(runOnly));

        for (Row row : selected.rows) {
            boolean visible = row.visible().getAsBoolean();
            row.box().setVisible(visible);
            row.box().setManaged(visible);
            if (visible) row.value().setText(idle.ui.common.Lang.tr(row.text().get()));
        }
        for (Runnable updater : selected.updaters) updater.run();

        gatedSections.forEach((header, visible) -> {
            boolean shown = visible.getAsBoolean();
            header.setVisible(shown);
            header.setManaged(shown);
        });
        boolean more = nextLocked != null;
        nextLabel.setVisible(more);
        nextLabel.setManaged(more);
        if (more) {
            // Version 0.318 : la prochaine sous-page n'est nommée que si elle ne dévoile rien de jamais vu.
            Seen step = switch (nextLocked.name) {
                case "Matière noire" -> Seen.EXPLOSION;
                case "Collisionneur" -> Seen.COLLIDER;
                case "Big Bang" -> Seen.BIG_BANG;
                case "Univers", "Chronologie" -> Seen.UNIVERSE;
                default -> null;
            };
            nextLabel.setText(idle.ui.common.Lang.tr("D'autres statistiques apparaîtront avec votre avancée."
                    + (step != null && !seen.has(step, game) ? ""
                    : " Prochaines : « " + nextLocked.name + " », " + nextLocked.howToUnlock + ".")));
        }
    }
}
