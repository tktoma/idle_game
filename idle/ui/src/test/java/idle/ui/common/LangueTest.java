package idle.ui.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Version 0.328 : la langue. En français, rien ne change ; en anglais, le dictionnaire traduit les textes connus, les
 * modèles recopient leurs parties variables, et ce qui n'est pas traduit reste en français. Sans affichage JavaFX.
 * Version 0.330 : la traduction complète, parties variables traduites à leur tour et textes composés coupés à leurs
 * séparateurs.
 */
class LangueTest {
    @AfterEach
    void backToFrench() { Lang.set(Lang.Language.FR); }

    @Test
    void enFrancaisRienNeChange() {
        Lang.set(Lang.Language.FR);
        assertFalse(Lang.english());
        assertEquals("Réglages", Lang.tr("Réglages"));
        assertEquals("", Lang.tr(""));
    }

    @Test
    void enAnglaisLeDictionnaireTraduit() {
        Lang.set(Lang.Language.EN);
        assertTrue(Lang.english());
        assertEquals("Settings", Lang.tr("Réglages"));
        assertEquals("Atoms (1.23e45)", Lang.tr("Atomes (1.23e45)"), "un modèle recopie sa partie variable");
        assertEquals("Count all of it: 2 h 10 min", Lang.tr("Le compter en entier : 2 h 10 min"));
        assertEquals("Count all of it: 1 j 2 h (at most 24 h are replayed)",
                Lang.tr("Le compter en entier : 1 j 2 h (au plus 24 h sont rejouées)"), "le modèle le plus long d'abord");
        assertEquals("Collider and hadrons", Lang.tr("Collisionneur et hadrons"));
        assertEquals("Zzz qwerty.", Lang.tr("Zzz qwerty."), "l'inconnu reste tel quel");
        Lang.set(null);
        assertEquals(Lang.Language.FR, Lang.current(), "rien : le français");
    }

    /** Version 0.330 : une partie variable qui est elle-même un texte du jeu se traduit aussi. */
    @Test
    void lesPartiesVariablesSeTraduisentAussi() {
        Lang.set(Lang.Language.EN);
        assertEquals("Plan followed: Settings", Lang.tr("Plan suivi : Réglages"));
        assertEquals("Skin “Prism”", Lang.tr("Skin « Prisme »"));
        assertEquals("Plan followed: 12", Lang.tr("Plan suivi : 12"), "un nombre reste un nombre");
        assertEquals("✓ Dark matter challenges", Lang.tr("✓ Défis de matière noire"),
                "un modèle trop large (« {0} matière noire ») cède la place à une meilleure lecture");
        assertEquals("✓ The next Big Bang", Lang.tr("✓ Le prochain Big Bang"));
        assertEquals("Plan followed: Zorglub", Lang.tr("Plan suivi : Zorglub"), "un nom inconnu garde son modèle");
    }

    /** Version 0.330 : un texte assemblé de morceaux connus se traduit morceau par morceau. */
    @Test
    void unTexteComposeSeCoupeASesSeparateurs() {
        Lang.set(Lang.Language.EN);
        assertEquals("Settings\nCollider and hadrons", Lang.tr("Réglages\nCollisionneur et hadrons"));
        assertEquals("Settings · Collider and hadrons", Lang.tr("Réglages · Collisionneur et hadrons"));
        assertEquals("Settings: Zzz", Lang.tr("Réglages : Zzz"), "l'anglais colle ses deux points");
        assertEquals("Fewer frames means less computing and less battery. The settings on this page and the records are kept.",
                Lang.tr("Moins d'images, c'est moins de calcul et moins de batterie. "
                        + "Les réglages de cette page et les records sont gardés."), "deux phrases, chacune avec son point");
        assertEquals("(Settings)", Lang.tr("(Réglages)"), "la ponctuation autour se garde");
        assertEquals("Total bonus: ×2 (+1). The settings on this page and the records are kept",
                Lang.tr("Bonus cumulé : ×2 (+1). Les réglages de cette page et les records sont gardés"),
                "une phrase privée de son point se reconnaît");
    }

