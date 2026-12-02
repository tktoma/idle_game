package idle.core;

import idle.core.state.GameState;
import idle.core.achievements.*;
import idle.core.collider.*;
import idle.core.elements.*;

import idle.core.bigbang.*;
import idle.core.darkmatter.*;
import idle.core.math.BigNum;
import idle.core.molecules.*;
import idle.core.sky.*;
import idle.core.upgrades.*;
import java.util.*;
import java.util.random.RandomGenerator;

/** Le socle du jeu : ses constantes, ses catalogues et son état. */
public abstract class GameBase {
    /** Le jeu entier : chaque partie de la chaîne est un {@link Game}. */
    final Game self() { return (Game) this; }

    GameBase(GameState state, List<Upgrade> catalog, List<Automation> automationCatalog, List<DarkUpgrade> darkCatalog, List<Achievement> achievementCatalog, RandomGenerator random) {
        this.state = state;
        this.random = random;
        for (Achievement achievement : achievementCatalog) {
            if (achievements.put(achievement.id(), achievement) != null) {
                throw new IllegalArgumentException("Succès en double : " + achievement.id());
            }
        }
        for (Upgrade upgrade : catalog) {
            if (upgrades.put(upgrade.id(), upgrade) != null) {
                throw new IllegalArgumentException("Amélioration en double : " + upgrade.id());
            }
        }
        for (Automation automation : automationCatalog) {
            if (automation.kind() == Automation.Kind.UPGRADE && !upgrades.containsKey(automation.upgradeId())) {
                throw new IllegalArgumentException("Automatisme sans amélioration : " + automation.upgradeId());
            }
            if (automations.put(automation.id(), automation) != null) {
                throw new IllegalArgumentException("Automatisme en double : " + automation.id());
            }
        }
        for (DarkAutomation automation : DarkAutomations.DEFAULT) darkAutomations.put(automation.id(), automation);
        for (SpaceUpgrade upgrade : SpaceUpgrades.DEFAULT) {
            if (upgrade.requires() != null && !spaceUpgrades.containsKey(upgrade.requires())) {
                throw new IllegalArgumentException("Amélioration d'espace sans celle dont elle dépend : " + upgrade.id());
            }
            if (spaceUpgrades.put(upgrade.id(), upgrade) != null) {
                throw new IllegalArgumentException("Amélioration d'espace en double : " + upgrade.id());
            }
        }
        for (Molecule molecule : Molecules.DEFAULT) {
            if (molecules.put(molecule.id(), molecule) != null) {
                throw new IllegalArgumentException("Molécule en double : " + molecule.id());
            }
        }
        for (Assembly assembly : Assemblies.DEFAULT) {
            if (assembly.ingredients().size() < 2) {
                throw new IllegalArgumentException("Un assemblage réunit au moins deux sortes de molécules : " + assembly.id());
            }
            for (String ingredient : assembly.ingredients().keySet()) {
                Molecule molecule = molecules.get(ingredient);
                if (molecule == null) throw new IllegalArgumentException(assembly.id() + " demande une molécule inconnue : " + ingredient);
                if (!molecule.hasState()) throw new IllegalArgumentException(assembly.id() + " demande une molécule qui ne se rassemble pas : " + ingredient);
            }
            if (assemblies.put(assembly.id(), assembly) != null) {
                throw new IllegalArgumentException("Assemblage en double : " + assembly.id());
            }
        }
        for (Body body : Bodies.DEFAULT) {
            // Un astre part d'astres plus petits, déjà décrits : le catalogue va donc du plus petit au plus grand.
            for (String needed : body.bodies()) {
                Body smaller = bodies.get(needed);
                if (smaller == null) throw new IllegalArgumentException(body.id() + " demande un astre inconnu ou décrit après lui : " + needed);
                if (smaller.tier().compareTo(body.tier()) >= 0) {
                    throw new IllegalArgumentException(body.id() + " demande un astre qui n'est pas plus petit que lui : " + needed);
                }
            }
            for (String needed : body.assemblies()) {
                if (!assemblies.containsKey(needed)) throw new IllegalArgumentException(body.id() + " demande un assemblage inconnu : " + needed);
                // Un assemblage entre dans un seul astre : c'est ce qui permet à l'astre de s'en faire un corps.
                if (bodyByAssembly.put(needed, body) != null) {
                    throw new IllegalArgumentException("L'assemblage " + needed + " est utilisé par deux astres, dont " + body.id());
                }
            }
            for (String needed : body.molecules().keySet()) {
                if (!molecules.containsKey(needed)) throw new IllegalArgumentException(body.id() + " demande une molécule inconnue : " + needed);
            }
            if (bodies.put(body.id(), body) != null) throw new IllegalArgumentException("Astre en double : " + body.id());
        }
        for (DarkUpgrade dark : darkCatalog) {
            if (dark.requires() != null && dark.requiredFork() == null && !dark.isLink() && !darkUpgrades.containsKey(dark.requires())) {
                throw new IllegalArgumentException("Amélioration de matière noire sans sa case du dessus : " + dark.id());
            }
            if (dark.requiredFork() != null && darkCatalog.stream().noneMatch(other -> dark.requiredFork().equals(other.fork()))) {
                throw new IllegalArgumentException("Amélioration de matière noire après une bifurcation inconnue : " + dark.id());
            }
            for (String linked : dark.linkedIds()) {
                if (darkCatalog.stream().noneMatch(other -> other.id().equals(linked) && other.isFork())) {
                    throw new IllegalArgumentException("Liaison de matière noire vers une voie inconnue : " + dark.id() + " → " + linked);
                }
            }
            if (darkUpgrades.put(dark.id(), dark) != null) {
                throw new IllegalArgumentException("Amélioration de matière noire en double : " + dark.id());
            }
            if (dark.fork() != null) darkForks.computeIfAbsent(dark.fork(), fork -> new ArrayList<>()).add(dark);
        }
        darkForks.replaceAll((fork, options) -> List.copyOf(options));
    }

