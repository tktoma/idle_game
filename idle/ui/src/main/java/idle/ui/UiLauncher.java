package idle.ui;

import javafx.application.Application;

/**
 * Point d'entrée de l'interface pour le module {@code app}.
 *
 * <p>Le {@code main} du jeu ne doit pas être une classe qui hérite de {@link Application}, sinon Java refuse de
 * démarrer avec l'erreur « JavaFX runtime components are missing ». On passe donc par cette classe.
 *
 * <p>Version 0.337 : dans le jeu final ({@code -Didle.release=true}), les arguments {@code --test} et
 * {@code --test-ui} sont ignorés, et le fichier d'équilibrage n'est pas lu.
 */
public final class UiLauncher {
    public static void launch(String[] args) {
        boolean release = release();
        java.util.List<String> arguments = playerArguments(java.util.List.of(args), release);
        // Version 0.325 : les valeurs d'équilibrage se lisent avant que les règles du jeu ne prennent les leurs. Le
        // profil test UI, qui ne touche à aucun fichier, garde celles du jeu ; le jeu final aussi (version 0.337).
        if (!release && !arguments.contains("--test-ui")) idle.core.Balance.load(SaveStore.of(arguments).folder());
        Application.launch(GameApp.class, arguments.toArray(String[]::new));
    }

    /**
     * Version 0.337 : vrai dans le jeu final, construit par la tâche Gradle {@code jeuFinal} (son lanceur passe
     * {@code -Didle.release=true}).
     */
    static boolean release() { return Boolean.getBoolean("idle.release"); }

    /** Les arguments qui comptent pour le joueur, dans le jeu final : les profils de test et d'interface sont sans effet. */
    static final java.util.Set<String> TOOLS = java.util.Set.of("--test", "--test-ui");

    /**
     * Version 0.337 : les arguments du jeu ; dans le jeu final ({@code release}), sans ceux qui ouvrent les outils
     * de test ({@link #TOOLS}) : le panneau de triche, les bots, le profil test UI.
     */
    static java.util.List<String> playerArguments(java.util.List<String> arguments, boolean release) {
        return release ? arguments.stream().filter(argument -> !TOOLS.contains(argument)).toList() : arguments;
    }

    private UiLauncher() {}
}