    /** Version 0.330 : au-delà de neuf parties variables, « {10} » et suivantes se recopient aussi. */
    @Test
    void lesModelesGardentPlusDeDixParties() {
        String french = "Toutes les {10} réussites, et {0} de plus";
        var template = Lang.template(french, "Every {10} successes, and {0} more");
        Matcher matcher = template.pattern().matcher("Toutes les 7 réussites, et 3 de plus");
        assertTrue(matcher.matches());
        assertEquals(List.of(10, 0), java.util.Arrays.stream(template.order()).boxed().toList());
        assertEquals(null, Lang.template("{0}e{1}", "{0}e{1}"), "sans mot à lui, un modèle reconnaîtrait tout");
        var glued = Lang.template("Taille : {0}{1}", "Size: {0}{1}");
        assertEquals(1, glued.order().length, "deux parties collées n'en font qu'une");
        assertEquals("Size: {0}", glued.english());
        assertEquals(null, Lang.template("Taille : {0}{1}", "Size: {1} {0}"), "collées en français, séparées en anglais : écarté");
        assertFalse(Lang.possible(template, "Toutes les 7 essais"), "un texte qui n'a pas ses morceaux fixes n'est pas essayé");
    }

    /** Version 0.330 : le signe d'état devant le nom d'une carte, les guillemets et les deux points se gardent à l'anglaise. */
    @Test
    void lesBordsSeGardentAlAnglaise() {
        Lang.set(Lang.Language.EN);
        assertEquals("○ Coupling", Lang.tr("○ Couplage"));
        assertEquals("ᛊ Coupling", Lang.tr("ᛊ Couplage"));
        assertEquals("“Coupling”", Lang.tr("« Couplage »"));
        assertEquals("Coupling:", Lang.tr("Couplage :"));
        assertEquals("+10 %", Lang.tr("+10 %"), "rien à traduire");
        assertEquals("Coupling (6)", Lang.tr("Couplage (6)"), "un compte au bout d'un nom");
        assertEquals("Profile", Lang.tr("Profil"));
        assertEquals("Profile", Lang.tr(Lang.tr("Profil")), "une traduction ne se retraduit pas");
        assertEquals("Profilage", Lang.tr("Profilage"), "un modèle ne coupe pas un mot");
        assertEquals("Coupling (3 / 10)", Lang.tr("Couplage (3 / 10)"));
        assertEquals("Next landmark: uranium nucleus (15 fm)", Lang.tr("Prochain repère : noyau d'uranium (15 fm)"));
        assertEquals("Examples: 1.23e7", Lang.tr("Exemples : 1.23e7"), "un début connu, des nombres ensuite");
        assertEquals("Examples: 1.23e7   ·   4.56e21", Lang.tr("Exemples : 1.23e7   ·   4.56e21"));
    }

    /** Version 0.330 : un long texte qu'aucun modèle ne reconnaît se traite vite, sans que les motifs s'emballent. */
    @Test
    void unLongTexteInconnuSeTraiteVite() {
        Lang.set(Lang.Language.EN);
        String unknown = "Zz ".repeat(400) + "matière " + "Qq ".repeat(400);
        long start = System.nanoTime();
        Lang.tr(unknown);
        assertTrue(System.nanoTime() - start < 2_000_000_000L, "moins de deux secondes");
    }

    /** Version 0.330 : un texte écrit par String.format se reconnaît comme un modèle. */
    @Test
    void lesFormatsDeviennentDesModeles() {
        String[] slots = Lang.slots("En ce moment : %.0f images · %d %%", "Right now: %.0f frames · %d %%");
        assertEquals("En ce moment : {0} images · {1} %", slots[0]);
        assertEquals("Right now: {0} frames · {1} %", slots[1]);
        assertEquals("Sans rien", Lang.slots("Sans rien", "Nothing")[0]);
        Lang.set(Lang.Language.EN);
        assertEquals("Right now: 56 frames per second · computing 2.7 ms per frame",
                Lang.tr("En ce moment : 56 images par seconde · calcul 2.7 ms par image"));
    }