    /**
     * Le tempo du jeu : ce par quoi la vitesse de départ des générateurs a été multipliée pour que
     * la première explosion vienne en trois heures au lieu de vingt-quatre. Ce qui se mesurait à
     * l'aune de la production (la croissance de la matière noire, le seuil du rendement de fusion)
     * se compte en production de départ : ces règles gardent ainsi l'allure qu'elles avaient.
     */
    public static final double TEMPO = Balance.Knob.TEMPO.value();

    /** Vitesse de départ d'un générateur : 0,25 × {@link #TEMPO}, soit trois particules par seconde. */
    public static final BigNum BASE_SPEED = BigNum.of(0.25 * TEMPO);
    /**
     * Le premier élan (par paliers depuis la 0.096) : dans la toute première partie, avant la première explosion, la
     * création prend son élan peu à peu. Elle va {@code FIRST_RUN_PACE} fois moins vite jusqu'au premier atome (une
     * heure environ), puis {@link #FIRST_ATOMS_PACE} fois moins vite jusqu'au cinquième atome créé (deux heures), puis
     * {@link #FIRST_GAME_PACE} fois moins vite jusqu'au trentième, où s'ouvrent l'automatisation et le tableau
     * périodique : de là, elle a tout son élan. Rien ne ralentit plus ensuite, ni après une explosion, ni dans
     * l'univers suivant. Seule une partie neuve repasse par là.
     */
    public static final double FIRST_RUN_PACE = Balance.Knob.FIRST_RUN_PACE.value();
    public static final double FIRST_ATOMS_PACE = Balance.Knob.FIRST_ATOMS_PACE.value();
    public static final double FIRST_GAME_PACE = Balance.Knob.FIRST_GAME_PACE.value();
    /** Atomes créés où la création passe au palier suivant de son élan : 1, 5, puis 30. */
    public static final int FIRST_ATOMS_UNTIL = 5;
    /**
     * Les tests unitaires qui vérifient une règle sur une partie neuve, sans la regarder durer, coupent le
     * premier élan avec la propriété système {@code idle.sansPremierElan}, et avec lui la matière noire réduite
     * du premier cycle ({@link #FIRST_CYCLE_DARK_MATTER}) ; le jeu, les robots et les tests de rythme les gardent.
     */
    private static final boolean NO_FIRST_RUN_PACE = Boolean.getBoolean("idle.sansPremierElan");
    double firstRunPace = NO_FIRST_RUN_PACE ? 1 : FIRST_RUN_PACE;

    /** Atomes gagnés à chaque fusion, avant les bonus. */
    public static final BigNum ATOMS_PER_FUSION = BigNum.ONE;

    /**
     * Nombre maximal d'atomes qu'on peut posséder en même temps : le nombre d'éléments du
     * tableau périodique. Arrivé là, il faut en dépenser pour pouvoir fusionner de nouveau.
     */
    public static final BigNum MAX_ATOMS = BigNum.of(118);

    /**
     * Particules à avoir en main pour le premier Big Bang des univers suivants : 10⁴⁵⁰⁰⁰ depuis la version 0.307
     * (10¹⁹⁰⁰⁰⁰ de la 0.125 à la 0.306). Réglé sur l'univers 2 de l'analyste Speedrunner (graine 201) : ses défis sont
     * faits vers 22 h 45 de jeu et le reste des conditions vers 22 h 55 ; avec 10¹⁹⁰⁰⁰⁰, il attendait ensuite deux
     * heures les seules particules, avec ce seuil une vingtaine de minutes. Les univers 3 et suivants gardent le même
     * seuil.
     */
    public static final BigNum BIG_BANG_PARTICLES = BigNum.of(1, Balance.Knob.BIG_BANG_PARTICLES.count());

    /**
     * Particules des Big Bangs suivants, au troisième acte : 10⁵⁰⁰⁰⁰ depuis la version 0.125 (10¹³⁰⁵ en 0.124,
     * 10³⁰⁰⁰ avant). Chaque cycle du troisième acte refait un deuxième acte en raccourci : 40 à 90 minutes pour le
     * Speedrunner jusqu'au cinquième Big Bang.
     */
    public static final BigNum BIG_BANG_PARTICLES_LATER = BigNum.of(1, Balance.Knob.BIG_BANG_PARTICLES_LATER.count());

    /**
     * Particules du tout premier Big Bang de la partie : celui de l'acte 2 du premier univers. 10⁴⁰⁰⁰⁰ depuis la
     * version 0.307 (10⁸⁵⁰⁰⁰ avant) : avec la croissance plus lente de la matière noire, le Speedrunner (graine 201) y
     * arrive toujours vers 7 h 30, et sa dernière attente, sur les particules, dure une vingtaine de minutes. Les
     * univers suivants gardent {@link #BIG_BANG_PARTICLES}.
     */
    public static final BigNum FIRST_UNIVERSE_BIG_BANG_PARTICLES = BigNum.of(1, Balance.Knob.FIRST_UNIVERSE_BIG_BANG_PARTICLES.count());

