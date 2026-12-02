package idle.ui.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import idle.ui.FxTestSupport;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Version 0.328 : la langue appliquée à la fenêtre, et le retour au français (JavaFX, sous xvfb en CI). */
class LangueFxTest {
    @BeforeAll
    static void setup() { FxTestSupport.start(); }

    @Test
    void laFenetreSeTraduitEtRevientAuFrancais() {
        FxTestSupport.fx(() -> {
            Label label = new Label("Réglages");
            Button button = new Button("Fermer");
            button.setTooltip(new Tooltip("Comment jouer"));
            TextField field = new TextField();
            field.setPromptText("Rechercher dans l'aide et le glossaire");
            Label hidden = new Label("Atome");
            VBox page = new VBox(hidden);
            page.setVisible(false);
            Button hiddenTab = new Button("Profil");
            hiddenTab.setVisible(false);
            VBox root = new VBox(label, button, field, page, hiddenTab);
            try {
                Lang.set(Lang.Language.EN);
                LangScene.apply(root);
                assertEquals("Settings", label.getText());
                assertEquals("Close", button.getText());
                assertEquals("How to play", button.getTooltip().getText());
                assertEquals("Search the help and glossary", field.getPromptText());
                assertEquals("Atome", hidden.getText(), "une page cachée attend d'être montrée");
                assertEquals("Profile", hiddenTab.getText(), "un onglet caché se traduit quand même");
                label.setText("Atomes (5)");
                LangScene.apply(root);
                assertEquals("Atoms (5)", label.getText(), "un texte réécrit par le jeu se retraduit");
                page.setVisible(true);
                LangScene.apply(root);
                assertEquals("Atom", hidden.getText());
                page.setVisible(false);
                Lang.set(Lang.Language.FR);
                LangScene.apply(root);
                assertEquals("Atomes (5)", label.getText(), "le français d'origine revient");
                assertEquals("Fermer", button.getText());
                assertEquals("Comment jouer", button.getTooltip().getText());
                assertEquals("Rechercher dans l'aide et le glossaire", field.getPromptText());
                assertEquals("Atome", hidden.getText(), "même caché");
                assertEquals("Profil", hiddenTab.getText());
            } finally {
                Lang.set(Lang.Language.FR);
            }
            return null;
        });
    }

    /** Version 0.330 : un texte posé seul et une bulle posée sur un nœud se traduisent ; ce qu'on tape, jamais. */
    @Test
    void lesTextesSeulsEtLesBullesPoseesSeTraduisent() {
        FxTestSupport.fx(() -> {
            Text text = new Text("Réglages");
            Pane zone = new Pane();
            Tooltip tip = new Tooltip("Comment jouer");
            Tooltip.install(zone, tip);
            TextField typed = new TextField("Réglages");
            VBox root = new VBox(text, zone, typed);
            try {
                Lang.set(Lang.Language.EN);
                LangScene.apply(root);
                assertEquals("Settings", text.getText());
                assertEquals("How to play", tip.getText());
                assertEquals("Réglages", typed.getText(), "ce qu'on tape reste tel quel");
                Lang.set(Lang.Language.FR);
                LangScene.apply(root);
                assertEquals("Réglages", text.getText());
                assertEquals("Comment jouer", tip.getText());
            } finally {
                Lang.set(Lang.Language.FR);
            }
            return null;
        });
    }
}
