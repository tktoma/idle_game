package idle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import idle.ui.common.Lang;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Version 0.333 : les textes nouveaux de la course (continuer, reprendre, supprimer, les actes par univers) ont leur
 * version anglaise, assemblés comme le jeu les assemble. Sans affichage JavaFX.
 */
class CourseAnglaisTest {
    @AfterEach
    void backToFrench() { Lang.set(Lang.Language.FR); }

    @Test
    void lesRecordsParUniversSeTraduisent() {
        Lang.set(Lang.Language.EN);
        assertEquals("Universe of these records", Lang.tr("Univers de ces records"));
        assertEquals("Universe 3", Lang.tr("Univers 3"));
        assertEquals("Universe:", Lang.tr("Univers :"));
        assertEquals("See the times per universe", Lang.tr("Voir les temps par univers"));
        assertEquals("Hide the times per universe", Lang.tr("Cacher les temps par univers"));
        assertEquals("No record in universe 2 yet: the first one is set at the first fusion.",
                Lang.tr("Aucun record dans l'univers 2 pour l'instant : le premier s'inscrit à la première fusion."));
        assertEquals("3 steps have a record in universe 2.", Lang.tr("3 étapes ont un record dans l'univers 2."));
        assertEquals("1 step has a record in universe 1.", Lang.tr("1 étape a un record dans l'univers 1."));
        String next = Lang.tr("3 étapes ont un record dans l'univers 2. Prochaine : Première fusion, 1 min 30 s.");
        assertEquals(true, next.startsWith("3 steps have a record in universe 2. Next: ") && !next.contains("Première"), next);
        assertEquals("Achievements (12), this universe's step records (the next one will have its own), play time and statistics.",
                Lang.tr("Les succès (12), les records des étapes de cet univers (le suivant aura les siens), le temps de jeu et les statistiques."));
        for (String text : List.of(
                "Les temps des étapes sont les meilleurs de toutes les parties dans l'univers en cours : chaque univers a les siens, "
                        + "et la remise à zéro les garde. Les autres records valent depuis le début de la partie.",
                "Chaque étape datée (première fusion, première explosion, premier Big Bang… jusqu'à l'univers formé) se compare en "
                        + "direct à son record d'avant la course dans le même univers (chaque univers a ses records) : écart négatif "
                        + "en avance, positif en retard.")) {
            String english = Lang.tr(text);
            assertEquals(false, java.util.regex.Pattern.compile("\\b(univers|records des|étapes|partie|course)\\b").matcher(english).find(),
                    text + " → " + english);
        }
    }

    @Test
    void lesBoutonsEtLesMessagesDeLaCourseSeTraduisent() {
        Lang.set(Lang.Language.EN);
        Race.Act act = new Race.Act(2, 3);
        assertEquals("Start at act 3 of universe 2 (12 min 30 s)", Lang.tr("Commencer à l'acte 3 de l'univers 2 (12 min 30 s)"));
        assertEquals("Click again to start at act 3 of universe 2", Lang.tr("Cliquer encore pour commencer à l'acte 3 de l'univers 2"));
        assertEquals("Start from zero", Lang.tr("Commencer de zéro"));
        assertEquals("Or from your best time at an act:", Lang.tr("Ou depuis votre meilleur temps à un acte :"));
        assertEquals("Continue this race (2 h 30 min)", Lang.tr("Continuer cette course (2 h 30 min)"));
        assertEquals("Resume at act 1 of universe 4 (3 h 05 min)", Lang.tr("Reprendre à l'acte 1 de l'univers 4 (3 h 05 min)"));
        assertEquals("Click again to resume at act 1 of universe 4", Lang.tr("Cliquer encore pour reprendre à l'acte 1 de l'univers 4"));
        assertEquals("Delete this race", Lang.tr("Supprimer cette course"));
        assertEquals("Click again to delete", Lang.tr("Cliquer encore pour supprimer"));
        assertEquals("Click again to continue", Lang.tr("Cliquer encore pour continuer"));
        assertEquals("Race deleted.", Lang.tr("Course effacée."));
        for (String text : List.of(
                "La course commence à " + act.label() + ", au chrono de son meilleur temps : votre partie est mise de côté, intacte.",
                "La course commence à " + act.label() + ", au chrono de cette course-là : votre partie est mise de côté, intacte.",
                "La course reprend où vous l'aviez quittée, chrono compris : votre partie est mise de côté, intacte.",
                "La course n'a pas commencé : la sauvegarde de " + act.label() + " ne se relit pas.",
                "Meilleur temps à " + act.label() + " : 12 min 30 s. La partie de cet instant est gardée : une course pourra partir de là.",
                "Reprend la partie de votre meilleure arrivée à " + act.label() + ", chrono à 12 min 30 s.",
                "Une course nouvelle, depuis la partie de cette course à " + act.label() + ", chrono à 12 min 30 s. Cette course-ci reste dans l'historique.",
                "Reprend cette course là où vous l'avez quittée, chrono compris, contre ses temps à battre d'alors. Votre partie est mise de côté, intacte.",
                "Efface la course de l'historique, et ses parties gardées. Les meilleurs temps aux actes restent.",
                "Cette course date d'avant la version 0.333 : sa partie n'a pas été gardée, elle ne peut ni continuer ni reprendre.")) {
            String english = Lang.tr(text);
            assertEquals(false, java.util.regex.Pattern.compile("\\b(course|partie|acte|univers|sauvegarde|temps|gardée|la|le|de)\\b")
                    .matcher(english).find(), text + " → " + english);
        }
        assertEquals("The race starts at act 3 of universe 2, at the chrono of its best time: your game is set aside, untouched.",
                Lang.tr("La course commence à " + act.label() + ", au chrono de son meilleur temps : votre partie est mise de côté, intacte."));
        assertEquals("The history is full (30 races): the new race will replace one, deleted with its kept games when you leave the new one. Which one?",
                Lang.tr("L'historique est plein (" + Race.MAX_RUNS + " courses) : la nouvelle course en remplacera une, effacée avec ses "
                        + "parties gardées quand vous quitterez la nouvelle. Laquelle ?"));
        assertEquals("Click again to replace this race", Lang.tr("Cliquer encore pour remplacer cette course"));
        assertEquals("Cancel", Lang.tr("Annuler"));
        assertEquals("30/11 12:56 · 25 min 00 s · finished · replaced when you leave the race",
                Lang.tr("30/11 12:56 · 25 min 00 s · finie · remplacée quand vous quitterez la course"));
        assertEquals("The new race will take its place in the history when you leave it; this one will be deleted, with its kept games.",
                Lang.tr("La nouvelle course prendra sa place dans l'historique quand vous la quitterez ; celle-ci sera effacée, avec ses parties gardées."));
        Race.Run run = new Race.Run(1_000, 2_000, 400, false, act, List.of());
        String line = Lang.tr(RacePage.runLine(run, false));
        assertEquals(true, line.endsWith(" · from act 3 of universe 2"), line);
    }
}