    /**
     * Particules des Big Bangs suivants du premier univers : 10¹⁶⁰⁰⁰ depuis la version 0.307 (10³⁰⁰⁰⁰ avant, pour un
     * premier Big Bang à 10⁸⁵⁰⁰⁰). Après chaque Big Bang, la production
     * repart de zéro et met une heure à repasser de 10¹⁸⁰⁰⁰ à 10³⁰⁰⁰⁰ ; c'est elle qui faisait durer les Big Bangs 2 à 4
     * du Speedrunner (30, 65 et 88 minutes). Les univers suivants gardent {@link #BIG_BANG_PARTICLES_LATER}.
     */
    public static final BigNum FIRST_UNIVERSE_BIG_BANG_PARTICLES_LATER = BigNum.of(1, Balance.Knob.FIRST_UNIVERSE_BIG_BANG_PARTICLES_LATER.count());

    /**
     * Version 0.321 : le premier Big Bang des univers 2 et 3 demande plus que {@link #BIG_BANG_PARTICLES}, pour que le
     * calme du Big Bang (récompense de la Fuite) y vaille la peine : la dernière attente, sur les particules, dure une
     * heure à l'univers 2 et une demi-heure à l'univers 3 en continuant d'acheter, contre {@link #bigBangCalmSeconds()}
     * en laissant le calme agir. En ordres de grandeur, pour l'univers 2 puis le 3 ; les suivants gardent 10⁴⁵⁰⁰⁰.
     */
    public static final double[] EARLY_UNIVERSE_BIG_BANG_EXPONENTS = {Balance.Knob.SECOND_UNIVERSE_FIRST_BIG_BANG.count(), Balance.Knob.THIRD_UNIVERSE_FIRST_BIG_BANG.count()};

    /** Les particules que demande le prochain Big Bang : beaucoup pour le premier, moins pour les suivants, moins encore au premier univers. */
    public BigNum bigBangParticles() {
        BigNum need = state.universeFormed() ? (state.bigBangs() != 0 ? BIG_BANG_PARTICLES_LATER : firstBigBangParticles())
                : (state.bigBangs() != 0 ? FIRST_UNIVERSE_BIG_BANG_PARTICLES_LATER : FIRST_UNIVERSE_BIG_BANG_PARTICLES);
        // La barre haute : une fois et demie plus d'ordres de grandeur.
        if (raisedBar()) need = BigNum.pow10(need.log10() * BangChallenge.RAISED_PARTICLES);
        double relief = bigBangCalmRelief();
        return relief <= 0 ? need : relief >= 1 ? BigNum.ONE : BigNum.pow10(need.log10() * (1 - relief));
    }

    /**
     * Le calme du Big Bang, récompense du défi « Fuite » (une épreuve en 0.114) : tant que le joueur n'achète aucune
     * amélioration, les particules que demande le Big Bang baissent peu à peu, en ordres de grandeur, jusqu'à une seule
     * au bout de {@link #BIG_BANG_CALM_SECONDS}. La moindre amélioration achetée à la main fait tout repartir.
     * <p>Version 0.320 : vingt minutes au lieu d'une heure (28 et 25 minutes depuis la 0.321, {@link #bigBangCalmSeconds()}),
     * et ni les achats des automatismes ni les explosions ne le rompent plus. Avant, l'attente ordinaire (une demi-heure à l'univers 2) était plus courte que le calme, et les
     * automatismes le remettaient sans cesse à zéro : la récompense ne servait jamais.
     */
    public static final double BIG_BANG_CALM_SECONDS = Balance.Knob.BIG_BANG_CALM_SECONDS.value();

    /** Version 0.321 : le calme de l'univers 3 et des suivants. */
    public static final double LATER_BIG_BANG_CALM_SECONDS = Balance.Knob.LATER_BIG_BANG_CALM_SECONDS.value();

    /**
     * La durée du calme dans cet univers (version 0.321) : 28 minutes à l'univers 2, 25 ensuite. Réglée au robot
     * (Speedrunner, graine 201) pour que le premier Big Bang arrive 20 minutes (univers 2) et 15 minutes (univers 3)
     * après le moment où seules les particules manquent, sans plus rien acheter à la main : le seuil baisse pendant que
     * les particules montent encore, et les deux se croisent avant la fin du calme.
     */
    public double bigBangCalmSeconds() { return universes() <= 1 ? BIG_BANG_CALM_SECONDS : LATER_BIG_BANG_CALM_SECONDS; }

    /** Le premier Big Bang d'un univers après le premier : plus haut aux univers 2 et 3. */
    BigNum firstBigBangParticles() {
        int index = universes() - 1;
        return index >= 0 && index < EARLY_UNIVERSE_BIG_BANG_EXPONENTS.length
                ? BigNum.pow10(EARLY_UNIVERSE_BIG_BANG_EXPONENTS[index]) : BIG_BANG_PARTICLES;
    }

    /**
     * Les défis de Big Bang du deuxième univers : chacun réussi multiplie, en plus de sa récompense,
     * les particules par {@link #BANG_UNIVERSE_PARTICLES}, les molécules de chaque création par
     * {@link #BANG_UNIVERSE_MOLECULES} (à la place de l'espace ×2, qui ralentissait l'amas), la vitesse de
     * maturation des astres par {@link #BANG_UNIVERSE_MATURATION}, celle des sondes par {@link #BANG_UNIVERSE_PROBE_SPEED}
     * et leurs récompenses par {@link #BANG_UNIVERSE_PROBE_REWARDS}. Les bonus se multiplient d'un défi à l'autre ;
     * les trois réussis, chaque planète peut aussi entrer dans deux systèmes solaires.
     */
    public static final double BANG_UNIVERSE_PARTICLES = 2, BANG_UNIVERSE_MOLECULES = 2,
            // Les sondes, ramenées à ×2 en 0.118 (×4 et ×10 avant).
            BANG_UNIVERSE_PROBE_SPEED = 2, BANG_UNIVERSE_PROBE_REWARDS = 2;

