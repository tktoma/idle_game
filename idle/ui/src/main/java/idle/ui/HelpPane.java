package idle.ui;

import idle.core.Absence;
import idle.core.Game;
import idle.core.collider.GluonMilestone;
import idle.core.collider.Hadron;
import idle.core.universe.DimensionAutomation;
import idle.core.universe.Skin;
import idle.core.elements.PeriodicTable;
import idle.core.math.BigNum;
import idle.core.molecules.Molecule;
import idle.core.probes.ProbeTrip;
import idle.core.profile.Title;
import idle.ui.common.Card;
import idle.ui.common.Detail;
import idle.ui.common.ElementText;
import idle.ui.common.Format;
import idle.ui.common.Labels;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

/**
 * L'aide « Comment jouer », par-dessus la fenêtre : un paragraphe par étape du jeu, puis la liste des raccourcis avec
 * leurs touches du moment.
 *
 * <p>Seules les étapes que le joueur a atteintes sont expliquées : la suite se découvre en jouant, et l'aide grandit
 * avec la partie. Les nombres cités viennent des règles ({@link Game}) quand elles les exposent ; les autres (en
 * lettres : « dix minutes », « trois secondes », « cinquième Big Bang »…) sont recopiés et à relire si la règle change.
 *
 * <p>Version 0.324 : un champ cherche dans l'aide (sans tenir compte des majuscules ni des accents) et ne garde que
 * les paragraphes qui répondent, réduits à leurs phrases trouvées ; un petit glossaire ({@link Glossary}) suit, lui
 * aussi limité à ce que la partie a montré.
 *
 * <p>Elle s'ouvre et se ferme par son raccourci ({@link Shortcuts.Action#HELP}), par le bouton « Aide » sous les
 * onglets, et se ferme aussi par Échap ou son bouton.
 */
final class HelpPane extends Overlay {
    private static final String TITLE_STYLE = "-fx-font-size: 15px; -fx-font-weight: bold; -fx-padding: 10 0 0 0; -fx-text-fill: #d6dde6;";
    private static final String TEXT_STYLE = "-fx-font-size: 13px; -fx-text-fill: #b7c4d2;";
    private static final String BUTTON_STYLE = buttonStyle("8 18", "#d6dde6");

    /**
     * Un paragraphe de l'aide.
     *
     * @param title son titre
     * @param text  ce qu'il explique
     */
    record Section(String title, String text) {
    }

    private final Game game;
    private final Settings settings;
    private final VBox content = new VBox(6);
    private final Button close = new Button("Fermer");
    /** Version 0.324 : la recherche, et ce qu'elle a trouvé. */
    private final TextField search = new TextField();
    private final Label found = new Label();
    /** Les paragraphes écrits à l'ouverture, filtrés à chaque lettre tapée. */
    private List<Section> written = List.of();
    private List<Glossary.Entry> terms = List.of();
    private boolean open = false;

    HelpPane(Game game, Settings settings) {
        super(VEIL);
        this.game = game;
        this.settings = settings;
        Label title = new Label("Comment jouer");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #e8f4ff;");
        close.setStyle(BUTTON_STYLE);
        close.setFocusTraversable(false);
        close.setOnAction(event -> close());
        content.setAlignment(Pos.TOP_LEFT);
        search.setPromptText("Rechercher dans l'aide et le glossaire");
        search.setStyle("-fx-font-size: 13px;");
        search.setMaxWidth(420);
        search.textProperty().addListener((property, before, now) -> render());
        // Le clavier est dans le champ : Échap l'efface d'abord, puis ferme l'aide.
        search.setOnKeyPressed(event -> {
            if (event.getCode() != KeyCode.ESCAPE) return;
            if (search.getText().isEmpty()) close();
            else search.clear();
            event.consume();
        });
        found.setStyle(Labels.NOTE_STYLE);
        found.setManaged(false);
        ScrollPane scroll = new ScrollPane(content);
        Labels.transparent(scroll);
        VBox card = new VBox(10, title, search, found, scroll, close);
        card.setAlignment(Pos.TOP_CENTER);
        card.setStyle(cardStyle("#3a4a5e", false, "20 26"));
        card.setMaxWidth(640);
        mount(card);
    }

    /** Vrai tant que l'aide est affichée. */
    boolean isOpen() { return open; }

    /** Ouvre l'aide si elle est fermée, la ferme sinon. */
    void toggle() {
        if (open) close();
        else open();
    }

    /** Ouvre l'aide, écrite pour la partie telle qu'elle est en ce moment. */
    void open() {
        open = true;
        written = sections(game, settings);
        terms = Glossary.shown(game);
        render();
    }

    /**
     * Version 0.324 : écrit les paragraphes qui répondent à la recherche (tous sans recherche), réduits à leurs
     * phrases trouvées, puis les mots du glossaire qui répondent.
     */
    private void render() {
        if (!open) return;
        content.getChildren().clear();
        List<String> words = HelpSearch.words(search.getText());
        int paragraphs = 0;
        for (Section section : written) {
            if (!HelpSearch.matches(section.title() + " " + section.text(), words)) continue;
            paragraphs++;
            add(section.title(), HelpSearch.excerpt(section.text(), words));
        }
        List<String> lines = new ArrayList<>();
        for (Glossary.Entry entry : terms) {
            String line = entry.term() + " : " + entry.definition();
            if (HelpSearch.matches(line, words)) lines.add(line);
        }
        if (!lines.isEmpty()) add("Glossaire", String.join("\n", lines));
        String summary = words.isEmpty() ? "" : paragraphs + lines.size() == 0 ? "Rien ne répond à « " + search.getText().strip() + " »."
                : paragraphs + (paragraphs > 1 ? " paragraphes" : " paragraphe") + ", " + lines.size()
                        + (lines.size() > 1 ? " mots du glossaire" : " mot du glossaire");
        found.setText(idle.ui.common.Lang.tr(summary));
        found.setManaged(!summary.isEmpty());
        found.setVisible(!summary.isEmpty());
        reveal();
    }

    /** Un titre et son texte, l'un sous l'autre. */
    private void add(String heading, String body) {
        Label title = new Label(heading);
        title.setStyle(TITLE_STYLE);
        Label text = new Label(body);
        text.setStyle(TEXT_STYLE);
        text.setWrapText(true);
        content.getChildren().add(title);
        content.getChildren().add(text);
    }

    /** La recherche, pour les vérifications. */
    TextField search() { return search; }

    /** Le texte de l'aide tel qu'affiché, titres compris, pour les vérifications. */
    String shownText() {
        StringBuilder text = new StringBuilder();
        for (javafx.scene.Node node : content.getChildren()) if (node instanceof Label label) text.append(label.getText()).append('\n');
        return text.toString();
    }

    void close() {
        open = false;
        // La recherche repart vide à la prochaine ouverture.
        search.clear();
        setVisible(false);
    }