    /** Version 0.331 : les textes que le jeu assemble à partir de ses données (noms, nombres, précisions). */
    @Test
    void lesTextesAssemblesSeTraduisent() {
        Lang.set(Lang.Language.EN);
        assertEquals("100 molecules created", Lang.tr("100 molécules créées"), "un nombre devant");
        assertEquals("Transition metals ×3", Lang.tr("Métaux de transition ×3"), "un nombre derrière");
        assertEquals("Atoms per fusion +200 %", Lang.tr("Atomes par fusion +200 %"));
        assertEquals("u  up: 113 062", Lang.tr("u  haut: 113 062"), "deux points collés, puis le nombre");
        assertEquals("Continuous growth (particles)", Lang.tr("Croissance continue (particules)"), "une précision entre parenthèses");
        assertEquals("or ✓ Rich fusion (atoms)", Lang.tr("ou ✓ Fusion riche (atomes)"), "un petit mot qui relie");
        assertEquals("Made of sandstone", Lang.tr("Fait de roche sableuse"), "un nom pris en minuscule");
        assertEquals("Sulfur dioxide SO₂", Lang.tr("Dioxyde de soufre SO₂"), "une molécule et sa formule");
        assertEquals("Press locked at 60 %: +0 % per second", Lang.tr("Appui verrouillé à 60 % : +0 % par seconde"),
                "un début de phrase qui finissait par ses deux points");
        assertEquals("Act 3: other assemblies", Lang.tr("Acte 3 : autres assemblages"));
        assertEquals("Act 3: bring together the matter of Galaxy", Lang.tr("Acte 3 : réunir la matière de Galaxie"));
        assertEquals("Step 9 of 9: line + plane + volume", Lang.tr("Étape 9 sur 9 : ligne + plan + volume"), "des mots joints par +");
        assertEquals("Saved 4.1 s ago. File: C:\\Users\\x\\essai.sav",
                Lang.tr("Sauvegardée il y a 4.1 s. Fichier : C:\\Users\\x\\essai.sav"), "un chemin de fichier se garde");
    }

    /** Version 0.331 : un texte qui ne change que par ses nombres reprend la traduction de sa forme. */
    @Test
    void unTexteQuiNeChangeQueParSesNombresSeTraduitVite() {
        Lang.set(Lang.Language.EN);
        assertEquals("Atoms per fusion +200 %", Lang.tr("Atomes par fusion +200 %"));
        assertEquals("Atoms per fusion +3.5e12 %", Lang.tr("Atomes par fusion +3.5e12 %"), "les nouveaux nombres à leur place");
        java.util.List<String> numbers = new java.util.ArrayList<>();
        String shape = Lang.shape("2 à 1 s, 3.5e7 particules", numbers);
        assertEquals(java.util.List.of("2", "1", "3.5e7"), numbers);
        assertFalse(shape.contains("2") || shape.contains("3.5e7"));
        assertEquals(java.util.List.of(), numbersOf("SO2 et H₂O"), "un chiffre collé à un mot n'est pas un nombre");
    }

    private static java.util.List<String> numbersOf(String text) {
        java.util.List<String> numbers = new java.util.ArrayList<>();
        Lang.shape(text, numbers);
        return numbers;
    }

    @Test
    void lesSeparateursDuDictionnaireSeLisent() {
        assertEquals("a\nb\tc", Lang.unescape("a\\nb\\tc"));
        assertEquals("rien", Lang.unescape("rien"));
    }

    @Test
    void leDictionnaireEstBienForme() throws Exception {
        Set<String> french = new HashSet<>();
        Pattern slot = Pattern.compile("\\{(\\d+)}");
        int entries = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Lang.class.getResourceAsStream("/idle/ui/lang/en.txt"), StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] parts = line.split("\t", -1);
                assertEquals(2, parts.length, "une tabulation : " + line);
                String fr = Lang.unescape(parts[0]);
                String en = Lang.unescape(parts[1]);
                assertFalse(fr.isBlank() || en.isBlank(), line);
                assertTrue(french.add(fr), "deux fois : " + fr);
                // Un morceau de phrase garde ses espaces de bord ; l'anglais n'en ajoute pas que le français n'a pas.
                if (en.startsWith(" ")) assertTrue(fr.startsWith(" "), "espace ajouté au début : " + line);
                if (en.endsWith(" ")) assertTrue(fr.endsWith(" ") || fr.endsWith("'"), "espace ajouté à la fin : " + line);
                Matcher in = slot.matcher(fr);
                while (in.find()) assertTrue(en.contains(in.group()), "la partie " + in.group() + " se recopie : " + line);
                entries++;
            }
        }
        assertTrue(Lang.size() >= entries, "chaque ligne compte (ses variantes sans espaces ni point en plus)");
        assertTrue(entries > 6000, "la traduction complète : " + entries);
    }
}