    /**
     * La maturation, par défi de Big Bang réussi, depuis le deuxième univers : la racine cubique de 2 (version 0.171 ;
     * racine cubique de 2,5 en 0.166, 4 avant). Avec les trois défis que fait le Speedrunner et la récompense
     * « maturation » de la barre haute (×2), les astres mûrissent quatre fois plus vite que dans le premier univers (cinq
     * en 0.166, cent vingt-huit avant) : le trou noir supermassif y met 90 minutes (72 en 0.166, 2 min 49 avant), la
     * galaxie reste une étape, et les autres bonus de maturation (le vide, les places, les impulsions) comptent.
     */
    public static final double BANG_UNIVERSE_MATURATION = Math.cbrt(2);

    /**
     * Défis de Big Bang réussis qui comptent pour ces bonus : aucun avant le deuxième univers. Chacun
     * compte par son succès d'univers ({@link idle.core.achievements.Achievements#universeBangId}), tant qu'il est réussi.
     */
    public int universeBangChallenges() {
        if (!state.universeFormed()) return 0;
        int done = 0;
        for (BangChallenge challenge : BangChallenge.values()) {
            if (state.completedBangChallenges().contains(challenge.name())
                    && universeStep(Achievements.universeBangId(challenge))) done++;
        }
        return done;
    }

    /**
     * Vrai si la nouveauté du deuxième univers qu'ouvre ce succès est ouverte : le succès est obtenu, ou
     * sa condition est remplie et il le sera au pas suivant. Une nouveauté ne s'ouvre donc qu'avec son succès, et reste
     * ouverte une fois le succès obtenu ; ce qu'elle demande à chaque partie (un Big Bang, la Persistance…) compte en plus.
     */
    public boolean universeStep(String achievementId) {
        if (state.achievements().contains(achievementId)) return true;
        Achievement achievement = Achievements.byId(achievementId);
        return achievement != null && achievement.condition() != null && achievement.condition().test(self());
    }

    /** Un bonus des défis de Big Bang : {@code base} à la puissance du nombre de défis réussis. */
    public double universeBangFactor(double base) { return Math.pow(base, universeBangChallenges()); }

    /** Vrai une fois les trois défis de Big Bang réussis dans le deuxième univers : une planète peut entrer dans deux systèmes. */
    public boolean planetsTwice() {
        // Les trois défis d'origine ; ceux de la 0.117 n'y entrent pas.
        if (!state.universeFormed() || !universeStep(Achievements.UNIVERSE_PLANETS)) return false;
        for (BangChallenge c : new BangChallenge[] {BangChallenge.VOID, BangChallenge.FORGOTTEN, BangChallenge.BY_HAND})
            if (!state.completedBangChallenges().contains(c.name())) return false;
        return true;
    }

    /** Vrai pendant l'action d'un automatisme : ses achats ne sont pas ceux du joueur, ils ne rompent pas le calme. */
    boolean automating = false;

    /** La part du seuil de particules déjà effacée par le calme, de 0 à 1 ; 0 sans la récompense. */
    public double bigBangCalmRelief() {
        if (!state.completedChallenges().contains(Challenges.LEAK.id())) return 0;
        // La barre haute ne se contourne pas en attendant.
        if (raisedBar()) return 0;
        return Math.min(1, state.bangCalm() / bigBangCalmSeconds());
    }

    /**
     * Atomes à avoir en main pour le Big Bang : dix fois ce qu'une partie d'une demi-minute en laisse quand l'arbre
     * vient d'être fini. Il faut laisser tourner une partie, donc couper l'explosion automatique.
     */
    public static final BigNum BIG_BANG_ATOMS = BigNum.of(1, Balance.Knob.BIG_BANG_ATOMS.count());

    /**
     * Les atomes des Big Bangs du premier univers : dix fois moins. En 0.179, les Big Bangs 3, 4 et 7
     * du Speedrunner attendaient les seuls atomes 54, 35 et 55 minutes ; la phase des sept Big Bangs durait 6 h 52,
     * la cible est six heures. Les univers suivants gardent {@link #BIG_BANG_ATOMS}.
     */
    public static final BigNum FIRST_UNIVERSE_BIG_BANG_ATOMS = BigNum.of(1, Balance.Knob.FIRST_UNIVERSE_BIG_BANG_ATOMS.count());

    /**
     * Matière noire à avoir en réserve, sans la dépenser, pour le Big Bang : une cinquantaine
     * d'explosions à onze matières noires.
     */
    public static final BigNum BIG_BANG_DARK_MATTER = BigNum.of(Balance.Knob.BIG_BANG_DARK_MATTER.value());

    /** Vrai pendant le défi de Big Bang « Barre haute ». */
    boolean raisedBar() { return BangChallenge.RAISED.name().equals(state.activeBangChallenge()); }

    /** Les atomes en main que demande le Big Bang : moins au premier univers, plus pendant la barre haute. */
    public BigNum bigBangAtoms() {
        BigNum need = state.universeFormed() ? BIG_BANG_ATOMS : FIRST_UNIVERSE_BIG_BANG_ATOMS;
        return raisedBar() ? need.multiply(BangChallenge.RAISED_ATOMS) : need;
    }