    /** Les paragraphes de l'aide pour cette partie : ceux des étapes atteintes, puis ce qui vaut toujours. */
    static List<Section> sections(Game game, Settings settings) {
        List<Section> sections = new ArrayList<>();
        int generators = game.generatorsPerAtom();
        sections.add(new Section("Particules", "Un générateur crée des particules. Elles paient trois améliorations : la "
                + "vitesse de création, le couplage (chaque générateur renforce les autres) et un générateur de plus. "
                + "Réunis, les " + generators + " générateurs fusionnent en atomes : il n'en reste qu'un, et les "
                + "particules repartent de zéro. Fusionner à la main regroupe les générateurs avant de donner les atomes ; "
                + "une fusion demandée pendant ce regroupement se fait tout de suite. Chaque générateur montre son palier de vitesse : quatorze, de la vitesse de "
                + "base à 10 par seconde, puis 100, 10⁴, 10⁸… (la vitesse élevée au carré) jusqu'à 10⁴⁰⁹⁶, la vitesse de la fin "
                + "du premier univers. Le noyau passe du presque blanc au noir et garde un rond par palier franchi ; le trait "
                + "s'épaissit, l'allure repart de zéro, et le son de chaque particule récupérée descend d'une note."
                // Version 0.323 : la quantité « palier ».
                + " La rangée Quantité achète un niveau, dix, tout ce qui est à portée, ou « palier » : d'un coup, tous "
                + "les niveaux jusqu'au prochain palier de vitesse (tous les 25), au groupe complet de générateurs suivant, "
                + "ou à la dizaine pour les autres améliorations, rien tant que tout n'est pas payable."
                // Le fond des particules et la fusion des générateurs : des skins, par les particules créées et les fusions.
                + (game.isSkinsUnlocked() ? " Le fond de poussières derrière les générateurs a ses skins, choisis dans l'onglet Skins, un "
                        + "par palier de particules créées (neige à un million, puis pluie, pollen, lucioles, bulles, poussière d'or, cendres, "
                        + "mille fois plus chacun), et Silence, libre, qui le laisse vide ; le glissement des générateurs qui fusionnent a les "
                        + "siens : Tourbillon à 100 fusions, Aspiration à 1 000, Éclat avec le skin Éclair. Les icônes des onglets aussi : "
                        + "trait de craie à 50 atomes créés, pixel art pour une reconstruction en moins d'une minute, constellation à la "
                        + "galaxie formée, emoji avec la bulle du bonsaï de droite, et Figées, libre, qui les arrête." : "")));
        boolean atoms = game.state().totalAtoms().sign() > 0 || game.isDarkMatterUnlocked() || game.isBigBangUnlocked();
        if (atoms) {
            sections.add(new Section("Atomes", "Les atomes paient des améliorations que la fusion ne reprend pas (onglet "
                    + "Atomes)." + (game.isAtomCapLifted() ? "" : " On ne peut en garder que " + Format.count(game.atomCap())
                    + " à la fois : il faut les dépenser pour fusionner de nouveau.") + " À " + Format.count(Game.UNLOCK_TOTAL_ATOMS) + " atomes créés s'ouvrent "
                    + "l'automatisation et le tableau périodique."));
        }
        if (game.isPeriodicTableUnlocked() || game.isDarkMatterUnlocked() || game.isBigBangUnlocked()) {
            sections.add(new Section("Automatisation", "Un automatisme s'achète une fois, en atomes, puis achète ou "
                    + "fusionne à votre place. Il se coupe et se relance d'un clic, et sa cadence s'accélère en atomes. "
                    + "Chaque action achète un seul niveau, un générateur compris"
                    + (game.isDarkMatterUnlocked() || game.isBigBangUnlocked()
                            ? ", ou un lot payé en matière noire, propre à chaque automatisme : ×2 par niveau, jusqu'à 64, pour tout l'univers" : "")
                    + " ; une bulle de l'arbre, plus tard, les fait agir sans délai et tout acheter d'un coup."
                    + (game.isDarkMatterUnlocked() || game.isBigBangUnlocked()
                            ? " Ceux de matière noire ne coûtent rien ; les deux qui achètent suivent le moins cher "
                                    + "d'abord, ou l'ordre que vous leur donnez sous leurs cartes." : "")
                    + (game.isBigBangUnlocked()
                            ? " L'espace et les Big Bangs en apportent d'autres : l'appui, la création, le rassemblement "
                                    + "et la formation automatiques. La création automatique suit la liste de courses, puis la "
                                    + "matière et la variété qui manquent par état, puis les amas que vous lui confiez ; sa "
                                    + "réserve d'espace et ses plafonds par état se règlent dans l'onglet Automatisation." : "")
                    // Où les réglages tiennent, sans rien dire de ce qui vient après le Big Bang.
                    + " Vos réglages (la coupure générale, les ordres d'achat, le seuil de fusion, le verrou de l'appui, la "
                    + "part d'espace laissée libre, les molécules favorites, les automatismes de matière noire allumés, les "
                    + "pauses du collisionneur) tiennent d'une remise à zéro à l'autre (explosion, "
                    + "Big Bang et au-delà) : seul « Recommencer de zéro », dans les réglages, les remet comme au début."
                    // Ce que la coupure générale laisse tourner. Elle arrête aussi les automates du collisionneur.
                    + (game.isColliderUpgradesUnlocked() ? " L'onglet montre aussi les automates du collisionneur, qui se "
                            + "mettent en pause un par un ou tous d'un bouton, et que la coupure générale arrête aussi ; elle "
                            + "laisse son déclencheur automatique" + (game.hasHose() ? " et le tuyau d'arrosage de la graine" : "")
                            + "." : "")));
            sections.add(new Section("Tableau périodique", "Une synthèse coûte des atomes et donne un élément. Chaque "
                    + "élément apporte un bonus, ses exemplaires le renforcent, et une famille réunie forme un ensemble. "
                    + "Quand les " + PeriodicTable.ELEMENTS.size() + " éléments sont découverts, le tableau peut exploser."
                    // La page hors cases : trois skins de plus, à côté de ceux des cases.
                    + (game.isSkinsUnlocked() ? " La page a ses skins hors cases, dans l'onglet Skins : Médailles sur les tuiles des "
                            + "ensembles (un ensemble complet), Creuset sur la carte de synthèse (100 synthèses), Spectre sur la légende "
                            + "des familles (toutes les familles possédées)." : "")));
        }
        if (game.isDarkMatterUnlocked() || game.isBigBangUnlocked()) {
            sections.add(new Section("Matière noire", "L'explosion remet toute la matière à zéro et laisse de la matière "
                    + "noire. Tenez le clic sur son point pour la faire grossir. Son arbre a trois branches : l'une se "
                    + "paie en particules, l'autre en atomes, la troisième en taille : la matière noire rétrécit du prix de la case et doit regrossir, mais les "
                    + "paliers de taille déjà atteints restent. Sept bifurcations proposent deux voies côte à côte : en "
                    + "prendre une ferme l'autre jusqu'au prochain Big Bang, où le choix se refait ; la Superposition du "
                    + "collisionneur, à partir du cinquième Big Bang, ouvre les deux. À gauche, la voie de présence, la plus "
                    + "forte : elle renforce les paliers de vitesse ou rapporte de la matière noire. À droite, la voie d'absence, "
                    + "plus lente mais moins fatigante : elle rend plus du temps passé jeu fermé, et c'est elle que l'arbre prend "
                    + "seul pendant votre absence si vous n'avez pas choisi. Entre "
                    + "les branches, six liaisons, payées en matière noire, s'ouvrent par l'une ou l'autre des voies voisines ; "
                    + "quatre accords demandent trois voies du même style à la fois. Aucune case n'attend un nombre de "
                    + "matières noires : seuls les prix rythment l'arbre. "
                    // La case qui compte le plus.
                    + "Tout en haut de l'arbre, seule sous la racine, « Noyaux sombres » (carte dorée, payée en matière noire) est la case qui compte le plus : "
                    + "les atomes de chaque fusion multipliés par toute la matière noire gagnée, à chaque niveau ; sans elle, "
                    + "l'univers suivant dure trois fois plus longtemps. "
                    // En tête, et premier achat en matière noire.
                    + "Elle passe avant le reste : tant qu'elle n'a pas de niveau, "
                    + "les autres achats en matière noire, accords compris, l'attendent. Les défis sont des "
                    + "parties sous contrainte, avec une récompense qui reste"
                    + (game.universes() > 0 ? " ; leur tableau pèse " + ElementText.number(game.challengeUniverseFactor())
                            + " fois plus qu'au premier univers (×" + ElementText.number(Game.CHALLENGE_UNIVERSE_GROWTH) + " par univers formé)" : "")
                    // Les annonces des défis.
                    + ". Les annonces suivent chaque défi : commencé, tableau assez lourd pour exploser, réussi ou abandonné, et "
                    + "le poids des défis à chaque univers formé. Au bout de l'arbre, les "
                    + game.bigBangConditions().size() + " conditions du prochain Big Bang, une fois réunies, le "
                    + "déclenchent ; le tout premier demande une grande réserve de matière noire ("
                    + ElementText.number(Game.FIRST_BIG_BANG_DARK_MATTER.toDouble()) + "), les suivants "
                    + ElementText.number(Game.BIG_BANG_DARK_MATTER.toDouble()) + ". Le premier univers demande aussi moins de particules et "
                    + "d'atomes à ses Big Bangs que les suivants, et sa matière noire grossit plus vite après son premier Big Bang. "
                    + "Exploser nettement plus vite que la fois d'avant (en moins de "
                    + ElementText.percent(Game.SPEED_PRIME_MARGIN) + " du temps) rapporte une prime de vitesse : une matière noire de plus."
                    + (game.isSkinsUnlocked() ? " L'échelle des grandeurs, l'arbre et les défis ont leurs skins, choisis dans l'onglet Skins : "
                            + "Règle de bois (10 explosions), Règle d'architecte (20) et Repères célestes (les 26 paliers de taille) pour "
                            + "l'échelle ; Racines (30 cases achetées), Circuit (100 niveaux), Constellation (la galaxie) et Métro (les quatre "
                            + "branches entamées) pour l'arbre, qui changent ses traits, ses vignettes, ses en-têtes et son fond ; Tarot (3 défis réussis), Avis de recherche (6) et Sceaux (les dix) pour les défis." : "")));
        }
        if (game.isBigBangUnlocked()) {
            // Ce que le Big Bang garde, comme le dit l'arbre, et les paliers payants de la 0.124.
            sections.add(new Section("Big Bang", "Le Big Bang remet la partie à zéro comme une explosion, et efface en plus "
                    + "la matière noire en réserve et sa taille ; l'arbre de matière noire et les défis réussis ne restent "
                    + "qu'avec les paliers qui les gardent (les bifurcations se rouvrent quand même). Restent les succès, les "
                    + "records, le collisionneur et ce que l'onglet Big Bang a construit : molécules, astres, espace. Il ouvre l'expansion : l'espace grandit seul, de "
                    + "moins en moins vite au-delà de " + ElementText.number(Game.SPACE_DAMPING_START) + " par seconde, où les "
                    + "bonus ne comptent plus qu'à la racine cubique. Une molécule se crée avec des "
                    + "exemplaires du tableau périodique et de l'espace libre, et reste d'un Big Bang à l'autre : le catalogue en "
                    + "compte " + game.molecules().size() + ", en " + Molecule.Kind.values().length + " rayons que l'espace ouvre l'un "
                    + "après l'autre, chacune dans l'un des " + Molecule.State.values().length + " états de la matière (gaz, liquide, "
                    + "cristal). À partir de " + Game.SUBSTANCE_MOLECULES + " molécules, une sorte se rassemble ; les sortes "
                    + "rassemblées forment des assemblages, un par astre (" + game.assemblies().size() + "), puis des astres, "
                    + "jusqu'à la galaxie, l'amas de galaxies et l'univers. Les Big Bangs ouvrent des "
                    + "paliers, " + game.bigBangMilestones().size() + " en tout : une fois ouvert, un palier se paie en "
                    + "particules ou en atomes, d'un clic sur sa carte, et agit dès lors."
                    // Les skins des molécules : par les sortes créées, rassemblées et le nombre de molécules.
                    + (game.isSkinsUnlocked() ? " Les molécules ont aussi leurs skins, choisis dans l'onglet Skins et qui changent "
                            + "leur dessin sur les cartes comme dans l'espace : Boules pleines à 50 sortes créées, Traits quand les "
                            + game.molecules().size() + " sortes du catalogue l'ont été, Perles à 20 sortes rassemblées, Briques à 1 000 "
                            + "molécules créées ; et trois palettes libres de leurs couleurs (Pastel, Adapté aux daltoniens, Monochrome par rayon). "
                            // Les amas, les blocs et le gaz de l'espace, la galaxie, l'amas et la toile.
                            + "Dans l'espace, les amas rassemblés (Minéraux, Néon, Pastel à 5, 20 et 50 sortes rassemblées), les blocs "
                            + "d'assemblage (Pierre taillée, Lingots, Cristaux bruts, Pains de glace à 10, 15, 20 et 30 assemblages) et le gaz "
                            + "au loin (Brume, Fumée, Aurore à 1 000, 10 000 et 100 000 molécules de gaz rassemblées) ont les leurs ; la galaxie "
                            + "(Nautile avec la galaxie, puis un par univers formé jusqu'au cinquième), l'amas de galaxies (Grappe de raisin, "
                            + "Lampions, Essaim d'abeilles) et la toile de l'univers (Neurones, Dentelle, Toile au matin, Métro, un par univers "
                            + "formé) aussi." : "")));
        } else {
            sections.add(new Section("La suite", "Elle se découvre en jouant : cette aide grandit avec la partie."));
        }
        if (game.isBigBangUnlocked()) {
            sections.add(new Section("S'y retrouver au troisième acte", "Au-dessus des assemblages, des astres et de "
                    + "l'univers, la liste de courses dit ce qu'il manque pour le prochain pas, avec un bouton sur chaque "
                    + "ligne. Sur la page des molécules, la ligne « Meilleur achat » nomme la création qui rapporte le plus "
                    + "pour l'espace qu'elle prend (son gain au survol) ; en haut, le bouton qui la crée et celui qui range les "
                    + "cartes par rendement, puis le choix du cycle, qui ne se fait que sur cette page. Sur la page Expansion, "
                    + "le bandeau compte l'espace créé à la place des Big Bangs, et l'impulsion n'a plus que son bouton là."));
            sections.add(new Section("Comètes et défis", "De temps en temps une comète traverse "
                    + "l'expansion de la matière : la saisir double l'espace créé pendant "
                    + (int) (Game.COMET_BOOST_SECONDS / 60) + " minutes ; la manquer ne coûte rien. D'autres petites "
                    + "anomalies passent aussi, facultatives : un vent de particules (particules ×" + (int) Game.WIND_FACTOR
                    + " pendant " + (int) (Game.WIND_SECONDS / 60) + " minutes) ou une fenêtre d'exploration (les sondes en vol "
                    + "avancent de " + (int) (Game.EXPLORATION_SECONDS / 60) + " minutes) ; elles se masquent dans les réglages. L'amas de galaxies et "
                    + "l'univers demandent de la quantité et de la variété : un nombre de sortes rassemblées dans chaque état. "
                    + "La galaxie multiplie tout par " + (int) Game.GALAXY_FACTOR + ", l'amas puis l'univers par 2 chacun ; chaque état "
                    + "réuni pour l'amas ou l'univers est un jalon, +" + Math.round(Game.COSMOS_MILESTONE_GAIN * 100) + " % à tout. "
                    + "L'univers formé, un écran fait le bilan de la partie ; le jeu continue derrière."
                    + (game.isBangChallengesUnlocked() ? " Au cinquième Big Bang, les défis de Big Bang s'ouvrent sous "
                            + "les paliers : un Big Bang sous contrainte, pour une récompense qui reste." : "")));
        }
        sections.add(new Section("Lire une carte", "Une carte dit l'essentiel : son niveau en haut, ce qu'elle fait, son "
                + "prix en bas. Tenez la touche " + Detail.keyName(settings.detailKey()) + " pour lire les explications "
                + "complètes, partout dans le jeu."
                + (settings.stateSigns() ? " Devant son nom, un signe dit son état sans la couleur : " + Card.sign(Card.State.READY) + " à portée, "
                        + Card.sign(Card.State.WAITING) + " en attente, " + Card.sign(Card.State.STARTED) + " entamée, " + Card.sign(Card.State.ON)
                        + " en marche, " + Card.sign(Card.State.OFF) + " coupée, " + Card.sign(Card.State.DONE) + " acquise, "
                        + Card.sign(Card.State.LOCKED) + " fermée." : "")
                // Les signes : ceux des cartes et ceux des états de la matière ont leurs skins.
                + (game.isSkinsUnlocked() ? " Ces signes ont leurs skins, dans l'onglet Skins : Runes, Formes pleines, Lettres, un succès "
                        + "d'un onglet différent chacun (Cent fusions, Ensemble complet, Dix explosions) ; les signes des états de la matière "
                        + "(gaz, liquides, cristaux) aussi : Lettres à 20 sortes rassemblées, Gouttes et grains à 50, Alchimie quand toutes "
                        + "le sont." : "")));
        sections.add(new Section("Lire un nombre", "Laissez la souris sur la production, les atomes par fusion, la matière "
                + "noire ou l'espace par seconde : une bulle dit de quoi le nombre est fait, un facteur par ligne"
                // Les info-bulles : trois skins, par les heures de jeu.
                + (game.isSkinsUnlocked() ? " (elle a ses skins, dans l'onglet Skins : Parchemin à une heure de jeu, Pense-bête à cinq, Terminal à dix)" : "")
                + ". En haut à gauche du bandeau, "
                + "l'objectif rappelle en quelques mots le prochain pas (le texte complet au survol)"
                + (game.isDarkMatterUnlocked() ? ", puis ce qu'il manque au prochain Big Bang" : "")
                + ", et le temps qu'il reste avant la prochaine étape, au rythme des dix dernières minutes (rien quand l'avancée ne bouge pas assez pour l'estimer)"
                + ". Dans les statistiques, la sous-page « Achats » garde vos achats de la session : leur prix, ce qu'ils "
                + "multiplient et le temps qu'ils font gagner vers la prochaine étape, puis jusqu'où ils tiennent et ce qu'ils font "
                + "gagner sur toute leur durée de vie (ceux des automatismes n'y sont pas)"
                + (game.universes() > 0 ? ". La sous-page « Chronologie » montre la courbe de la partie : la durée de chaque univers "
                        + "formé et de ses phases, à la même échelle, puis le temps de chaque dimension (ouverte, jouée, seuil, palier final), "
                        + "les paliers de la graine et le défi final" : "")
                + ". Les annonces qui passent en haut de l'écran restent dans le journal, deuxième sous-onglet de l'onglet Profil. Les réglages, "
                + "sous-onglet « Notifications et signes », coupent les annonces par catégorie (leur son reste : il se règle "
                + "avec les sons), cachent les morceaux de l'objectif un par un et les pastilles ● des onglets par sorte. "
                // Version 0.318 : rien de ce qui n'a pas encore été vu.
                + "Sous le bandeau, à gauche, une pastille de couleur s'allume pour chaque grand pas possible tout de suite : "
                + "orange pour la fusion" + (Seen.EXPLOSION.in(game) ? ", violette pour l'explosion" : "")
                + (Seen.BIG_BANG.in(game) ? ", rouge pour le Big Bang" : "") + (Seen.UNIVERSE.in(game) ? ", verte pour l'univers" : "")
                + ". Son nom s'affiche au survol" + (Seen.EXPLOSION.in(game) ? " ; un clic sur la violette fait exploser le tableau, les "
                        + "autres mènent à l'onglet où le pas se fait. Le tableau périodique a aussi son bouton d'explosion, à droite de "
                        + "la carte de synthèse" : " ; un clic mène à l'onglet où le pas se fait")
                + ". Les pages s'en tiennent à l'essentiel : les phrases d'explication s'affichent au survol de ce qu'elles expliquent."));
        // Le profil : là dès le premier générateur.
        if (game.isStarted()) sections.add(new Section("Profil", "L'onglet Profil dit qui joue : un nom, à écrire dans le "
                + "champ du haut (Entrée le valide), un avatar à choisir dans la galerie, ou une image à vous (PNG, JPG, GIF, BMP), "
                + "copiée dans le dossier du jeu et recadrée en rond. Chaque étape de la partie donne un titre, "
                + Title.values().length + " en tout : un clic sur un titre obtenu le porte, et certains avatars s'ouvrent avec "
                + "eux ; ils ne donnent aucun bonus. Le journal des annonces est le deuxième sous-onglet."
                + (game.isBigBangUnlocked() ? " Depuis le premier Big Bang, quatre albums gardent tout ce que vous avez obtenu au "
                        + "moins une fois, molécules, sortes rassemblées, assemblages et astres, avec le temps de jeu de la "
                        + "première fois ; ce qui manque reste un « ??? »." : "")
                // Les cadres de l'avatar : des skins, un par titre.
                + (game.isSkinsUnlocked() ? " L'avatar a aussi ses cadres, un par titre (rond cerné, hexagone, écusson, cadre doré "
                        + "baroque, timbre-poste, polaroid), choisis dans l'onglet Skins : ils entourent l'avatar de l'en-tête et "
                        + "l'aperçu de votre image, pas les cartes de la galerie."
                        // Le style des avatars, les albums, les tuiles des succès, les courbes et la frise.
                        + " Les avatars du jeu ont leur style, Trait, Pixel, Craie, Vitrail (25, 50, 75 succès, puis tous), qui "
                        + "redessine l'en-tête et la galerie, pas votre image. Les albums ont les leurs : Illustré met le dessin de "
                        + "chaque chose trouvée sur sa case (50 entrées dans les albums), puis Vignettes autocollantes, Timbres, "
                        + "Cartes de collection et Herbier l'habillent (un, deux, trois albums complets, puis les quatre). Les tuiles "
                        + "des succès obtenus deviennent Médailles (bronze, argent, or selon le palier), Badges brodés, Étoiles, "
                        + "Trophées, Timbres (25, 50, 75, 90 succès, puis tous), et les succès non obtenus Silhouette grise, Point "
                        + "d'interrogation, Pièce manquante (10, 20, 30 succès). Les courbes des statistiques se tracent sur Papier "
                        + "millimétré, à l'Oscilloscope, au Crayon, à l'Aquarelle (1, 5, 10, 20 heures de jeu), dans une palette "
                        + "libre (Pastel, Néon, Niveaux de gris), et la frise des univers de la chronologie devient Musée, "
                        + "Pellicule ou Train (3, 5, 7 univers formés)." : "")
                + " Nom, avatar, titres et albums restent pour de bon, même après « Recommencer de zéro »."));
        // Les succès du deuxième univers : chaque nouveauté s'ouvre par le sien.
        if (game.isSecondUniverse()) sections.add(new Section("Succès d'univers", "Une fois un univers formé, chaque "
                + "nouveauté s'ouvre par un succès, dans l'ordre des actes : l'onglet Skins à cinq fusions, le régime à trois "
                + "générateurs, la synergie à dix, la prime de cycle parfait avec la Persistance, les éléments gratuits à dix "
                + "éléments ; à la première explosion, les épreuves et la recherche du noyau dense ; puis la famille préférée, "
                + "les épreuves du collisionneur, la fuite après les dix défis, le petit arbre du cycle au premier Big Bang. "
                + "Chaque défi de Big Bang réussi a aussi le sien : il ouvre les bonus d'univers de ce défi, qui comptent tant "
                + "qu'il est réussi. Un succès obtenu le reste ; ce que la nouveauté demande à chaque partie (un Big Bang, "
                + "la Persistance…) compte en plus. D'autres succès jalonnent la suite, du vide jusqu'à la fin de la partie. "
                // Les skins s'étalent sur la partie.
                + "Les skins eux-mêmes viennent au fil des univers : une trentaine se débloquent par univers formé, jusqu'au "
                + (Skin.LAST_SKIN_UNIVERSE + 1) + "ᵉ ; la carte d'un skin verrouillé dit l'univers qu'il attend, "
                + "en plus de sa condition. Les skins gagnés par une épreuve ou une recherche viennent dès que c'est fait."));
        if (game.isColliderUnlocked()) sections.add(new Section("Collisionneur", "Un onglet à part, depuis la première "
                + "explosion, que ni l'explosion ni le Big Bang ne remettent à zéro. Les faisceaux croisés donnent de l'énergie, et "
                + "huit générateurs se produisent l'un l'autre, de l'aimant supraconducteur au collisionneur de Planck : comptez "
                + "trois heures environ pour les avoir tous. Un clic quand les faisceaux se croisent capte trois secondes de production. "
                + "Avec le huitième s'ouvrent les améliorations, payées en énergie : d'abord « Collisions », qui donne à chaque "
                + "croisement " + Math.round(Game.COLLISION_CHANCE * 100) + " % de chances de sortir un quark, puis les saveurs une à une (étrange, charmée, belle, top), les "
                + "automates des générateurs, la vitesse des faisceaux, la production d'énergie et des générateurs, et la chaîne qui "
                + "renforce le reste du jeu, dans son sous-onglet « Chaîne », payée en énergie et en quarks : particules, atomes, "
                + "matière noire, vitesse de l'espace, dédoublement des molécules ; chaque niveau multiplie (particules ×"
                + ElementText.number(Game.CHAIN_PARTICLES_STEP) + ", atomes de chaque fusion ×" + ElementText.number(Game.CHAIN_ATOMS_STEP)
                + ", croissance de la matière noire ×" + ElementText.number(Game.CHAIN_DARK_STEP) + ", espace par seconde ×"
                + ElementText.number(Game.CHAIN_SPACE_STEP) + "). L'énergie produite depuis le début ouvre les deux "
                + "trous noirs : " + Format.count(BigNum.of(Game.BLACK_HOLE_ENERGY)) + " pour le trou noir, "
                + Format.count(BigNum.of(Game.SUPERMASSIVE_ENERGY)) + " pour le trou noir supermassif, donc pour la galaxie. Les "
                + "succès du collisionneur, dans l'onglet « Succès », se gagnent en achetant des générateurs : chacun double une "
                + "production ou divise des prix par deux."
                + (game.isSkinsUnlocked() ? " Le détecteur, les éclairs du croisement, les étincelles et les quarks qui s'envolent ont "
                + "leurs skins, dans l'onglet Skins : les collisions, les croisements, les épreuves du collisionneur et les hadrons liés "
                + "les débloquent." : "")));
        // Les dimensions : une par univers, et ce que font les sept qui se jouent (la boucle, version 0.153 ;
        // la brane, version 0.154 ; le clicker, version 0.155 ; la grille, version 0.156 ; le miroir, version 0.157 ; le
        // mélange, version 0.158, refait à la 0.159).
        if (game.isDimensionsUnlocked()) sections.add(new Section("Dimensions", "Dans l'onglet Univers, une dimension "
                + "s'ouvre à chaque univers. Chacune a ses éclats, propres à elle, et un seuil d'éclats gagnés, un quart d'heure "
                + "de jeu environ, qui marque la dimension d'un rond vert. Ces éclats ont leur nom : les segments de la ligne, les facettes du plan, "
                + "les sphères du volume, les instants de la durée, les nœuds de la boucle, les ondes de la brane, les étincelles "
                + "du clicker, les repères de la grille, les reflets du miroir, les fragments du mélange ; ils paient aussi les améliorations de la graine (débit de l'arrosoir, tuyau d'arrosage, terre "
                + "fertile, étage du chrono et ses réglages, durée et force du rond de croissance, lumière astrale, météo, graine profonde, saisons, bulle des racines) : "
                + "chacune coûte au premier niveau trois minutes de jeu de sa dimension (un cinquième du seuil), puis ×1.6 par niveau. La graine s'arrose à l'arrosoir : "
                + "débloqué sur son étagère, on le glisse sur elle, il se penche et verse. Chaque palier de la graine ouvre un "
                + "univers, et demande de plus en plus d'arrosages : un quart d'heure d'arrosoir pour le bonsaï, trois heures pour le jeune arbre, douze pour "
                + "l'arbre-monde, ce que les améliorations de la graine raccourcissent d'autant ; les attentes de l'amas et de la formation sont faites pour jouer les "
                + "dimensions et arroser. La graine ne prend pas plus de deux paliers d'avance sur les univers formés : les arrosages font venir "
                + "la prochaine phase plus tôt, pas plus loin, et ceux versés en trop comptent pour la suivante."
                // Les essences de l'arbre : des skins, un par univers formé à partir du quatrième.
                + (game.isSkinsUnlocked() ? " L'arbre a aussi ses essences, bouleau, saule pleureur, érable rouge, cerisier en fleur, baobab, séquoia, pin, "
                        + "palmier : une se débloque par univers formé à partir du quatrième, et se choisit dans l'onglet Skins ; elle change "
                        + "l'écorce, les feuilles et la silhouette de l'arbre à tous ses paliers, du bonsaï à l'arbre-monde."
                        // Les skins des mini-jeux : un par dimension, débloqué à son seuil.
                        + " Chaque mini-jeu a aussi son skin (rails et wagons pour la ligne, feuille de cahier pour le plan, aquarium, "
                        + "vinyle, cible de tir à l'arc, toile d'araignée, bulles de savon, démineur, vitrail, kaléidoscope), débloqué "
                        + "quand sa dimension atteint son seuil et choisi dans l'onglet Skins, dans la section de sa dimension : il change le "
                        + "décor et l'habillage du jeu, jamais sa règle ni la place de ce qu'on clique."
                        // L'univers et l'établi de la graine : douze visuels de plus dans l'onglet Skins.
                        + " Les univers en bulles, leur naissance, leurs liens et le lancement de l'univers suivant ont leurs skins par "
                        + "univers formés ; la graine (noix, gland, noyau d'avocat, pépin, tournesol, œuf, pierre brute) par ses paliers ; "
                        + "l'arrosoir par ses arrosages, le tuyau et la terre fertile ; l'étagère et le chrono par l'étage du chrono, le chrono "
                        + "plein et les univers ; le tuyau par ses niveaux ; le rond de croissance, la météo et les saisons par les ronds "
                        + "cueillis, les orages et les cycles des saisons depuis l'ouverture de la fenêtre."
                        // L'arbre au-delà de ses essences, ses bulles, la carte, le défi final, les mini-jeux.
                        + " L'arbre a aussi sa saison figée (automne, hiver, printemps, par les saisons débloquées puis les univers), "
                        + "sa fantaisie (cristal, corail, circuit lumineux, nuages, inversé, pixel art, par les paliers de la graine dont une "
                        + "bulle est achetée) et son sol (herbe, sable, neige, mousse, dallage, eau, par les paliers de la graine), qui se "
                        + "combinent avec l'essence ; ses bulles et leurs liens ont leurs skins par le nombre de bulles achetées ; la carte "
                        + "des dimensions et les cadres des mini-jeux par les dimensions ouvertes, le remplissage du défi final par le défi "
                        + "fini et les univers ; la palette des dix dimensions (pastel, daltonien sûr, monochrome, arc-en-ciel saturé, "
                        + "sépia) est libre et change leurs couleurs partout d'un coup." : "")
                + " Le chrono, sur l'étage du haut, se remplit de temps et fait passer tout le jeu plus vite, avec des "
                + "pertes d'autant plus fortes qu'il va vite ; son étage se paie en facettes du plan, dès le deuxième univers (le tuyau en sphères du "
                + "volume, la terre fertile en instants de la durée), et une fois acheté il se règle aussi depuis une ligne à lui, sous le bandeau, "
                + "sur tous les onglets et dans la fenêtre des dimensions. Les automatismes des dimensions s'ouvrent par les paliers de la graine et les univers (voir plus bas). Au palier qui ouvre l'univers 4, des bulles naissent dans l'arbre : "
                + "une à la base, sur la graine, puis d'autres à chaque palier, reliées entre elles, jusqu'à l'arbre-monde et ses "
                + "racines. Un clic achète une bulle avec l'énergie du vide accumulée (ce qu'il en restait à la formation de chaque "
                + "univers ; les bulles d'un palier coûtent ensemble plus que ce qu'un univers en laisse : il faut choisir), une fois achetée une bulle reliée à elle "
                + "(la base d'abord) ; au survol, chacune dit ce qu'elle fait, et son effet vaut pour tous les univers suivants, et déjà pour celui qu'on "
                + "lance : jusqu'au bouton « Lancer l'univers suivant », le jeu garde en mémoire ce que l'univers formé laisse, et une bulle "
                + "achetée entre-temps en garde sa part (le collisionneur, le vide, les hadrons…). Celle de l'arbuste, à "
                + "gauche, ouvre le collisionneur dès le début de l'univers et lui donne 20 % d'énergie et de hadrons de plus "
                + "par univers formé après le premier : chaque univers remplit plus vite l'énergie du trou noir supermassif. Trois "
                + "se rachètent cinq fois, 2.5 fois plus cher à chaque niveau ; celle du rassemblement, née avec l'arbre mûr sous "
                + "l'arbuste du milieu, fait apparaître dans le sous-onglet Cosmos un bouton à tenir pendant que l'amas ou l'univers se "
                + "rassemble : chaque seconde tenue en vaut " + (int) (1 + Game.SETTLE_HOLD_EXTRA) + " ; celle des racines ouvre le défi final, "
                + "et le jalon des racines dans les paliers des hadrons. La ligne avance seule : chaque trait "
                + "que touche une boule donne des éclats. Le plan se joue au clavier, Z Q S D ou les flèches : on y ramasse les "
                + "éclats en passant dessus."
                + (game.isVolumeOpen() ? " Dans le volume, on clique le cube pour y plonger, puis on regarde autour de soi, "
                        + "clic gauche tenu, et l'on cueille les boules au clic droit ; avec la caméra libre, le regard suit la "
                        + "souris sans clic, qui reste retenue dans la vue (Échap la rend, un clic la reprend), et un clic "
                        + "cueille la boule sous la croix. Une plongée dure "
                        + ElementText.number(game.volumeDiveSeconds()) + " secondes ; à la fin, le cube rejette "
                        + "le joueur, et ses améliorations s'achètent dehors." : "")
                // La durée.
                + (game.isDurationOpen() ? " Dans la durée, on tient le bouton au milieu du rond (clic tenu, ou la barre "
                        + "d'espace) : les spirales avancent du bord vers le centre, qu'elles atteignent en "
                        + ElementText.number(game.durationMaxSeconds()) + " secondes. Au relâchement, chaque "
                        + "tour vaut un de plus que le précédent : tenir longtemps rapporte bien plus que plusieurs appuis "
                        + "courts, et tenir au-delà du centre ne rapporte plus rien, sans rien faire perdre. Ses améliorations "
                        + "(vitesse, nombre de spirales, valeur, temps au plus) s'achètent bouton relâché." : "")
                // La boucle, et le rond de croissance qui vient avec elle.
                + (game.isLoopOpen() ? " Dans la boucle, un point tourne sur chaque cercle, lentement au début, et des zones "
                        + "y attendent, chacune en trois parts : le bord « mauvais », puis « bien », le centre « excellent ». "
                        + "Un clic sur le cercle, ou sa touche (" + loopKeys(settings) + ", à changer dans les réglages, "
                        + "sous-onglet Clavier), quand le point est dans une zone donne des nœuds, d'autant plus que "
                        + "le clic est juste ; la zone touchée se pose ailleurs. Après chaque clic, juste ou non, le cercle "
                        + "attend " + ElementText.number(Game.LOOP_COOLDOWN) + " seconde : cliquer sans arrêt ne rapporte "
                        + "rien. Ses améliorations : rapidité du point, nombre de zones (jusqu'à " + Game.MAX_ZONES + "), "
                        + "gain par zone, précision, taille des zones, et des cercles de plus, jusqu'à " + Game.MAX_RINGS
                        + ", chacun sur sa touche. Un métronome, à brancher dans la fenêtre, fait un tic à chaque huitième de "
                        + "tour du point du premier cercle. Avec la boucle, un rond de croissance pousse de "
                        + "temps en temps près de la graine : cueilli d'un clic avant qu'il s'en aille, il accélère "
                        + "l'arrosage de " + Math.round(game.bloomGain() * 100) + " % pendant "
                        + ElementText.number(game.bloomSeconds()) + " secondes." : "")
                // La brane, et la lumière astrale qui vient avec elle.
                + (game.isBraneOpen() ? " Dans la brane, on appuie la membrane en un point, on glisse pour la tendre (plus "
                        + "le glissé est long, plus l'onde portera loin ; un cercle en pointillé montre sa portée) et l'on "
                        + "relâche : une onde part du point appuyé, grandit et rebondit sur les bords. Des points apparaissent "
                        + "sur la membrane, un toutes les " + ElementText.number(Game.BRANE_SPAWN_SECONDS) + " secondes, "
                        + Game.BRANE_MAX_POINTS + " au plus ; chaque passage du front sur un point, en direct puis après chaque "
                        + "rebond, donne des ondes, davantage après un rebond et pour chaque passage de plus de la même onde. "
                        + "Une onde qui porte loin rebondit plusieurs fois, et chaque rebond la colore autrement. Les points "
                        + "touchés restent et comptent tant que l'onde court, puis partent avec elle ; une seule onde court à "
                        + "la fois. Ses améliorations : gain, élasticité (une tirée plus courte porte "
                        + "déjà à fond), grandeur des ondes, rebond, et points en une onde. Avec la brane, la lumière astrale "
                        + "de la graine, payée en ondes, multiplie l'arrosage par seconde de l'arrosoir et du tuyau." : "")
                // Le clicker, et la météo qui vient avec lui.
                + (game.isClickerOpen() ? " Dans le clicker, chaque clic sur la surface donne des étincelles, d'autant plus "
                        + "que vous cliquez vite : la cadence se compte sur les " + ElementText.number(Game.CLICKER_WINDOW)
                        + " dernières secondes, jusqu'à " + Math.round(Game.CLICKER_MAX_RATE) + " clics par seconde. "
                        + "L'amélioration « Zones ×2 » fait apparaître des zones, une toutes les "
                        + ElementText.number(Game.CLICKER_ZONE_EVERY) + " secondes, qui s'éteignent au bout d'un temps (leur "
                        + "anneau se vide) ; elles peuvent se superposer, et chaque endroit prend la couleur du nombre de zones "
                        + "qui le couvrent : un clic là où plusieurs se chevauchent rapporte d'autant plus, le multiplicateur "
                        + "s'écrit sous la souris. Ses autres améliorations : gain, multiplicateur de cadence, multiplicateur, "
                        + "durée, nombre et taille des zones, et zones superposées. Avec le clicker, la météo tombe sur la "
                        + "graine : un ciel variable, parfois du beau temps (arrosage +" + Math.round(game.weatherSunGain() * 100)
                        + " % pendant " + ElementText.number(game.weatherSunSeconds()) + " secondes), parfois un orage "
                        + "(arrosage −" + Math.round(Game.WEATHER_STORM_LOSS * 100) + " % pendant "
                        + ElementText.number(game.weatherStormSeconds()) + " secondes) ; la branche « Clicker » de la graine "
                        + "allonge le beau temps, raccourcit les orages et renforce le soleil." : "")
                // La grille, et la graine profonde qui vient avec elle.
                + (game.isGridOpen() ? " Dans la grille, des points se cachent dans un cube énorme, mille cases par côté "
                        + "au départ ; on choisit une couche (les boutons, la molette ou les flèches haut et bas), on vise une "
                        + "case (un clic sur la carte, que le zoom précise, ou ses coordonnées x, y, z) et on l'essaie. Chaque "
                        + "point n'a qu'un essai : il vise le point le plus proche, donne d'autant plus de repères qu'il en est "
                        + "près, le trouve s'il tombe sur sa case (×" + ElementText.number(Game.GRID_FOUND) + "), puis le point se "
                        + "cache ailleurs. Après chaque essai, la grille attend " + ElementText.number(Game.GRID_COOLDOWN)
                        + " seconde. La réduction de la grille la rend plus petite, jusqu'à deux cases par côté : plus de "
                        + "chances de toucher ; petite, elle se montre case par case et un clic l'essaie. L'affichage du point "
                        + "montre d'abord la distance de chaque essai (les cases essayées vont alors du froid au chaud), puis "
                        + "la couche et enfin la colonne du point visé par le dernier essai, tant qu'il lui reste un essai ; "
                        + "avant, seul le gain se voit. Ses autres améliorations : gain, nombre de points, multiplicateur de "
                        + "proximité, et des essais de plus par point. Avec la grille, la graine profonde, payée en repères, multiplie tout l'arrosage, jusqu'à "
                        + "la racine carrée de la puissance de dix de l'énergie du vide récupérée." : "")
                // Le miroir, et les saisons qui viennent avec lui.
                + (game.isMirrorOpen() ? " Dans le miroir, un motif s'allume case après case sur la moitié gauche du "
                        + "plateau, puis s'éteint : il faut le refaire de mémoire, en miroir, sur la moitié droite, dans le même "
                        + "ordre. Chaque case a sa note de piano, la même que son reflet : le motif se joue en s'allumant (et "
                        + "se rejoue à l'entrée de la dimension s'il attend), puis le refaire rejoue sa mélodie. Réussi, il donne des reflets, d'autant plus qu'il est long, et le suivant a une case de plus ; "
                        + "manqué, il donne un peu, et le suivant a une case de moins. Ses améliorations : gain, multiplicateur "
                        + "de longueur, temps de mémorisation, seconde chance (des erreurs permises) et plateau plus grand. "
                        + "Avec le miroir, les saisons passent sur la graine, deux minutes chacune : une fois l'amélioration "
                        + "« Saisons » achetée (elle attend l'étage du chrono), chaque arrosage remplit le chrono, davantage au "
                        + "printemps, moins en hiver. Toutes les " + Game.MIRROR_GROW_EVERY + " réussites, le plateau "
                        + "s'agrandit seul d'une colonne de chaque côté et d'une ligne, et le gain avec lui, "
                        + Game.MIRROR_GROWTHS + " fois au plus ; le « Plateau plus vaste » en permet davantage." : "")
                // Le mélange, et la bulle des racines qui vient avec lui.
                + (game.isMixOpen() ? " Le mélange est un seul mini-jeu qui mêle, étape par étape, les mécaniques des "
                        + "autres dimensions, sur une arène carrée. À l'étape 1, une boule va et vient sur une ligne graduée ; "
                        + "chaque étape y mêle la dimension suivante : les éclats que pose la ligne et le point qui les ramasse "
                        + "(souris ou Z Q S D), leur profondeur (molette, ou A et E), la charge que tient le bouton droit ou "
                        + "la barre d'espace, le rythme du cercle au relâchement, l'onde qui part du point et rebondit, la "
                        + "cadence des clics et les zones ×2, le trésor caché que le halo du point dit chaud ou froid, et les "
                        + "paires d'éclats de part et d'autre du miroir. Les fragments gagnés à une étape ouvrent la suivante "
                        + "(« Mêler la dimension suivante ») : chaque dimension mêlée ajoute "
                        + ElementText.number(Game.MIX_STAGE_BONUS * 100) + " % au gain, mais les améliorations du mélange, "
                        + "propres à chaque étape, repartent de zéro, et le malus de départ ("
                        + ElementText.number(Game.MIX_MALUS * 100) + " %) revient. Avec le mélange, la dernière amélioration "
                        + "de la graine, payée en fragments, ouvre la bulle des racines." : "")
                // Le défi final, que la bulle des racines ouvre.
                + (game.isFinalChallengeOpen() ? " La bulle des racines ouvre le défi final : un palier à atteindre dans "
                        + "chaque dimension, en ressource gagnée en tout (cent fois son seuil, trois millions de fragments pour "
                        + "le mélange). Sur la carte des dimensions, chaque point se remplit de vert vers son palier, en "
                        + "puissances de dix, et devient tout vert une fois le palier atteint ; le seuil y devient un anneau "
                        + "vert autour du point. Les dix paliers atteints, la partie est finie : les traits de la carte "
                        + "deviennent verts dans une aura dorée, le point du milieu grandit jusqu'à tout couvrir de "
                        + "jaune, puis l'écran de fin s'ouvre : « Recommencer de zéro » efface toute la partie (un second clic le "
                        + "confirme), « Continuer la sauvegarde » la garde et le jeu continue. « Revoir la fin » la rejoue." : "")));
        // L'automatisation des dimensions (version 0.150 ; version 0.182 : par les paliers de la graine et les univers).
        if (game.isDimensionAutomationUnlocked()) sections.add(new Section("Automatisation des dimensions", "Les paliers de "
                + "la graine et les univers ouvrent le sous-onglet « Dimensions » de l'onglet Automatisation, une dimension à la "
                + "fois : ceux de la ligne avec " + Game.SEED_STAGE_NAMES.get(Game.dimensionAutomationStage(1) - 1) + " et "
                + Game.dimensionAutomationUniverses(1) + " univers formés, ceux du plan avec "
                + Game.SEED_STAGE_NAMES.get(Game.dimensionAutomationStage(2) - 1) + " et " + Game.dimensionAutomationUniverses(2)
                + " univers, et ainsi de suite, un palier et un univers de plus par dimension (ceux du mélange avec l'arbre-monde et "
                + Game.dimensionAutomationUniverses(Game.MAX_DIMENSIONS) + " univers). La bulle du sommet de l'arbre-monde les fait "
                + "moitié prix. En tout, " + DimensionAutomation.values().length + " automatismes. Dans chaque dimension, ils "
                // Payés avec la ressource de leur dimension ; ceux qui jouent en dernier, en cinq paliers.
                + "s'achètent l'un après l'autre, avec la ressource de la dimension (" + Game.dimensionResourceName(1) + " pour la ligne, "
                + Game.dimensionResourceName(2) + " pour le plan, et ainsi de suite jusqu'aux " + Game.dimensionResourceName(10)
                + " du mélange) : il faut d'abord la jouer à la main, de dix minutes à une demi-heure. Viennent d'abord ceux qui "
                + "achètent chacun une amélioration dès qu'elle est payable, en gardant de quoi payer l'automatisme suivant ; puis, "
                + "les plus chers, ceux qui jouent la dimension à votre place, en cinq paliers : une action toutes les 5 s, puis "
                + "2 s, 1 s et 0.5 s, et le dernier sans attente, tous sur une même carte : un clic achète le palier suivant s'il est "
                + "payable, sinon met en pause ou relance, et le bouton « Couper » sous la carte les met en pause à tout moment. Le plus rapide acheté joue ; aucune bulle ni la matière noire "
                + "ne change leur cadence. La visée automatique fait filer le point du plan vers l'éclat le plus proche tant "
                + "que vous ne tenez aucune touche, et reprend sa direction à chaque action ; la plongée automatique plonge seule "
                + "dans le volume et y cueille une boule par action ; l'appui automatique tient le bouton de la durée jusqu'au "
                + "centre, relâche et rappuie à l'action suivante ; le rythme automatique clique « bien » au passage d'un point "
                + "de la boucle dans une zone ; la tirée automatique tire la membrane de la brane à fond, sur le point qui en "
                + "touche le plus, dès que l'onde d'avant s'est éteinte ; les clics automatiques cliquent là où se superposent le "
                + "plus de zones du clicker ; les essais automatiques essaient une case près d'un point de la grille ; le miroir "
                + "automatique refait le motif, une case par action ; le mélange automatique mène le point, plonge, tient et "
                + "relâche la charge en rythme, clique et passe seul aux étapes suivantes. "
                + "Ils jouent même fenêtre fermée, et une mention « automatique » le dit dans la fenêtre "
                + "de la dimension. Un clic sur une carte en met un en pause ; « Couper tous les automatismes » les arrête "
+ "tous. Achetés, ils traversent les univers."));
        // Le vide : dès qu'il se propose, et tant qu'il est ouvert ou qu'un cumul est gardé.
        if (game.isVoidOffered() || game.isVoidUnlocked() || !game.state().voidHistory().isEmpty()) sections.add(new Section("Le vide",
                "Au premier Big Bang du troisième univers, puis de chaque univers suivant, le vide se propose dans l'onglet "
                + "Collisionneur : il s'ouvre contre dix minutes de production du collisionneur, comptées à son arrivée, et au moins "
                + Format.count(BigNum.of(Game.VOID_UNLOCK_COST)) + " énergie. Ouvert, le collisionneur y fait naître des paires de "
                + "particules, une par seconde au départ. Chacune coûte une demi-seconde de production du collisionneur, tient un "
                + "cinquième de seconde d'expansion d'espace libre pendant ses " + (int) Game.VOID_PAIR_LIFE + " secondes de vie, et donne 1 énergie du vide à sa "
                + "naissance. Un réglage dit quelle part du collisionneur et de l'espace libre le vide peut prendre (un quart au "
                + "départ). L'énergie du vide fond de " + String.format(Locale.ROOT, "%.1f", Game.VOID_DECAY * 100) + " % par seconde : elle monte vers l'équilibre (au survol du nombre, dans le bandeau ; dessous, le gain, les paires et la fonte), le gain par seconde "
                + "divisé par la fonte. Elle paie huit améliorations, dans le sous-onglet « Améliorations » : gain par paire, rythme, "
                + "coût en énergie, espace par paire, fonte plus lente, et trois qui raccourcissent le troisième acte : allègement "
                + "du ciel (−" + Math.round(Game.VOID_LIGHTEN_STEP * 100) + " % par niveau des molécules et de la matière que "
                + "demandent les astres, l'amas et l'univers), maturation plus courte (−" + Math.round(Game.VOID_MATURE_STEP * 100)
                + " % par niveau du temps de maturation des astres, aussi pour ceux qui mûrissent déjà) et rassemblement plus court "
                + "(−" + Math.round(Game.VOID_SETTLE_STEP * 100) + " % par niveau du délai de l'amas et de l'univers, qui change d'un univers à l'autre) ; la maturation "
                + "s'arrête à −" + Math.round(Game.VOID_MATURE_STEP * Game.VoidUpgrade.MATURE.max() * 100) + " %, le rassemblement à −"
                + Math.round(Game.VOID_SETTLE_STEP * Game.VoidUpgrade.SETTLE.max() * 100) + " %. Le premier niveau de chaque amélioration coûte à peu près une première bulle de l'arbre, "
                + "le dernier à peu près une des dernières bulles. Le premier trou noir formé ouvre le trou noir du vide : les particules qu'on lui sacrifie lui donnent "
                + "une masse qui raccourcit la vie des paires et ralentit la fonte. À la formation de l'univers, l'énergie du vide qui "
                + "reste rejoint le cumul, affiché dans le sous-onglet Graine de l'onglet Univers, où il paie les bulles de l'arbre ; "
                + "le vide, son trou noir et ses améliorations repartent de zéro dans l'univers suivant."
                + (game.isSkinsUnlocked() ? " L'écume, les paires et le trou noir du vide ont leurs skins, dans l'onglet Skins : le vide "
                + "ouvert et ses améliorations, les paires nées, les univers que compte le trou noir du vide les débloquent." : "")));
        // Les hadrons : dès qu'ils se proposent, et tant que leur onglet est ouvert.
        if (game.isHadronsOffered() || game.isHadronsUnlocked()) sections.add(new Section("Hadrons",
                "Avec la bulle de l'arbuste, au milieu, les hadrons se proposent dans l'onglet Collisionneur : leur onglet "
                + "s'ouvre contre dix minutes de production du collisionneur, comptées à leur arrivée, et au moins "
                + Format.count(BigNum.of(Game.HADRONS_UNLOCK_COST)) + " énergie, une fois par univers ; la bulle du jeune arbre, "
                + "à gauche, l'ouvre dès le début de chaque univers. Dans le sous-onglet « Gluons », les quarks des collisions "
                + "se lient en hadrons : le proton (deux quarks haut, un bas) et le neutron (un haut, deux bas), puis, avec la "
                + "bulle du cœur de l'arbre-monde, " + (Hadron.values().length - 2) + " particules exotiques, mésons et baryons "
                + "étranges, charmés ou beaux. Un antiquark coûte un quark de sa saveur. « Lier 1 » en assemble un, « Lier "
                + "tout » autant que les quarks en main le permettent. Chaque sorte renforce une grandeur, ou divise un prix, "
                + "de ×(1 + " + hundredths(Game.HADRON_BOOST_STEP) + " × log₁₀(1 + n)) pour n hadrons de cette sorte : ×"
                + hundredths(1 + Game.HADRON_BOOST_STEP) + " à 9, ×" + hundredths(1 + 2 * Game.HADRON_BOOST_STEP) + " à 99, ×"
                + hundredths(1 + 3 * Game.HADRON_BOOST_STEP) + " à 999. " + hadronBonuses() + ". Chaque quark "
                + "lié compte un gluon ; les paliers de gluons, dans le sous-onglet « Paliers », agissent dès qu'ils sont "
                + "atteints : " + gluonMilestones() + ". Avec la bulle des racines, le jalon des racines y ajoute "
                + Game.ROOT_GLUON_TIERS.length + " paliers, de " + Format.whole(Game.ROOT_GLUON_TIERS[0]) + " à "
                + Format.whole(Game.ROOT_GLUON_TIERS[Game.ROOT_GLUON_TIERS.length - 1]) + " gluons : chacun abaisse les paliers du "
                + "défi final d'environ 7 %, de moitié avec les dix. Le sous-onglet « Liaison » montre les quarks se lier. Un nouvel "
                + "univers reprend les hadrons, et leurs gluons avec, sauf avec la bulle de l'arbre ancien, à gauche, qui les garde."
                + (game.isSkinsUnlocked() ? " Dans la liaison, les quarks, les gluons et le fond ont leurs skins, dans l'onglet Skins : les "
                + "hadrons liés, les gluons et leurs paliers les débloquent." : "")));
        if (game.bodiesFormed() > 0) sections.add(new Section("Maturation des astres", "Un astre formé mûrit avant de compter "
                + "en entier : de 12 minutes pour un amas de roches à 6 heures pour le trou noir supermassif"
                + (game.maturationShare() < 1 ? ", " + Math.round((1 - game.maturationShare()) * 100) + " % de moins avec le vide" : "")
                + ". Le trou noir du vide, ouvert, raccourcit aussi celle des deux trous noirs : ÷ (1 + "
                + Math.round(Game.VOID_HOLE_MATURATION_STEP * 100) + " % par univers formé à partir du quatrième). En attendant, il donne "
                + "le quart de son bonus, et ne compte ni pour les astres qui partent de lui ni pour la galaxie. "
                + game.maturationPlaces() + " astres mûrissent à la fois. Le bouton « Accélérer » dépense une charge d'impulsion pour gagner " + ElementText.number(Game.MATURATION_HASTE_SECONDS) + " secondes."
                // Les skins des astres : par le nombre d'astres formés dans un univers.
                + (game.isSkinsUnlocked() ? " Les astres ont aussi leurs skins, Planétarium, Gravure et Cartographie, débloqués à 10, 20 et 35 astres "
                        + "formés dans un univers, et choisis dans l'onglet Skins : ils changent le dessin de tous les astres, sur leurs cartes, "
                        + "dans le ciel, les systèmes et l'espace. Le ciel lui-même a les siens (version 0.194) : Planche naturaliste à 15 "
                        + "astres, Mobile à 25, Vitrine à 35." : "")));
        if (game.isSolarSystemsUnlocked()) sections.add(new Section("Systèmes solaires", "Dans le Big Bang, depuis le sixième. "
                + "Autour d'une étoile mûre, on range des planètes, de la plus proche à la plus lointaine, et des lunes, une par "
                + "planète au plus. Un système est complet à " + Game.SYSTEM_MIN_PLANETS + " planètes ; la galaxie en demande "
                + Game.SYSTEMS_FOR_GALAXY + ". L'harmonie : un point par planète bien placée (telluriques près, glacées et gazeuses "
                + "au loin), par lune, pour une étoile géante, et deux pour une planète océan en deuxième ou troisième orbite d'un "
                + "Soleil ou d'une naine rouge. Chaque point d'un système complet ajoute " + ElementText.percent(Game.SYSTEM_GAIN)
                + " à toutes les grandeurs. Au septième Big Bang, deux places de maturation et une sonde de plus ; au huitième, "
                + "les matières exotiques : cinq astres sans assemblage, que la galaxie demande aussi."
                // Les skins des systèmes, par les systèmes complets.
                + (game.isSkinsUnlocked() ? " Le dessin des systèmes a ses skins, dans l'onglet Skins : Planétaire mécanique à un système complet, Dessin "
                        + "d'enfant à deux, Radar à trois." : "")));
        if (game.isProbesUnlocked()) sections.add(new Section("Sondes", "Dans le Big Bang, depuis le troisième. On choisit une "
                + "destination, puis un voyage de " + (int) (ProbeTrip.SHORT.seconds() / 60) + " minutes à " + (int) (ProbeTrip.NIGHT.seconds() / 3600) + " heures ; plus il est long, plus le butin est riche par heure. À l'"
                + "arrivée, la sonde attend à destination : un clic sur elle" + claimKey(settings) + " ouvre son butin, une carte par clic, ou tout d'un coup : des éléments "
                + "du rayon visé, de l'espace d'un coup, un sursaut qui double l'espace par seconde un moment, des échantillons. "
                + "Les échantillons paient les améliorations : instruments, moteurs, réserves d'énergie, soute et hangar. "
                + "Rien ne se perd si l'on revient tard, ni au Big Bang."
                // Les skins des sondes, par les voyages ; la trajectoire suit le skin.
                + (game.isSkinsUnlocked() ? " Les sondes ont leurs skins, dans l'onglet Skins, par voyages revenus : Avion de papier à 10, "
                        + "Montgolfière à 25, Bouteille à la mer à 50, Pigeon à 100 ; chacun a sa trajectoire (pointillés de carte au trésor, "
                        + "traînée de condensation, fil d'Ariane, plumes) et le dos de la carte du butin le suit." : "")));
        // Version 0.326 : la course, une fois le jeu fini.
        if (game.isGameFinished()) sections.add(new Section("Course", "Le jeu fini, l'onglet Course lance une partie neuve, "
                + "chrono en main, à côté de votre partie : celle-ci est écrite et mise de côté, intacte. Chaque étape datée "
                + "(première fusion, première explosion, premier Big Bang… jusqu'à l'univers formé) se compare en direct à son "
                + "record d'avant la course dans le même univers (chaque univers a ses records) : écart négatif en avance, "
                + "positif en retard. Pendant la course, l'import et les "
                + "points de reprise attendent, et « Recommencer de zéro » ne fait repartir que la course. En la quittant, "
                + "vous choisissez de compter ou non le temps passé hors de la partie principale comme une absence, en entier "
                + "ou en partie ; les records battus restent. Une course quittée entre dans l'historique de l'onglet, avec sa "
                + "partie à chaque acte passé et à la fin : un clic montre ses temps, et ses boutons la continuent (chrono "
                + "compris, contre ses temps à battre d'alors), la reprennent à un acte d'un univers qu'elle a passé ou la "
                + "suppriment. Chaque univers a trois actes : l'acte 1 à son début, l'acte 2 à sa première explosion, l'acte 3 à "
                + "son premier Big Bang. Au départ d'une course, vous choisissez de commencer de zéro ou depuis votre meilleur "
                + "temps à un acte d'un univers : la plus rapide arrivée à chacun garde la partie de cet instant, chrono compris. "
                + "L'historique garde " + Race.MAX_RUNS + " courses : plein, une course nouvelle prévient et demande laquelle "
                + "elle remplacera, effacée quand vous quitterez la nouvelle ; « Annuler » renonce au départ. Pendant la course, "
                + "l'univers où elle en est s'affiche sous le chrono. « Voir les temps par univers » montre les records de "
                + "chaque étape dans l'univers choisi au menu ; les départs depuis un acte et les reprises d'une course se "
                + "choisissent aussi univers par univers, au menu."));
        sections.add(new Section("Sauvegarde et absence", "La partie s'écrit toute seule toutes les "
                + settings.saveDelay().label() + " (le rythme se choisit dans les réglages) et à la fermeture. Au retour, "
                + (settings.offline() ? "" : "si le temps hors ligne est rejoué (il est coupé en ce moment), ")
                + "une part du temps d'absence est rejouée : " + ElementText.percent(Game.OFFLINE_RATE_PARTICLES) + " au début, "
                + ElementText.percent(Game.OFFLINE_RATE_UNIVERSE) + " une fois l'univers formé, sur "
                + (int) (Absence.MAX_SECONDS / 3600) + " heures d'absence au plus. Les réglages permettent d'exporter la partie, de régler le volume des sons ou de les "
                + "couper, de choisir un à un les sons à garder (particules, fusions, collisions, clics, onglets, le grondement de la matière noire qui grossit, de plus en plus vite et aigu avec son élan…), de faire sonner ou non ce que font les automatismes (coupé au départ), de régler ou couper la musique (composée par le jeu : elle change à chaque étape d'un univers, se resserre "
                + "pendant un défi, a son arpège dans chaque dimension et change de tonalité à chaque univers), de limiter les images par seconde ou de couper les effets visuels un par un ; la fenêtre ralentit d'elle-même quand "
                + "elle n'est pas au premier plan. Des thèmes et des notations s'y ouvrent en faisant des choses très précises."
                // Le chrome de la fenêtre : trois visuels, fond, onglets et cartes, chacun avec ses conditions.
                + (game.isSkinsUnlocked() ? " Le chrome de la fenêtre a aussi ses skins, choisis dans l'onglet Skins : le fond (Papier à une "
                        + "heure de jeu, Ardoise à 50 éléments découverts, Nuit étoilée à la galaxie formée, Terminal à 100 explosions, "
                        + "Plan d'architecte à 10 assemblages formés), les onglets (classeur au Big Bang débloqué, boutons physiques à dix heures "
                        + "de jeu, pastilles à l'univers 1 formé, rubans à l'univers 2 formé) et les cartes (fiche cartonnée à 100 fusions, "
                        + "tuile de verre avec le skin Cristal du Big Bang, carte à jouer aux dix défis réussis, étiquette à dix sondes "
                        + "revenues). Le fond n'habille que les marges, sous un voile sombre, et suit le thème choisi : le thème clair "
                        + "l'inverse." : "")
                // La fenêtre autour du jeu : notifications, panneaux, transition, fin, bouton de démarrage, curseur.
                + (game.isSkinsUnlocked() ? " Autour du jeu encore, dans l'onglet Skins : les notifications (Pense-bête, Télégramme, Bulle de BD, "
                        + "Ticket de caisse, Parchemin déroulé, à 20, 50, 100, 200 et 500 notifications reçues depuis l'ouverture du jeu), "
                        + "les panneaux comme celui-ci (Page de livre à cinq heures de jeu, Écran de cinéma à dix, Tableau d'affichage à "
                        + "vingt), le guide de transition entre univers et son rideau (Fondu au blanc, Page tournée, Diaphragme, Trou noir, un "
                        + "par univers formé), le bouton de démarrage d'une partie neuve (Interrupteur à la partie finie, Graine qu'on "
                        + "plante, Allumette et Détonateur à neuf, dix et onze univers) et le curseur (Main de verre, Étoile filante et sa "
                        + "traînée, Arrosoir, Loupe, Baguette : un succès d'un onglet différent chacun ; le curseur choisi se montre sur "
                        + "tous les onglets, sauf au-dessus d'un bouton, où la main du système reste)." : "")
                // Les thèmes et les notations nouveaux (réglages) ; les sons n'ont plus de skins depuis la 0.251.
                + " Les réglages comptent dix-neuf thèmes, dont douze à débloquer par une énigme (le thème Daltonien, d'accessibilité, "
                + "est libre), et quatorze notations, dont neuf à débloquer ; la notation Battements de cœur écrit les durées en battements, "
                + "un par seconde."));
        sections.add(new Section("Raccourcis clavier", shortcuts(settings)));
        sections.add(new Section("Crédits", "Le piano du miroir vient du Salamander Grand Piano V3, d'Alexander Holm, sous "
                + "licence Creative Commons Attribution 3.0 (creativecommons.org/licenses/by/3.0)."));
        return sections;
    }

