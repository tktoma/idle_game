package idle.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.Game;
import idle.core.history.Pace;
import idle.core.history.PurchaseHistory;
import idle.ui.atoms.AtomsPage;
import idle.ui.automation.AutomationPage;
import idle.ui.bigbang.BigBangPage;
import idle.ui.collider.ColliderPage;
import idle.ui.common.Lang;
import idle.ui.darkmatter.DarkMatterPage;
import idle.ui.hadrons.HadronsPage;
import idle.ui.pages.AchievementsPage;
import idle.ui.pages.ProfilePage;
import idle.ui.pages.SettingsPage;
import idle.ui.pages.SkinsPage;
import idle.ui.pages.StatsPage;
import idle.ui.universe.DimensionWindow;
import idle.ui.universe.UniversePage;
import idle.ui.vacuum.VoidPage;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Version 0.330 : en anglais, il ne reste rien de français. Chaque page se construit sur une partie avancée et se remet
 * à jour, puis chaque texte qu'elle montre (étiquette, texte seul, bulle, invite) passe par la traduction : ce qui en
 * sort ne doit plus avoir l'air français (accents, petits mots). Pages cachées comprises. Version 0.331 : aussi sur la
 * partie la plus chargée du profil test UI, chaque sous-onglet ouvert tour à tour.
 */
class PagesEnAnglaisTest {
    @BeforeAll
    static void setup() { FxTestSupport.start(); }

    /** Ce qui trahit le français : une lettre accentuée, ou un de ses petits mots. */
    static final Pattern FRENCH = Pattern.compile(
            "[éèêàùçôîœÉÈÊÀ]|\\b(le|la|les|des|du|de|et|une|pour|avec|sans|dans|sur|est|qui|que|aux|vous|chaque|encore|"
                    + "fois|plus|moins|partie|matière|noire|libres|par|en|au|ce|ses|il|ils|elle|elles|ou|sont|leur|leurs|tout|toute|"
                    + "tous|toutes|aussi|ici|quand|comme|mais|donc|vers|sous|entre|depuis|pendant|seul|seule|chacune|chacun)\\b|\\b(Le|Les|Des|Une|Pour|Avec|Sans|Dans|Chaque)\\b");

    /**
     * Ce qui reste en français exprès : le nom du français, le réglage de la langue écrit dans les deux, et les notes de
     * version de l'aide (« 0.330 · … »), qui viendront à leur tour.
     */
    static final Pattern KEPT = Pattern.compile("^(Français|Choisissez la langue du jeu\\.|Choose the game's language|\\d\\.\\d{3}\\W)");

    @Test
    void aucunePageNeGardeDuFrancais() throws Exception {
        // Deux parties : une avancée ordinaire, et la plus chargée que le profil test UI sait faire (tout ouvert, tout
        // rempli) ; chaque page s'y affiche sous-onglet par sous-onglet, en anglais, et ses dessins se font : chaque texte
        // demandé à la traduction est relevé, comme ce que la fenêtre montre à la fin.
        Set<String> asked = java.util.Collections.synchronizedSet(new LinkedHashSet<>());
        Set<String> shown = new LinkedHashSet<>();
        try {
            Lang.set(Lang.Language.EN);
            Lang.listen(asked::add);
            for (int heavy = 0; heavy < 2; heavy++) {
                boolean loaded = heavy == 1;
                shown.addAll(FxTestSupport.fx(() -> shownTexts(loaded)));
            }
            Lang.listen(null);
            // Pour compléter le dictionnaire : -Didle.asked=fichier y écrit chaque texte demandé, un par ligne.
            String dump = System.getProperty("idle.asked");
            if (dump != null) {
                java.nio.file.Files.write(java.nio.file.Path.of(dump),
                        asked.stream().map(text -> text.replace("\n", "\\n")).toList(), java.nio.charset.StandardCharsets.UTF_8);
            }
            List<String> left = new ArrayList<>();
            Set<String> seen = new java.util.HashSet<>();
            for (String text : new ArrayList<>(asked)) {
                if (KEPT.matcher(text).find()) continue;
                String english = Lang.tr(text);
                if (FRENCH.matcher(english).find() && seen.add(english)) {
                    left.add(text.replace("\n", "⏎") + "  =>  " + english.replace("\n", "⏎"));
                }
            }
            for (String text : shown) {
                if (KEPT.matcher(text).find() || seen.contains(text)) continue;
                // Un texte d'une page cachée se traduit quand elle se montre : c'est sa traduction qui compte.
                String english = Lang.tr(text);
                if (FRENCH.matcher(english).find() && seen.add(english)) {
                    left.add("(affiché) " + text.replace("\n", "⏎") + "  =>  " + english.replace("\n", "⏎"));
                }
            }
            java.io.PrintStream out = new java.io.PrintStream(System.out, true, java.nio.charset.StandardCharsets.UTF_8);
            left.forEach(line -> out.println("RESTE " + line));
            assertTrue(left.size() <= 0, left.size() + " textes restent en français, dont : "
                    + String.join(" | ", left.subList(0, Math.min(5, left.size()))));
        } finally {
            Lang.listen(null);
            Lang.set(Lang.Language.FR);
        }
    }