    /**
     * La réserve du tout premier Big Bang de la partie : celui de l'acte 2 du premier univers. Avec 500,
     * quatre conditions sur cinq étaient réunies vers 5 h et le joueur attendait ensuite 4 h les seules particules ; avec
     * cette réserve, qui se remplit d'environ 43 000 à l'heure à ce moment, la dernière attente est d'environ une heure,
     * sans changer l'heure du Big Bang. 10 000 depuis la version 0.307 (42 000 avant) : la matière noire gagnée
     * grossit moins vite, et la réserve est réunie un quart d'heure avant les particules.
     */
    public static final BigNum FIRST_BIG_BANG_DARK_MATTER = BigNum.of(Balance.Knob.FIRST_BIG_BANG_DARK_MATTER.value());

    /**
     * La matière noire en réserve que demande le Big Bang : plus pour le tout premier, et plus pendant la barre haute.
     */
    public BigNum bigBangDarkMatter() {
        BigNum need = state.bigBangs() == 0 && !state.universeFormed() ? FIRST_BIG_BANG_DARK_MATTER : BIG_BANG_DARK_MATTER;
        return raisedBar() ? need.multiply(BangChallenge.RAISED_DARK_MATTER) : need;
    }

    /**
     * Nombre de succès qu'il faut avoir obtenus pour le Big Bang, sur les quatre-vingt-dix-neuf du jeu (aucun des
     * trente-deux ajoutés en 0.174 ne tombe dans le premier univers).
     */
    public static final int BIG_BANG_ACHIEVEMENTS = 40;

    /** Espace que l'expansion de la matière ajoute chaque seconde, pour chaque Big Bang déclenché. */
    public static final double SPACE_PER_SECOND = Balance.Knob.SPACE_PER_SECOND.value();

    /**
     * Espace qu'occupe une molécule, par proton, avant ce que son état y ajoute ({@link Molecule.State#spaceFactor()})
     * : une molécule de quartz (30 protons, un cristal) en prend 300, une molécule d'eau (10 protons, un liquide) 200,
     * une molécule de dihydrogène (2 protons, un gaz) 400.
     */
    public static final double SPACE_PER_PROTON = 10;

    /** Nombre de molécules qu'une même sorte ne dépasse jamais : de quoi rester loin des limites de la machine. */
    public static final int MAX_MOLECULES = 1_000_000_000;

    /** Nombre de molécules d'une même sorte qu'il faut avoir créées pour les rassembler dans le lieu de leur état. */
    public static final int SUBSTANCE_MOLECULES = 3;

    /**
     * Ce par quoi chaque explosion multiplie la masse du tableau périodique : le plafond d'atomes
     * et le prix maximal d'une synthèse ({@link #atomCap()}). Sans cela, chaque partie demanderait
     * les mêmes 118 éléments au même prix pendant que l'arbre de matière noire multiplie tout, et
     * les parties tomberaient à une minute dès la cinquième explosion.
     */
    public static final double TABLE_WEIGHT_GROWTH = 3;

    /**
     * Nombre d'explosions au-delà duquel le tableau ne s'alourdit plus. Sans cette limite, un joueur qui explose plus
     * vite qu'il ne remplit l'arbre verrait chaque partie durer trois fois plus que la précédente, sans fin. Dix :
     * c'est à ce moment que l'arbre n'apporte plus qu'une case par explosion, et un niveau de plus ferait passer une
     * partie de trois heures et demie à plus de huit.
     */
    public static final int TABLE_WEIGHT_MAX_LEVEL = 10;

    /**
     * Masse du tableau pendant les défis « Présence » et « Absence » : un tableau très
     * lourd, qu'on ne remplit vite qu'avec les voies du bon style.
     */
    public static final BigNum STYLE_CHALLENGE_WEIGHT = BigNum.of(3, 6);

    /**
     * Masse du tableau pendant les huit premiers défis (version 0.097 ; 1 avant) : ils demandent quelques minutes
     * chacun au lieu de quelques secondes, et s'étalent sur la deuxième demi-heure de la matière noire.
     */
    public static final BigNum CHALLENGE_WEIGHT = BigNum.of(5000);

    /**
     * Les défis d'explosion se corsent à chaque univers formé. La masse de leur tableau
     * ({@link #CHALLENGE_WEIGHT}, {@link #STYLE_CHALLENGE_WEIGHT}) est multipliée par {@code 2^univers formés}
     * (version 0.206 ; 1,3 de la 0.181 à la 0.203) : ×2 au deuxième univers, ×8 au quatrième, ×128 au huitième, ×1 024 au
     * onzième. Avec ×1,3 les treize défis se gagnaient encore en moins d'une minute à tous les univers (mesures 0.183 et
     * 0.203) ; la production montant bien plus vite d'un univers à l'autre, ×2 ne barre jamais la route.
     */
    public static final double CHALLENGE_UNIVERSE_GROWTH = Balance.Knob.CHALLENGE_UNIVERSE_GROWTH.value();

    /**
     * L'amélioration de matière noire qui compte le plus, Noyaux sombres ({@code dark_shop_atoms}) :
     * les atomes de chaque fusion multipliés par toute la matière noire gagnée, à chaque niveau. Mesuré en 0.203 sur
     * l'univers 2 du Speedrunner rejoué sans elle : 35 h au lieu de 12 h 42 (Rouages sombres + 5 h, Rendement + 3 h 40,
     * les autres moins d'une heure). L'interface la met en avant : carte dorée, mention sur la carte, annonce quand elle
     * arrive à portée.
     */
    public static final String KEY_DARK_UPGRADE = "dark_shop_atoms";

