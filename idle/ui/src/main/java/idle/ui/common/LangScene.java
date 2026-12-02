package idle.ui.common;

import java.util.Map;
import java.util.WeakHashMap;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.text.Text;
import javafx.util.StringConverter;

/**
 * Version 0.328 : la langue appliquée à la fenêtre. Après chaque rafraîchissement, chaque texte affiché (étiquette,
 * bouton, bulle, invite d'un champ, et depuis la version 0.330 texte posé seul) passe par {@link Lang#tr}. Le texte
 * français d'origine est gardé à côté : un texte que le jeu réécrit est retraduit, et le retour au français rend l'original. Les pages n'ont rien à savoir de la langue.
 */
public final class LangScene {
    private LangScene() {}

    /** Pour chaque texte traduit : le français d'origine, et ce qui est affiché. */
    private static final Map<Object, String[]> TEXTS = new WeakHashMap<>();
    private static final Map<Object, String[]> PROMPTS = new WeakHashMap<>();
    /**
     * Version 0.330 : ce qu'affichent les menus déroulants (leur liste s'ouvre dans une fenêtre à part, que la passe ne
     * voit pas) : chaque choix, gardé en français, s'écrit dans la langue choisie.
     */
    public static StringConverter<String> converter() {
        return new StringConverter<>() {
            @Override
            public String toString(String french) { return Lang.tr(french); }

            @Override
            public String fromString(String shown) { return shown; }
        };
    }

    /** La clé sous laquelle {@code Tooltip.install} range la bulle d'un nœud. */
    private static final String INSTALLED = "javafx.scene.control.Tooltip";
    /** La langue de la dernière passe : une passe en français ne sert qu'à rendre les originaux, une fois. */
    private static Lang.Language applied = Lang.Language.FR;

    /** Traduit tout ce qui est sous ce nœud, dans la langue choisie. Rien à faire en français si rien n'a été traduit. */
    public static void apply(Node root) {
        if (root == null) return;
        if (!Lang.english() && applied == Lang.Language.FR) return;
        walk(root, Lang.english(), false);
        applied = Lang.current();
        if (!Lang.english()) {
            TEXTS.clear();
            PROMPTS.clear();
        }
    }

    private static void walk(Node node, boolean shownOnly, boolean typed) {
        // En anglais, une page ou un panneau caché (les autres onglets, les panneaux fermés) attend d'être montré : la
        // passe reste courte. Un bouton ou une étiquette caché se traduit quand même (un onglet qui reparaît le fait
        // déjà traduit). Le retour au français passe partout, une fois : rien ne garde son anglais.
        if (shownOnly && !node.isVisible() && !(node instanceof Control)) return;
        if (node instanceof Labeled labeled) {
            String shown = shown(TEXTS, labeled, labeled.getText());
            if (shown != null) labeled.setText(idle.ui.common.Lang.tr(shown));
        }
        Tooltip tip = node instanceof Control control ? control.getTooltip() : null;
        // Une bulle posée sur un nœud qui n'est pas un contrôle (Tooltip.install) est rangée dans ses propriétés.
        if (tip == null && node.hasProperties() && node.getProperties().get(INSTALLED) instanceof Tooltip installed) tip = installed;
        if (tip != null && !tip.textProperty().isBound()) {
            String shown = shown(TEXTS, tip, tip.getText());
            if (shown != null) tip.setText(idle.ui.common.Lang.tr(shown));
        }
        // Version 0.330 : un texte posé seul (Text) se traduit aussi, sauf celui qu'une étiquette affiche pour elle
        // (il suit son texte) et ce qu'on tape dans un champ.
        if (node instanceof Text text && !typed && !text.textProperty().isBound()
                && !"LabeledText".equals(text.getClass().getSimpleName())) {
            String shown = shown(TEXTS, text, text.getText());
            if (shown != null) text.setText(idle.ui.common.Lang.tr(shown));
        }
        if (node instanceof TextInputControl input) {
            String shown = shown(PROMPTS, input, input.getPromptText());
            if (shown != null) input.setPromptText(shown);
        }
        if (node instanceof Parent parent) {
            boolean inside = typed || node instanceof TextInputControl;
            for (Node child : parent.getChildrenUnmodifiable()) walk(child, shownOnly, inside);
        }
    }

    /**
     * Ce que ce texte doit devenir, ou {@code null} s'il est déjà bon. Un texte qui n'est pas celui affiché la dernière
     * fois est un nouvel original, écrit par le jeu en français.
     */
    static String shown(Map<Object, String[]> memory, Object owner, String now) {
        if (now == null || now.isEmpty()) return null;
        String[] memo = memory.get(owner);
        if (memo != null && now.equals(memo[1])) {
            if (Lang.english()) return null;
            return memo[0].equals(now) ? null : memo[0];
        }
        String target = Lang.tr(now);
        memory.put(owner, new String[] {now, target});
        return target.equals(now) ? null : target;
    }
}