    /** Les textes que montrent toutes les pages sur cette partie, chaque sous-onglet ouvert tour à tour. */
    private static Set<String> shownTexts(boolean loaded) throws Exception {
        Game game = new Game();
        game.start();
        if (loaded) {
            UiTestPlan.prepare(game);
            TestActions act = new TestActions(game);
            act.grantAchievements();
            act.fillTree();
            act.completeAllChallenges();
            act.allBangChallenges();
            act.maxAutomations();
            act.fillTable(true);
            act.seedUpgrades(true);
            act.colliderUpgrades(true);
            act.voidUpgrades(true);
            act.spaceUpgrades();
            act.openFinalChallenge();
        } else {
            game.testFormUniverse();
            game.testAddUniverse();
            game.state().setSkinsOpen(true);
        }
        game.tick(1);
        game.tick(1);
        Settings settings = Settings.load(new NotificationsEtSignesTest.MemoryPreferences());
        List<Object> pages = List.of(new AtomsPage(game, settings), new AutomationPage(game), new DarkMatterPage(game),
                new ColliderPage(game), new BigBangPage(game), new UniversePage(game), new VoidPage(game),
                new HadronsPage(game), new DimensionWindow(game, settings::freeCamera, settings::setFreeCamera),
                new AchievementsPage(game), new StatsPage(game, new PurchaseHistory(), new Pace()),
                new ProfilePage(game, () -> null),
                new SettingsPage(settings, () -> { }, () -> { }, NotificationsEtSignesPageTest.saves()),
                new SkinsPage(game), new HelpPane(game, settings));
        Set<String> shown = new LinkedHashSet<>();
        for (Object page : pages) {
            new javafx.scene.Scene((Parent) page, 1400, 900);
            ((Parent) page).applyCss();
            ((Parent) page).layout();
            if (page instanceof DimensionWindow window) {
                for (idle.ui.universe.Dimension dimension : idle.ui.universe.Dimension.values()) {
                    try {
                        window.open(dimension);
                    } catch (RuntimeException closed) {
                        continue; // une dimension pas encore ouverte
                    }
                    frames(page);
                    collect(window, shown);
                }
                continue;
            }
            refresh(page);
            frames(page);
            collect((Node) page, shown);
            List<javafx.scene.control.Button> tabs = new ArrayList<>();
            subTabs((Node) page, tabs);
            for (javafx.scene.control.Button tab : tabs) {
                tab.fire();
                refresh(page);
                frames(page);
                collect((Node) page, shown);
            }

        }
        return shown;
    }

    /** Fait jouer quelques images à la page : ses dessins écrivent leurs textes. */
    private static void frames(Object page) {
        ((Parent) page).layout();
        for (int k = 0; k < 3; k++) {
            for (java.lang.reflect.Method method : page.getClass().getMethods()) {
                if (!method.getName().equals("frame") && !method.getName().startsWith("animate")) continue;
                Class<?>[] types = method.getParameterTypes();
                Object[] args = new Object[types.length];
                boolean ok = true;
                for (int i = 0; i < types.length; i++) {
                    if (types[i] == double.class) args[i] = i == 0 ? 0.05 : 900.0;
                    else if (types[i] == boolean.class) args[i] = true;
                    else ok = false;
                }
                if (!ok) continue;
                try {
                    method.invoke(page, args);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // une image qui ne se joue pas hors du jeu : la suite se relève quand même
                }
            }
        }
        idle.ui.common.LangScene.apply((Node) page);
    }

    private static void refresh(Object page) throws Exception {
        try {
            page.getClass().getMethod("refresh").invoke(page);
        } catch (NoSuchMethodException none) {
            // une page sans mise à jour se montre telle qu'elle est construite
        }
    }

    /** Les sous-onglets d'une page : des boutons au style de {@code SubTabs}, soulignés quand ils sont choisis. */
    private static void subTabs(Node node, List<javafx.scene.control.Button> into) {
        if (node instanceof javafx.scene.control.Button button && button.getStyle() != null
                && button.getStyle().contains("-fx-cursor: hand;") && button.getStyle().contains("-fx-padding: 6 ")
                && button.getStyle().contains("-fx-border-color: transparent")) into.add(button);
        if (node instanceof Parent parent) for (Node child : parent.getChildrenUnmodifiable()) subTabs(child, into);
    }

    private static void collect(Node node, Set<String> into) {
        if (node instanceof Labeled labeled) add(labeled.getText(), into);
        if (node instanceof Text text && !"LabeledText".equals(text.getClass().getSimpleName())) add(text.getText(), into);
        if (node instanceof Control control && control.getTooltip() != null) add(control.getTooltip().getText(), into);
        if (node.hasProperties() && node.getProperties().get("javafx.scene.control.Tooltip") instanceof Tooltip tip) {
            add(tip.getText(), into);
        }
        if (node instanceof TextInputControl input) {
            add(input.getPromptText(), into);
            return;
        }
        if (node instanceof Parent parent) for (Node child : parent.getChildrenUnmodifiable()) collect(child, into);
    }

    private static void add(String text, Set<String> into) {
        if (text != null && !text.isBlank()) into.add(text);
    }
}