    /** Le facteur de difficulté des défis dans cet univers : {@link #CHALLENGE_UNIVERSE_GROWTH} par univers formé. */
    public double challengeUniverseFactor() { return Math.pow(CHALLENGE_UNIVERSE_GROWTH, universes()); }

    /** Univers créés : 0 avant l'univers, 1 une fois formé, plus ceux d'après ({@link GameUniverse#universes()}). */
    public abstract int universes();

    /**
     * La matière noire de chaque explosion avant le premier Big Bang : ×0,8. Le deuxième acte
     * s'étale ainsi vers six heures, au lieu de cinq.
     */
    public static final double FIRST_CYCLE_DARK_MATTER = 0.8;

    /**
     * L'élan de la matière noire du premier univers, du premier Big Bang à la formation, est multiplié par
     * 1,6. Chaque cycle du troisième acte refait l'arbre de matière noire jusqu'au Débordement (10¹⁰ années-lumière),
     * sans quoi les atomes du Big Bang restent plafonnés ; la taille croît comme l'élan, et les Big Bangs 2 à 4 du
     * Speedrunner (graine 201) prenaient 30, 65 et 88 minutes. Les univers suivants n'y ont pas droit.
     */
    public static final double FIRST_UNIVERSE_CYCLE_MOMENTUM = 1.6;

    /** L'élan du premier univers après son premier Big Bang ({@link #FIRST_UNIVERSE_CYCLE_MOMENTUM}), 1 ailleurs. */
    public double firstUniverseCycleMomentum() {
        return state.bigBangs() > 0 && !state.universeFormed() ? FIRST_UNIVERSE_CYCLE_MOMENTUM : 1;
    }

    /**
     * Nombre d'atomes à avoir créés depuis le début de la partie (dépensés ou non) pour débloquer
     * à la fois l'automatisation et le tableau périodique.
     */
    public static final BigNum UNLOCK_TOTAL_ATOMS = BigNum.of(30);

    /**
     * Prix de la première synthèse d'élément, en atomes. Il double à chaque synthèse
     * (2, 4, 8, 16, 32, 64) jusqu'à être plafonné par {@link #MAX_ATOMS}.
     */
    public static final BigNum SYNTHESIS_BASE_COST = BigNum.of(2);

    /**
     * Délai minimal d'un automatisme, en secondes, quels que soient ses bonus : il n'agit jamais
     * plus de dix fois par seconde. C'est ce qui empêche le jeu de s'emballer en fin de partie,
     * et ce qui le fait tourner à la même vitesse sur toutes les machines.
     */
    public static final double MIN_AUTOMATION_INTERVAL = 0.1;

    /**
     * Tant qu'aucun élément unique n'a été obtenu, la synthèse de ce rang en donne un à coup sûr :
     * la synthèse automatique, qu'il débloque, ne dépend ainsi pas que de la chance.
     */
    public static final int GUARANTEED_UNIQUE_SYNTHESIS = 8;

    /**
     * Ce que les éléments peuvent ajouter, au plus, au gain d'un niveau de vitesse (0.10 = 10 points). Si un niveau de
     * vitesse rapportait plus que la hausse de son prix (+27 %), chaque niveau paierait le suivant et la production
     * s'emballerait sans fin. Avec les maximums d'exemplaires actuels, les éléments ajoutent au plus 4,5 points : ce
     * plafond est un garde-fou, au cas où le tableau périodique changerait.
     */
    public static final double MAX_ELEMENT_SPEED_EXTRA = 0.10;

    /** Ce que chaque groupe de générateurs au-delà du premier ajoute aux atomes d'une fusion (0.1 = +10 %). */
    public static final double FUSION_GROUP_BONUS = 0.10;

    /**
     * Part de la vitesse d'un appui que donne l'appui verrouillé : la matière noire grossit alors
     * seule, depuis n'importe quel onglet, mais moins vite que si le joueur tenait le clic.
     */
    public static final double HOLD_LOCK_SHARE = 0.6;

    /** Ce que chaque palier de taille « particules » multiplie dans les particules de chaque création. */
    public static final double LANDMARK_PARTICLES = 2;
    /** Ce que chaque palier de taille « atomes » ajoute aux atomes de chaque fusion (0.05 = +5 %). */
    public static final double LANDMARK_ATOMS = 0.05;
    /** Ce que chaque palier de taille « croissance » multiplie dans la croissance de la matière noire. */
    public static final double LANDMARK_EXPANSION = 1.1;

    /** Défi « Rouille » : facteur appliqué au délai de tous les automatismes. */
    public static final double RUSTY_FACTOR = 4;
    /** Défi « Rouille » : délai en dessous duquel aucun automatisme ne descend, en secondes. */
    public static final double RUSTY_MIN_INTERVAL = 0.5;
    /** Défi « Fusion lourde » : facteur appliqué au nombre de générateurs qu'il faut pour fusionner. */
    public static final int HEAVY_FUSION_FACTOR = 2;
    /** Défi « Particules volatiles » : part des particules possédées qui disparaît chaque seconde. */
    public static final double VOLATILE_LOSS_PER_SECOND = 0.50;
    /**
     * Défi « Désintégration » : chance qu'a chaque exemplaire de disparaître, par seconde. À
     * 0,02, sa demi-vie est de 35 secondes : un tableau complet de 811 exemplaires en perd seize
     * par seconde, et il faut synthétiser plus vite que cela pour le finir.
     */
    public static final double DECAY_RATE = 0.02;

