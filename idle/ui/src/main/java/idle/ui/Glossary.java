package idle.ui;

import idle.core.Game;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Version 0.324 : le petit glossaire de l'aide, un mot du jeu et sa définition en une phrase. Comme l'aide, il ne
 * nomme que ce que la partie a déjà montré : chaque mot attend l'étape qui l'ouvre. Sans JavaFX.
 */
final class Glossary {
    private Glossary() {}

    /**
     * Un mot du glossaire.
     *
     * @param term       le mot
     * @param definition ce qu'il veut dire, en une phrase
     * @param shown      si la partie l'a déjà montré
     */
    record Entry(String term, String definition, Predicate<Game> shown) {
    }

    private static final Predicate<Game> ALWAYS = game -> true;
    private static final Predicate<Game> ATOMS = game -> game.state().totalAtoms().sign() > 0
            || game.isDarkMatterUnlocked() || game.isBigBangUnlocked() || game.universes() > 0;
    private static final Predicate<Game> TABLE = game -> game.isPeriodicTableUnlocked() || Seen.EXPLOSION.in(game);

    /** Tous les mots, dans l'ordre où la partie les fait découvrir. */
    static final List<Entry> ENTRIES = List.of(
            new Entry("Particule", "La première ressource : les générateurs la créent, elle paie les améliorations de l'onglet Particules.", ALWAYS),
            new Entry("Générateur", "Il crée des particules ; réunis au complet, les générateurs fusionnent en atomes.", ALWAYS),
            new Entry("Palier de vitesse", "Tous les 25 niveaux de « Vitesse de création », les particules de chaque création sont multipliées.", ALWAYS),
            new Entry("Couplage", "Chaque générateur renforce les autres : plus il y en a, plus chaque niveau compte.", ALWAYS),
            new Entry("Fusion", "Les générateurs réunis donnent des atomes ; il n'en reste qu'un et les particules repartent de zéro.", ALWAYS),
            new Entry("Absence", "Le temps passé jeu fermé : une part en est rejouée au retour, avec un bilan.", ALWAYS),
            new Entry("Atome", "La ressource de la fusion : elle paie des améliorations que la fusion ne reprend pas.", ATOMS),
            new Entry("Automatisme", "Acheté une fois, il achète ou fusionne à votre place ; il se coupe d'un clic.", TABLE),
            new Entry("Élément", "Ce que donne une synthèse dans le tableau périodique : chacun apporte un bonus, ses exemplaires le renforcent.", TABLE),
            new Entry("Ensemble", "Une famille d'éléments réunie : un bonus de plus.", TABLE),
            new Entry("Explosion", "Elle remet toute la matière à zéro et laisse de la matière noire.", Seen.EXPLOSION::in),
            new Entry("Matière noire", "Ce que laisse l'explosion : elle grossit quand on tient le clic sur son point, et paie son arbre.", Seen.EXPLOSION::in),
            new Entry("Bifurcation", "Deux voies côte à côte dans l'arbre de matière noire : prendre l'une ferme l'autre jusqu'au prochain Big Bang.", Seen.EXPLOSION::in),
            new Entry("Voie de présence", "Le côté gauche d'une bifurcation, le plus fort quand on joue.", Seen.EXPLOSION::in),
            new Entry("Voie d'absence", "Le côté droit d'une bifurcation, plus lent, qui rend plus du temps passé jeu fermé.", Seen.EXPLOSION::in),
            new Entry("Défi", "Une partie sous contrainte, avec une récompense qui reste.", Seen.EXPLOSION::in),
            new Entry("Collisionneur", "L'onglet que ni l'explosion ni le Big Bang ne remettent à zéro : ses faisceaux croisés donnent de l'énergie.", Seen.COLLIDER::in),
            new Entry("Quark", "Ce que sort parfois un croisement des faisceaux : il paie la chaîne du collisionneur.", Seen.COLLIDER::in),
            new Entry("Big Bang", "Il remet la partie à zéro comme une explosion et efface la matière noire en réserve ; il ouvre l'expansion.", Seen.BIG_BANG::in),
            new Entry("Espace", "Ce que l'expansion fait grandir : les molécules en prennent pour se créer.", Seen.BIG_BANG::in),
            new Entry("Molécule", "Elle se crée avec des éléments et de l'espace libre, et reste d'un Big Bang à l'autre.", Seen.BIG_BANG::in),
            new Entry("Sorte rassemblée", "Une sorte de molécule réunie en assez d'exemplaires : les assemblages et l'univers en demandent.", Seen.BIG_BANG::in),
            new Entry("Astre", "Ce que forment les assemblages ; il mûrit avant de compter en entier.", Seen.BIG_BANG::in),
            new Entry("Comète", "Elle traverse l'expansion de temps en temps : la saisir double l'espace créé un moment.", Seen.BIG_BANG::in),
            new Entry("Liste de courses", "Ce qu'il manque pour le prochain pas du troisième acte, avec un bouton par ligne.", Seen.BIG_BANG::in),
            new Entry("Sonde", "Envoyée en voyage, elle revient avec un butin d'éléments, d'espace et d'échantillons.", Seen.PROBES::in),
            new Entry("Système solaire", "Une étoile mûre, ses planètes et ses lunes ; l'harmonie de leur rangement renforce tout.", Seen.SYSTEMS::in),
            new Entry("Galaxie", "Elle réunit les astres et multiplie tout.", Seen.GALAXY::in),
            new Entry("Univers", "Formé au bout du troisième acte, il fait le bilan de la partie et ouvre le suivant.", Seen.UNIVERSE::in),
            new Entry("Dimension", "Un mini-jeu de l'onglet Univers, un par univers, avec ses propres éclats.", Seen.UNIVERSE::in),
            new Entry("Éclat", "La ressource d'une dimension : elle paie les améliorations de la graine.", Seen.UNIVERSE::in),
            new Entry("Graine", "Elle s'arrose à l'arrosoir ; chacun de ses paliers ouvre un univers.", Seen.UNIVERSE::in),
            new Entry("Chrono", "Il garde le temps de côté pour le rendre plus tard en accéléré.", Seen.CHRONO::in),
            new Entry("Vide", "Le collisionneur y fait naître des paires de particules qui donnent de l'énergie du vide.", Seen.VOID::in),
            new Entry("Énergie du vide", "Elle fond un peu chaque seconde et paie les améliorations du vide, puis les bulles de l'arbre.", Seen.VOID::in),
            new Entry("Hadron", "Des quarks liés (proton, neutron, puis particules exotiques) : chaque sorte renforce une grandeur.", Seen.HADRONS::in),
            new Entry("Gluon", "Chaque quark lié en compte un ; leurs paliers agissent dès qu'ils sont atteints.", Seen.HADRONS::in),
            new Entry("Course", "Une partie neuve chrono en main, à côté de la vôtre, chaque étape comparée à son record.", Game::isGameFinished));

    /** Les mots que cette partie a déjà montrés. */
    static List<Entry> shown(Game game) {
        List<Entry> shown = new ArrayList<>();
        for (Entry entry : ENTRIES) if (entry.shown().test(game)) shown.add(entry);
        return shown;
    }
}
