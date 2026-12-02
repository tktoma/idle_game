package idle.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import idle.core.math.BigNum;
import idle.core.upgrades.Upgrades;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Version 0.325 : les valeurs d'équilibrage d'un fichier lu au lancement. Sans fichier, les règles gardent les
 * valeurs du jeu ; le fichier se lit sans rien casser, chaque ligne ignorée dit pourquoi ; le modèle liste tout.
 * Les essais ne chargent jamais de fichier : ils lisent ({@link Balance#parse}) sans toucher au jeu.
 */
class EquilibrageFichierTest {
    @Test
    void sansFichierLesReglesGardentLeursValeurs() {
        assertTrue(Balance.changed().isEmpty());
        assertEquals(12, GameBase.TEMPO);
        assertEquals(BigNum.of(1, 45000), GameBase.BIG_BANG_PARTICLES);
        assertEquals(90000, GameBase.EARLY_UNIVERSE_BIG_BANG_EXPONENTS[0]);
        assertEquals(75000, GameBase.EARLY_UNIVERSE_BIG_BANG_EXPONENTS[1]);
        assertEquals(28 * 60, GameBase.BIG_BANG_CALM_SECONDS);
        assertEquals(BigNum.of(10_000), GameBase.FIRST_BIG_BANG_DARK_MATTER);
        assertEquals(0.10, Game.OFFLINE_RATE_PARTICLES);
        assertEquals(24 * 3600, Absence.MAX_SECONDS);
        assertEquals(10_000, GameBigBang.SPACE_DAMPING_START);
        assertEquals(1e15, GameCollider.SUPERMASSIVE_ENERGY);
        assertEquals(1.5, GameCollider.CHAIN_SPACE_STEP);
        assertEquals(0.002, GameVoid.VOID_DECAY);
        assertEquals(25, Upgrades.SPEED_MILESTONE_EVERY);
        for (Balance.Knob knob : Balance.Knob.values()) assertEquals(knob.standard(), knob.value(), knob.key());
    }

    @Test
    void chaqueReglageAUnNomAUnePhraseEtUneValeurAcceptee() {
        Set<String> keys = new HashSet<>();
        for (Balance.Knob knob : Balance.Knob.values()) {
            assertTrue(keys.add(knob.key()), "deux fois : " + knob.key());
            assertTrue(knob.key().matches("[a-z0-9_.]+"), "sans accent ni espace : " + knob.key());
            assertTrue(!knob.description().isBlank() && !knob.description().endsWith("."), knob.key());
            assertNull(Balance.refusal(knob, knob.standard()), "la valeur du jeu est acceptée : " + knob.key());
            assertEquals(knob, Balance.byKey(knob.key()));
        }
    }

    @Test
    void leFichierSeLitEtCeQuiEstIgnoreDitPourquoi() {
        Properties file = new Properties();
        file.setProperty("rythme", "15");
        file.setProperty(" vide.fonte ", "0.001");
        file.setProperty("inconnu.reglage", "3");
        file.setProperty("anomalies.vent_facteur", "0,5");
        file.setProperty("absence.part_debut", "2");
        file.setProperty("vitesse.palier_tous_les", "12.5");
        file.setProperty("big_bang.matiere_noire", "-1");
        file.setProperty("chaine.particules", "0.5");
        List<String> report = new ArrayList<>();
        Map<Balance.Knob, Double> changed = Balance.parse(file, report);
        assertEquals(Map.of(Balance.Knob.TEMPO, 15.0, Balance.Knob.VOID_DECAY, 0.001), changed);
        String all = String.join("\n", report);
        assertTrue(all.contains("rythme : 12 → 15"), all);
        assertTrue(all.contains("« inconnu.reglage » n'est pas un réglage connu"), all);
        assertTrue(all.contains("n'est pas un nombre (le point pour les décimales)"), all);
        assertTrue(all.contains("est une part, au plus 1"), all);
        assertTrue(all.contains("doit être un nombre entier"), all);
        assertTrue(all.contains("doit être plus grand que zéro"), all);
        assertTrue(all.contains("est un facteur, au moins 1"), all);
        assertTrue(Balance.changed().isEmpty(), "lire ne change rien au jeu");
    }

    @Test
    void leModeleListeToutEnCommentaire() throws Exception {
        String template = Balance.template();
        for (Balance.Knob knob : Balance.Knob.values()) {
            assertTrue(template.contains("# " + knob.key() + " = " + Balance.number(knob.standard())), knob.key());
        }
        Properties read = new Properties();
        read.load(new java.io.StringReader(template));
        assertTrue(read.isEmpty(), "tout en commentaire : copié tel quel, le modèle ne change rien");
        assertEquals("0.002", Balance.number(0.002));
        assertEquals("2.8", Balance.number(2.8));
        assertEquals("1000000000000", Balance.number(1e12));
    }

    @Test
    void unFichierQuiArriveApresLesReglesNeChangeRien() throws Exception {
        assertEquals(12, Balance.Knob.TEMPO.value(), "les règles ont lu leurs valeurs");
        Path folder = Files.createTempDirectory("equilibrage");
        Files.writeString(folder.resolve(Balance.FILE), "rythme = 99\n");
        Balance.load(folder);
        assertTrue(Balance.changed().isEmpty(), "trop tard : les valeurs du jeu restent");
        assertTrue(String.join("\n", Balance.report()).contains("chargé trop tard"));
        assertEquals(12, GameBase.TEMPO);
    }

    @Test
    void chargeAvantLesReglesLeFichierLesChange() throws Exception {
        // Une JVM neuve, comme l'application : le fichier se charge avant que les règles ne lisent leurs valeurs.
        Path folder = Files.createTempDirectory("equilibrage");
        Files.writeString(folder.resolve(Balance.FILE), "# un essai\nrythme = 24\nvitesse.palier_tous_les = 10\nvide.fonte = abc\n");
        Process child = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), Child.class.getName(), folder.toString())
                .redirectErrorStream(true).start();
        String out = new String(child.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(0, child.waitFor(), out);
        assertTrue(out.contains("TEMPO=24.0"), out);
        assertTrue(out.contains("PALIER=10"), out);
        assertTrue(out.contains("FONTE=0.002"), "valeur illisible : celle du jeu reste : " + out);
        assertTrue(out.contains("n'est pas un nombre"), out);
        assertTrue(Files.readString(folder.resolve(Balance.TEMPLATE)).contains("# rythme = 12"), "le modèle est écrit");
    }

    /** La JVM neuve de l'essai : charge le dossier, puis montre ce que les règles ont pris. */
    static final class Child {
        public static void main(String[] args) {
            Balance.load(Path.of(args[0]));
            System.out.println("TEMPO=" + GameBase.TEMPO);
            System.out.println("PALIER=" + Upgrades.SPEED_MILESTONE_EVERY);
            System.out.println("FONTE=" + GameVoid.VOID_DECAY);
            Balance.report().forEach(System.out::println);
        }
    }
}