    /** Récompense de « Rouille » : le délai des automatismes ordinaires est divisé par ce nombre. */
    public static final double REWARD_AUTOMATION_DIVISOR = 1.25;
    /** Récompense de « Fusion lourde » : ce que vaut alors la prime de groupe, à la place de {@link #FUSION_GROUP_BONUS}. */
    public static final double REWARD_GROUP_BONUS = 0.20;
    /** Récompense de « Particules volatiles » : ce qui s'ajoute au multiplicateur de chaque palier de vitesse. */
    public static final double REWARD_MILESTONE_EXTRA = 1;
    /** Récompense d'« Amnésie » : les améliorations payées en atomes coûtent ce nombre de fois moins. */
    public static final double REWARD_ATOM_UPGRADE_DIVISOR = 2;
    /** Récompense d'« Éléments inertes » : la force de chaque élément est multipliée par ce nombre. */
    public static final double REWARD_ELEMENT_STRENGTH = 1.15;
    /** Récompense de « Désintégration » : éléments en plus à chaque synthèse. */
    public static final int REWARD_EXTRA_ELEMENTS = 1;

    /** Ce que chaque succès obtenu ajoute aux particules de chaque création (0.01 = +1 %). Les succès s'additionnent. */
    public static final double ACHIEVEMENT_PARTICLES = 0.01;
    /** Secondes de jeu entre deux vérifications des succès : inutile de les regarder à chaque image. */
    static final double ACHIEVEMENT_CHECK_SECONDS = 1;

    /** Matière noire laissée par chaque explosion du tableau périodique. */
    public static final BigNum DARK_MATTER_PER_EXPLOSION = BigNum.ONE;

    /** Taille de départ de la matière noire, en mètres : celle d'un proton. */
    public static final BigNum DARK_MATTER_START_SIZE = BigNum.of(1, -15);

    /**
     * Élan que la matière noire donne à la croissance de sa taille, par seconde d'appui et par racine carrée de la
     * matière noire gagnée, avant le facteur d'avancement (0,1 = +10 % par seconde tant qu'elle a la taille d'un proton,
     * avec une matière noire). Voir {@link #darkMatterGrowthPerSecond()}. Version 0.307 : 0,003 par matière noire
     * avant ; la matière noire comptée entière montait jusqu'à 10⁵ à la fin du deuxième acte et emballait la taille. Avec
     * la racine, la branche de taille de l'arbre s'étale sur le deuxième acte du premier univers (Speedrunner, graine 201) :
     * les premiers paliers dans le quart d'heure, Débordement (le mont Everest) vers une heure, l'univers observable vers
     * la fin.
     */
    public static final double DARK_MATTER_GROWTH_PER_UNIT = Balance.Knob.DARK_MATTER_GROWTH_PER_UNIT.value();

    /**
     * Résistance de la matière noire à sa propre croissance : la vitesse est divisée par sa taille (comptée en protons)
     * élevée à cette puissance. Avec 0,25 (version 0.307 ; 0,1 avant), elle est divisée par dix chaque fois que la taille
     * est multipliée par dix mille : doubler l'élan (matière noire, arbre, avancement) ou le temps d'appui fait gagner
     * 1,2 ordre de grandeur (trois avec 0,1). Avec 0,1 et un élan qui montait jusqu'à 10²², la taille passait de 0,1 mm à
     * 10²⁹ m en cinq minutes après la première explosion, puis jusqu'à 10²⁵⁰ m : les paliers et toute la branche de
     * taille tombaient d'un coup. Elle s'étale maintenant, du proton à l'univers observable, sur le deuxième acte.
     */
    public static final double DARK_MATTER_RESISTANCE = Balance.Knob.DARK_MATTER_RESISTANCE.value();

    /**
     * Le poids de l'avancement de la partie dans l'élan de la matière noire (version 0.307) : voir
     * {@link #darkMatterProgressFactor()}.
     */
    public static final double DARK_MATTER_PROGRESS_WEIGHT = 3;

    /** Au-delà de ce nombre de particules par tick, on ne les compte plus une par une. */
    static final long WHOLE_PARTICLES_MAX_EXPONENT = 15;

    /**
     * Pas de calcul maximal, en secondes, quand un bonus dépend du temps : un long tick
     * (retour après une absence) est alors découpé pour que le bonus monte progressivement.
     */
    static final double MAX_STEP = 1.0;

    /** Nombre maximal d'actions d'un automatisme par pas de calcul : un garde-fou contre les boucles sans fin. */
    static final int MAX_AUTO_ACTIONS_PER_STEP = 100;

    /** Nombre maximal de niveaux achetés par un achat groupé : un garde-fou, jamais atteint en jeu. */
    public static final int MAX_BULK = 10_000;