    /** « (ou la touche R) » : la touche réglée pour réclamer un butin de sonde, rien si elle n'en a pas. */
    private static String claimKey(Settings settings) {
        KeyCode key = settings.shortcuts() ? settings.key(Shortcuts.Action.CLAIM) : null;
        return key == null ? "" : " (ou la touche " + Shortcuts.name(key) + ")";
    }

    /** La liste des raccourcis avec leurs touches du moment, un par ligne. */
    static String shortcuts(Settings settings) {
        if (!settings.shortcuts()) return "Les raccourcis sont coupés dans les réglages.";
        StringBuilder text = new StringBuilder();
        for (Shortcuts.Action action : Shortcuts.Action.values()) {
            KeyCode key = settings.key(action);
            if (text.length() > 0) text.append('\n');
            text.append(key == null ? "(aucune touche)" : Shortcuts.name(key)).append("  —  ").append(action.label());
        }
        text.append('\n').append(Detail.keyName(settings.detailKey())).append("  —  Afficher les détails")
                .append("\nLes touches se changent dans les réglages.");
        return text.toString();
    }

    /** « Proton : atomes par fusion ; … ; méson B : prix des générateurs divisé » : ce que renforce chaque hadron. */
    private static String hadronBonuses() {
        List<String> parts = new ArrayList<>();
        for (Hadron hadron : Hadron.values()) {
            parts.add(hadron.label() + " : " + hadron.bonus() + (hadron.lowersCost() ? ", divisé" : ""));
        }
        return String.join(" ; ", parts);
    }

    /** « 1,25 » : un nombre à deux décimales, à la française. */
    private static String hundredths(double value) { return String.format(Locale.ROOT, "%.2f", value); }

    /** « Mémoire des liaisons (1 000 gluons) : l'explosion garde … » : les paliers de gluons. */
    private static String gluonMilestones() {
        List<String> parts = new ArrayList<>();
        for (GluonMilestone milestone : GluonMilestone.values()) {
            String effect = milestone.effect();
            parts.add(milestone.label() + " (" + Format.whole(milestone.gluons()) + " gluons), "
                    + Character.toLowerCase(effect.charAt(0)) + effect.substring(1, effect.length() - 1));
        }
        return String.join(" ; ", parts);
    }

    /** Les touches des sept cercles de la boucle, dans l'ordre : « S, D, F, Espace, J, K, L ». */
    private static String loopKeys(Settings settings) {
        StringBuilder keys = new StringBuilder();
        for (int ring = 0; ring < Game.MAX_RINGS; ring++) {
            KeyCode key = settings.loopKey(ring);
            keys.append(ring == 0 ? "" : ", ").append(key == null ? "aucune" : Shortcuts.name(key));
        }
        return keys.toString();
    }
}
