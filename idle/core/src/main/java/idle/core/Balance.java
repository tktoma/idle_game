package idle.core;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Version 0.325 : les valeurs d'équilibrage qu'un fichier peut changer sans recompiler, lues une fois au lancement.
 *
 * <p>Chaque réglage ({@link Knob}) a un nom, une valeur par défaut (celle du jeu) et une phrase qui dit ce qu'il fait.
 * Les règles ({@link Game} et ses parents) lisent leurs constantes ici : sans fichier, rien ne change, et les tests
 * comme les bots jouent toujours avec les valeurs par défaut (seule l'application charge le fichier).
 *
 * <p>Le fichier est un {@code .properties} ordinaire : {@code nom = valeur}, une par ligne, {@code #} pour un
 * commentaire, le point pour les décimales ({@code 1e9} accepté). Un nom inconnu, une valeur illisible, négative ou
 * hors de ce que la règle accepte est ignoré et signalé ({@link #report()}). Le chargement doit précéder la première
 * partie : une fois une valeur lue, les règles l'ont gardée.
 */
public final class Balance {
    private Balance() {}

    /** Un réglage d'équilibrage : son nom dans le fichier, sa valeur par défaut, s'il est entier, ce qu'il fait. */
    public enum Knob {
        TEMPO("rythme", 12, false, "Rythme général de la création de particules"),
        FIRST_RUN_PACE("premiere_partie.elan_particules", 13, false, "Élan des particules au tout début de la première partie"),
        FIRST_ATOMS_PACE("premiere_partie.elan_atomes", 9, false, "Élan des premières fusions"),
        FIRST_GAME_PACE("premiere_partie.elan_partie", 2.8, false, "Élan du reste de la première partie"),
        OFFLINE_RATE_PARTICLES("absence.part_debut", 0.10, false, "Part du temps d'absence rejouée au début (0.10 = 10 %)"),
        OFFLINE_RATE_UNIVERSE("absence.part_univers", 1.0, false, "Part du temps d'absence rejouée une fois un univers formé"),
        OFFLINE_MAX_HOURS("absence.heures_max", 24, false, "Heures d'absence rejouées au plus"),
        BIG_BANG_PARTICLES("big_bang.particules_exposant", 45000, true, "Particules du Big Bang, en puissance de dix"),
        BIG_BANG_PARTICLES_LATER("big_bang.particules_suivants_exposant", 50000, true, "Particules des Big Bangs suivants, en puissance de dix"),
        FIRST_UNIVERSE_BIG_BANG_PARTICLES("big_bang.univers1_particules_exposant", 40000, true,
                "Particules du premier Big Bang du premier univers, en puissance de dix"),
        FIRST_UNIVERSE_BIG_BANG_PARTICLES_LATER("big_bang.univers1_suivants_exposant", 16000, true,
                "Particules des Big Bangs suivants du premier univers, en puissance de dix"),
        SECOND_UNIVERSE_FIRST_BIG_BANG("big_bang.univers2_premier_exposant", 90000, true,
                "Particules du premier Big Bang de l'univers 2, en puissance de dix"),
        THIRD_UNIVERSE_FIRST_BIG_BANG("big_bang.univers3_premier_exposant", 75000, true,
                "Particules du premier Big Bang de l'univers 3, en puissance de dix"),
        BIG_BANG_ATOMS("big_bang.atomes_exposant", 12, true, "Atomes du Big Bang, en puissance de dix"),
        FIRST_UNIVERSE_BIG_BANG_ATOMS("big_bang.univers1_atomes_exposant", 11, true, "Atomes du Big Bang du premier univers, en puissance de dix"),
        BIG_BANG_DARK_MATTER("big_bang.matiere_noire", 500, false, "Matière noire des Big Bangs après le premier"),
        FIRST_BIG_BANG_DARK_MATTER("big_bang.premier_matiere_noire", 10_000, false, "Matière noire du tout premier Big Bang"),
        BIG_BANG_CALM_SECONDS("big_bang.calme_secondes_univers2", 28 * 60, false, "Secondes pour que le calme fonde le seuil, à l'univers 2"),
        LATER_BIG_BANG_CALM_SECONDS("big_bang.calme_secondes_suivants", 25 * 60, false, "Secondes pour que le calme fonde le seuil, ensuite"),
        DARK_MATTER_GROWTH_PER_UNIT("matiere_noire.croissance", 0.1, false, "Croissance de la matière noire par unité tenue"),
        DARK_MATTER_RESISTANCE("matiere_noire.resistance", 0.25, false, "Résistance de la matière noire qui grossit"),
        CHALLENGE_UNIVERSE_GROWTH("defis.poids_par_univers", 2.0, false, "Poids des défis multiplié à chaque univers formé"),
        SPACE_PER_SECOND("espace.par_seconde", 1, false, "Espace créé par seconde au départ"),
        SPACE_DAMPING_START("espace.amortissement_debut", 10_000, false, "Espace par seconde au-delà duquel les bonus comptent à la racine cubique"),
        COMET_BOOST_SECONDS("anomalies.comete_secondes", 120, false, "Durée du doublement de l'espace d'une comète saisie, en secondes"),
        WIND_FACTOR("anomalies.vent_facteur", 2, false, "Particules multipliées par un vent de particules"),
        WIND_SECONDS("anomalies.vent_secondes", 120, false, "Durée d'un vent de particules, en secondes"),
        COLLISION_CHANCE("collisionneur.chance_quark", 0.15, false, "Chance qu'un croisement sorte un quark (0.15 = 15 %)"),
        CROSSING_SECONDS("collisionneur.capture_secondes", 3, false, "Secondes de production captées d'un clic au croisement"),
        BLACK_HOLE_ENERGY("collisionneur.trou_noir_energie", 1e12, false, "Énergie produite qui ouvre le trou noir"),
        SUPERMASSIVE_ENERGY("collisionneur.supermassif_energie", 1e15, false, "Énergie produite qui ouvre le trou noir supermassif"),
        CHAIN_PARTICLES_STEP("chaine.particules", 10, false, "Particules multipliées par niveau de la chaîne"),
        CHAIN_ATOMS_STEP("chaine.atomes", 1.3, false, "Atomes de chaque fusion multipliés par niveau de la chaîne"),
        CHAIN_DARK_STEP("chaine.matiere_noire", 1.3, false, "Croissance de la matière noire multipliée par niveau de la chaîne"),
        CHAIN_SPACE_STEP("chaine.espace", 1.5, false, "Espace par seconde multiplié par niveau de la chaîne"),
        HADRON_BOOST_STEP("hadrons.renfort", 0.25, false, "Renfort des hadrons par puissance de dix d'exemplaires"),
        HADRONS_UNLOCK_COST("hadrons.prix_minimum", 1e9, false, "Énergie minimale pour ouvrir les hadrons"),
        VOID_UNLOCK_COST("vide.prix_minimum", 1e9, false, "Énergie minimale pour ouvrir le vide"),
        VOID_DECAY("vide.fonte", 0.002, false, "Part de l'énergie du vide qui fond chaque seconde (0.002 = 0.2 %)"),
        SPEED_MILESTONE_EVERY("vitesse.palier_tous_les", 25, true, "Niveaux de « Vitesse de création » entre deux paliers");

        private final String key;
        private final double standard;
        private final boolean whole;
        private final String description;

        Knob(String key, double standard, boolean whole, String description) {
            this.key = key;
            this.standard = standard;
            this.whole = whole;
            this.description = description;
        }

        /** Son nom dans le fichier. */
        public String key() { return key; }

        /** La valeur du jeu, sans fichier. */
        public double standard() { return standard; }

        /** Ce qu'il fait, en une phrase. */
        public String description() { return description; }

        /** Vrai s'il n'accepte que des nombres entiers. */
        public boolean whole() { return whole; }

        /** La valeur en vigueur : celle du fichier si elle y est, sinon celle du jeu. */
        public double value() {
            read = true;
            Double changed = CHANGED.get(this);
            return changed == null ? standard : changed;
        }

        /** La valeur en vigueur, en entier. */
        public int count() { return (int) Math.round(value()); }
    }

    /** Le nom du fichier, dans le dossier des données du joueur. */
    public static final String FILE = "equilibrage.properties";
    /** Le modèle, réécrit à chaque lancement : tous les réglages, commentés, avec leur valeur par défaut. */
    public static final String TEMPLATE = "equilibrage-modele.properties";

    private static final Map<Knob, Double> CHANGED = new EnumMap<>(Knob.class);
    private static final List<String> REPORT = new ArrayList<>();
    /** Vrai dès qu'une règle a lu une valeur : le fichier arriverait trop tard. */
    private static boolean read;

    /** Les réglages que le fichier a changés, avec leur nouvelle valeur. */
    public static Map<Knob, Double> changed() { return Collections.unmodifiableMap(CHANGED); }

    /** Ce que le chargement a dit : chaque valeur changée, chaque ligne ignorée et pourquoi. */
    public static List<String> report() { return Collections.unmodifiableList(REPORT); }

    /**
     * Charge le fichier d'équilibrage de ce dossier s'il existe, et y réécrit le modèle. Sans effet une fois une
     * valeur lue par les règles. Une erreur de lecture ou d'écriture ne bloque jamais le jeu : elle est signalée.
     */
    public static void load(Path folder) {
        if (read) {
            REPORT.add("Fichier d'équilibrage chargé trop tard : valeurs du jeu gardées.");
            return;
        }
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(TEMPLATE), template(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException failed) {
            REPORT.add("Modèle non écrit : " + failed.getMessage());
        }
        Path file = folder.resolve(FILE);
        if (!Files.isRegularFile(file)) return;
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException | RuntimeException failed) {
            REPORT.add("Fichier d'équilibrage illisible : " + failed.getMessage());
            return;
        }
        CHANGED.putAll(parse(properties, REPORT));
    }

    /**
     * Lit ces valeurs (nom → texte) et dit dans {@code report} ce qui change et ce qui est ignoré : le cœur du
     * chargement, sans fichier ni effet sur le jeu, pour les vérifications.
     */
    static Map<Knob, Double> parse(Properties properties, List<String> report) {
        Map<Knob, Double> changed = new EnumMap<>(Knob.class);
        List<String> keys = new ArrayList<>(properties.stringPropertyNames());
        Collections.sort(keys);
        for (String key : keys) {
            String text = properties.getProperty(key).strip();
            Knob knob = byKey(key.strip());
            if (knob == null) {
                report.add("Ignoré : « " + key + " » n'est pas un réglage connu.");
                continue;
            }
            double value;
            try {
                value = Double.parseDouble(text);
            } catch (NumberFormatException unreadable) {
                report.add("Ignoré : « " + key + " = " + text + " » n'est pas un nombre (le point pour les décimales).");
                continue;
            }
            String refused = refusal(knob, value);
            if (refused != null) {
                report.add("Ignoré : « " + key + " = " + text + " » " + refused + ".");
                continue;
            }
            changed.put(knob, value);
            report.add(knob.key() + " : " + number(knob.standard()) + " → " + number(value));
        }
        return changed;
    }

    /** Pourquoi cette valeur ne convient pas à ce réglage, ou {@code null} si elle convient. */
    static String refusal(Knob knob, double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "n'est pas un nombre fini";
        if (value <= 0) return "doit être plus grand que zéro";
        if (knob.whole() && value != Math.rint(value)) return "doit être un nombre entier";
        if (knob.whole() && value > Integer.MAX_VALUE) return "est trop grand";
        boolean share = knob == Knob.OFFLINE_RATE_PARTICLES || knob == Knob.OFFLINE_RATE_UNIVERSE
                || knob == Knob.COLLISION_CHANCE || knob == Knob.VOID_DECAY;
        if (share && value > 1) return "est une part, au plus 1";
        boolean factor = knob == Knob.WIND_FACTOR || knob.name().startsWith("CHAIN_");
        if (factor && value < 1) return "est un facteur, au moins 1";
        return null;
    }

    /** Le réglage de ce nom, ou {@code null}. */
    static Knob byKey(String key) {
        for (Knob knob : Knob.values()) if (knob.key().equals(key)) return knob;
        return null;
    }

    /** Le modèle du fichier : chaque réglage, sa phrase, sa valeur par défaut, en commentaire. */
    public static String template() {
        StringBuilder text = new StringBuilder();
        text.append("# Équilibrage d'Idle : copiez les lignes voulues dans ").append(FILE).append(" (même dossier),\n")
                .append("# sans le # du début, et changez la valeur. Le point pour les décimales. Lu au lancement.\n")
                .append("# Ce modèle est réécrit à chaque lancement : ne le modifiez pas, il serait remplacé.\n");
        for (Knob knob : Knob.values()) {
            text.append('\n').append("# ").append(knob.description()).append(knob.whole() ? " (entier)" : "").append('\n')
                    .append("# ").append(knob.key()).append(" = ").append(number(knob.standard())).append('\n');
        }
        return text.toString();
    }

    /** Un nombre comme on l'écrit dans le fichier : sans « .0 » inutile. */
    static String number(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) return Long.toString((long) value);
        return String.format(Locale.ROOT, "%s", value);
    }
}