    final GameState state;
    final Map<String, Upgrade> upgrades = new LinkedHashMap<>();
    final Map<String, Automation> automations = new LinkedHashMap<>();
    final Map<String, DarkUpgrade> darkUpgrades = new LinkedHashMap<>();
    /**
     * Les voies de chaque bifurcation de l'arbre, dans l'ordre du catalogue, rangées une fois. Le style
     * d'une case (présence ou absence) les relit à chaque pas de jeu.
     */
    final Map<String, List<DarkUpgrade>> darkForks = new HashMap<>();
    final Map<String, Molecule> molecules = new LinkedHashMap<>();
    final List<Molecule> moleculeList = Molecules.DEFAULT;
    final Map<String, SpaceUpgrade> spaceUpgrades = new LinkedHashMap<>();
    final Map<String, Assembly> assemblies = new LinkedHashMap<>();
    final Map<String, Body> bodies = new LinkedHashMap<>();
    /** Pour chaque assemblage : l'astre qui est fait de lui. */
    final Map<String, Body> bodyByAssembly = new HashMap<>();
    /** Les catalogues en listes, faites une fois : ils ne changent pas après la construction, et sont demandés à chaque image. */
    List<SpaceUpgrade> spaceUpgradeList;
    List<Assembly> assemblyList;
    List<Body> bodyList;
    /** Le nombre de molécules rassemblées dans chaque état, recalculé seulement quand leur liste change. */
    final Map<Molecule.State, Long> gatheredByState = new EnumMap<>(Molecule.State.class);
    int gatheredByStateVersion = -1;
    /** L'espace occupé par les molécules, recalculé seulement quand leur liste change. */
    BigNum occupiedSpace = BigNum.ZERO;
    int occupiedSpaceVersion = -1;
    BigNum reservedSpace = BigNum.ZERO;
    int reservedSpaceVersion = -1;
    /** Ce que donnent les molécules créées, recalculé seulement quand leur liste change. */
    final Map<Molecule.Stat, Double> moleculeBoosts = new EnumMap<>(Molecule.Stat.class);
    /** Les exemplaires de plus que les molécules accordent à chaque élément, par numéro atomique (version 0.170 : un tableau, lu à chaque tirage). */
    final int[] elementUncaps = new int[PeriodicTable.ELEMENTS.size() + 1];
    int moleculeBonusesVersion = -1;
    /** Ce par quoi les améliorations d'espace acquises multiplient chaque grandeur, recalculé avec les bonus des molécules. */
    final Map<Molecule.Stat, Double> upgradeBoosts = new EnumMap<>(Molecule.Stat.class);
    final Map<String, DarkAutomation> darkAutomations = new LinkedHashMap<>();
    final Map<String, Achievement> achievements = new LinkedHashMap<>();
    /** Les succès obtenus depuis le dernier appel à {@link #takeNewAchievements()}, pour les annoncer. */
    final List<Achievement> newAchievements = new ArrayList<>();
    double achievementTimer = 0;
    /** Le cumul des bonus propres des succès, recalculé quand leur nombre change. */
    final EnumMap<Achievement.Bonus, Double> achievementBonuses = new EnumMap<>(Achievement.Bonus.class);
    int achievementBonusesFor = -1;
    final RandomGenerator random;

    /** Bonus des éléments, recalculés seulement quand la collection change. */
    ElementBonuses elementBonuses = ElementBonuses.of(Map.of());
    int elementBonusesVersion = -1;
    double elementBonusesStrength = 1;
    /**
     * La chance des familles rares et le double tirage, gardés à part des autres bonus des éléments : la
     * synthèse les relit à chaque tirage ({@link idle.core.elements.ElementBonuses#luckAndDoubleDraw}).
     */
    double[] elementLuck = {1, 0};
    int elementLuckVersion = -1;
    double elementLuckStrength = 1;
    /** Les bonus d'une collection vide : ceux du défi où les éléments sont inertes. */
    static final ElementBonuses NO_BONUSES = ElementBonuses.of(Map.of());

    /**
     * Vrai si l'effet de cette bulle de l'arbre agit : elle est achetée. Ses effets touchent tous les
     * étages du moteur, d'où ce raccourci ici, tout en bas. Une mesure peut couper l'effet d'une bulle
     * achetée ({@code bulle:NOM}, {@link GameStateBase#testBlock}) ; les bots le font pour celle du jeune arbre, à droite.
     * La bulle compte toujours comme achetée pour l'arbre (liens, skins) : seul son effet manque.
     */
    final boolean hasBubble(GameUniverse.TreeBubble bubble) {
        return state.treeBubbleBought(bubble.ordinal()) && !bubbleEffectBlocked(bubble);
    }

    /** Le niveau de cette bulle de l'arbre, pour ses effets : 0 si elle n'est pas achetée, ou si une mesure coupe son effet. */
    final int bubbleLevel(GameUniverse.TreeBubble bubble) {
        return bubbleEffectBlocked(bubble) ? 0 : Math.min(bubble.maxLevel(), state.treeBubbleLevel(bubble.ordinal()));
    }

    /** Vrai si une mesure coupe l'effet de cette bulle : jamais dans une partie ordinaire. */
    private boolean bubbleEffectBlocked(GameUniverse.TreeBubble bubble) {
        return state.testBlocking() && state.testBlocked("bulle:" + bubble.name());
    }

    /** Ce que chaque ordre de grandeur de hadrons d'une sorte ajoute à son bonus : +25 %. */
    public static final double HADRON_BOOST_STEP = Balance.Knob.HADRON_BOOST_STEP.value();

    /**
     * Le bonus d'une sorte de hadrons : ×(1 + {@link #HADRON_BOOST_STEP} × log₁₀(1 + n)), n ceux
     * qu'on en a ; 1 sans eux. Pour ceux qui baissent un prix, le prix est divisé d'autant.
     */
    public final double hadronBoost(Hadron hadron) {
        long count = state.hadrons(hadron);
        return count <= 0 ? 1 : 1 + HADRON_BOOST_STEP * Math.log10(1 + (double) count);
    }

    /** Les gluons : les quarks liés dans tous les hadrons qu'on a. */
    public final long gluons() {
        long total = 0;
        for (Hadron hadron : Hadron.values()) total += state.hadrons(hadron) * hadron.quarkCount();
        return total;
    }

    /** Vrai une fois ce palier de gluons atteint : ce qu'il fait garder agit. */
    public final boolean isGluonMilestoneReached(GluonMilestone milestone) { return gluons() >= milestone.gluons(); }
}
