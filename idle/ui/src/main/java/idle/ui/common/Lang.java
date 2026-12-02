package idle.ui.common;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Version 0.328 : la langue du jeu. Le jeu s'écrit en français ; en anglais, chaque texte affiché se cherche dans un
 * dictionnaire ({@code idle/ui/lang/en.txt}), le texte français pour clé. Un texte absent du dictionnaire reste en
 * français, sans rien casser. Sans JavaFX : {@link LangScene} l'applique à la fenêtre.
 *
 * <p>Le dictionnaire a une entrée par ligne, le français puis l'anglais, séparés par une tabulation ; {@code #} en tête
 * de ligne pour un commentaire ; {@code \n} y est un retour à la ligne. Un modèle peut garder des parties variables,
 * notées {@code {0}}, {@code {1}}… {@code {12}} : elles se recopient, traduites à leur tour (« Skins ({0}) » →
 * « Skins ({0}) », « Point {0} enregistré. » → « Checkpoint {0} saved. »).
 */
public final class Lang {
    private Lang() {}

    /** Les langues du jeu. */
    public enum Language {
        FR("Français"),
        EN("English");

        private final String label;

        Language(String label) { this.label = label; }

        /** Son nom, dans sa langue. */
        public String label() { return label; }
    }

    /** Un modèle à parties variables : son motif, et le texte anglais où les recopier. */
    record Template(Pattern pattern, String english, int[] order, String head, String tail, int fixed, String[] inner) {
    }

    private static Language current = Language.FR;
    private static Map<String, String> exact;
    private static List<Template> templates;
    /**
     * Une traduction, et ce qu'elle laisse en français : le nombre de caractères des morceaux restés tels quels alors
     * qu'ils ont des mots. Zéro : tout est traduit.
     */
    record Reading(String text, int left) {
        /** Le texte tel quel : rien de traduit, tout reste s'il a des mots. */
        static Reading none(String french) {
            return new Reading(french, looksFrench(french) ? french.length() : 0);
        }
    }

    /**
     * Version 0.331 : une donnée qui ne se traduit pas (un chemin de fichier, un identifiant) ne compte pas comme du
     * français laissé : « Sauvegardée il y a 4 s. Fichier : C:\Users\…\essai.sav » se traduit avec son chemin.
     */
    private static final Pattern DATA = Pattern.compile("^\\S*[\\\\/_@]\\S*$|^\\S+\\.(sav|txt|png|jpg|properties)$");

    /** Les lectures qu'un texte demandé peut essayer, morceaux compris : au-delà, la recherche s'arrête. */
    static final int BUDGET = 6_000;
    private static int budget = BUDGET;

    /**
     * Vrai si ce texte resté tel quel compte comme du français laissé : un mot d'au moins trois lettres ou un petit mot
     * français. Un symbole (« Fe », « fm »), une formule (« HCN », « SiH₄ »), un chemin de fichier n'en sont pas.
     */
    static boolean looksFrench(String text) {
        String bare = text.strip();
        if (DATA.matcher(bare).find() || FORMULA.matcher(bare).matches()) return false;
        return FRENCHISH.matcher(text).find();
    }

    private static final Pattern FRENCHISH = Pattern.compile(
            "\\p{L}{3}|(?<!\\p{L})(?:à|le|la|de|du|en|et|ou|un|au|il|ne|se|sa|ce|y)(?!\\p{L})");

    /** Ce qui a déjà été lu : un texte qui revient ne se recherche pas deux fois. */
    private static final Map<String, Reading> MEMO = new HashMap<>();
    private static final Map<String, Reading> PARTIAL = new HashMap<>();

    /** La langue choisie. */
    public static Language current() { return current; }

    /** Choisit la langue ; la fenêtre se retraduit à son prochain rafraîchissement. */
    public static void set(Language language) { current = language == null ? Language.FR : language; }

    /** Vrai en anglais. */
    public static boolean english() { return current == Language.EN; }

    /** Ce texte dans la langue choisie : lui-même en français, ou quand le dictionnaire ne le connaît pas. */
    public static String tr(String french) {
        if (current == Language.FR || french == null || french.isEmpty()) return french;
        listener.accept(french);
        // Un nombre, un signe : rien à chercher (les dessins en écrivent à chaque image).
        if (!WORD.matcher(french).find()) return french;
        load();
        // Un texte déjà traduit (une page qui écrit son texte traduit, puis la passe sur la fenêtre) reste tel quel.
        if (OUTPUT.contains(french)) return french;
        // Version 0.331 : un texte qui ne change que par ses nombres (une production qui monte à chaque image) reprend
        // la traduction de sa forme, ses nombres remis à leur place : la recherche ne se refait pas à chaque image.
        List<String> numbers = new ArrayList<>();
        String shape = shape(french, numbers);
        Shape known = numbers.isEmpty() ? null : SHAPES.get(shape);
        String english;
        if (known != null) {
            english = known.fill(numbers);
        } else {
            budget = BUDGET;
            Reading reading = translate(french, 0);
            if (reading.left() > 0) trace(french);
            english = reading.text();
            // L'anglais colle ses deux points et ses points-virgules, même ceux qu'une partie variable a gardés.
            if (!english.equals(french)) english = english.replace(" : ", ": ").replace(" ; ", "; ");
            if (!numbers.isEmpty()) {
                Shape learned = Shape.of(english, numbers);
                if (learned != null) {
                    if (SHAPES.size() > 20_000) SHAPES.clear();
                    SHAPES.put(shape, learned);
                }
            }
        }
        if (!english.equals(french)) {
            if (OUTPUT.size() > 50_000) OUTPUT.clear();
            OUTPUT.add(english);
        }
        return english;
    }

    /** Un nombre écrit dans un texte : entier, décimal, en notation scientifique, signé ; pas un chiffre collé à un mot. */
    private static final Pattern NUMBER = Pattern.compile("(?<![\\p{L}\\d.])[+−-]?\\d+(?:\\.\\d+)?(?:e[+−-]?\\d+)?(?![\\p{L}\\d])");
    /** Ce qui tient la place d'un nombre dans la forme d'un texte. */
    private static final char MARK = '\uE000';

    /** La forme d'un texte : ses nombres remplacés par une marque, et relevés dans {@code numbers}. */
    static String shape(String text, List<String> numbers) {
        if (text.indexOf(MARK) >= 0) return text;
        Matcher matcher = NUMBER.matcher(text);
        StringBuilder out = new StringBuilder();
        int at = 0;
        while (matcher.find()) {
            numbers.add(matcher.group());
            out.append(text, at, matcher.start()).append(MARK);
            at = matcher.end();
        }
        return out.append(text, at, text.length()).toString();
    }

    /** La traduction d'une forme : l'anglais avec ses marques, et pour chacune le rang du nombre français qui y va. */
    record Shape(String english, int[] order) {
        /**
         * La forme de cette traduction, si ses nombres sont ceux du français (dans un autre ordre, s'ils sont tous
         * différents) ; sinon {@code null}, et le texte se traduira entier à chaque fois.
         */
        static Shape of(String english, List<String> french) {
            List<String> found = new ArrayList<>();
            String shape = shape(english, found);
            if (found.size() != french.size()) return null;
            int[] order = new int[found.size()];
            for (int k = 0; k < found.size(); k++) {
                if (found.get(k).equals(french.get(k))) {
                    order[k] = k;
                    continue;
                }
                int first = french.indexOf(found.get(k));
                if (first < 0 || first != french.lastIndexOf(found.get(k))) return null;
                order[k] = first;
            }
            return new Shape(shape, order);
        }

        /** L'anglais de ces nombres-ci. */
        String fill(List<String> numbers) {
            StringBuilder out = new StringBuilder();
            int k = 0;
            for (int i = 0; i < english.length(); i++) {
                char c = english.charAt(i);
                if (c == MARK && k < order.length) out.append(numbers.get(order[k++]));
                else out.append(c);
            }
            return out.toString();
        }
    }

    private static final Map<String, Shape> SHAPES = new HashMap<>();

    /**
     * Version 0.331 : lancé avec {@code -Didle.lang.trace=fichier}, le jeu note dans ce fichier chaque texte qu'il n'a
     * pas su traduire en entier, une fois chacun : de quoi compléter le dictionnaire en jouant.
     */
    private static final String TRACE = System.getProperty("idle.lang.trace");
    private static final java.util.Set<String> TRACED = new java.util.HashSet<>();

    private static void trace(String french) {
        if (TRACE == null || !TRACED.add(french)) return;
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of(TRACE), french.replace("\n", "\\n") + "\n",
                    StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException ignored) {
            // la trace n'est qu'une aide : le jeu continue sans elle
        }
    }

    private static java.util.function.Consumer<String> listener = text -> { };

    /** Version 0.331 : pour les essais, chaque texte demandé en anglais ({@code null} : plus personne n'écoute). */
    public static void listen(java.util.function.Consumer<String> heard) { listener = heard == null ? text -> { } : heard; }

    /** Les traductions déjà rendues : les retraduire les abîmerait (« Profile » n'est pas « Profil » suivi d'un e). */
    private static final java.util.Set<String> OUTPUT = new java.util.HashSet<>();

    /**
     * Version 0.330 : la traduction complète. Un texte exact ; sinon chaque lecture possible, et la première qui traduit
     * tout l'emporte, sinon celle qui laisse le moins de français : un modèle, dont chaque partie variable se traduit à
     * son tour (« Plan suivi : Réglages ») ; le texte coupé à ses séparateurs (retours à la ligne, « · », « ; »…) ; le
     * texte débarrassé de ses bords (signes, ponctuation, compte entre parenthèses) ; un bout connu au milieu.
     */
    private static Reading translate(String french, int depth) {
        String found = exact.get(french);
        if (found != null) return new Reading(found, 0);
        // Une phrase prise sans son point (coupée par un modèle) se reconnaît avec lui, puis le rend.
        String dotted = exact.get(french + ".");
        if (dotted != null && dotted.endsWith(".")) return new Reading(dotted.substring(0, dotted.length() - 1), 0);
        if (!WORD.matcher(french).find()) return new Reading(french, 0);
        // Un nom pris en minuscule au milieu d'une phrase (« fait de roche sableuse ») se cherche avec sa majuscule.
        if (Character.isLowerCase(french.charAt(0))) {
            String capital = exact.get(Character.toUpperCase(french.charAt(0)) + french.substring(1));
            if (capital != null && !capital.isEmpty()) return new Reading(lowerFirst(capital), 0);
        }
        Reading memo = MEMO.get(french);
        if (memo != null) return memo;
        // Une lecture incomplète ne vaut que pour la profondeur où elle a été faite (plus bas, la recherche est coupée
        // plus court) : elle se retient avec elle.
        String deep = depth + "\u0000" + french;
        Reading partial = PARTIAL.get(deep);
        if (partial != null) return partial;
        // Une recherche qui s'éternise (un long texte que rien ne reconnaît) s'arrête : le reste reste tel quel.
        if (--budget < 0) return Reading.none(french);
        Reading best = Reading.none(french);
        if (depth <= 4) {
            // Un long texte se coupe d'abord à ses séparateurs : ses phrases sont dans le dictionnaire, alors qu'un modèle
            // qui le prendrait entier ferait chercher longtemps des parties trop longues.
            boolean longText = french.length() > 120;
            for (int way = 0; way < 6 && best.left() > 0; way++) {
                Reading reading = switch (way) {
                    case 0 -> longText ? bySeparators(french, depth) : byTemplate(french, depth);
                    case 1 -> longText ? byTemplate(french, depth) : bySeparators(french, depth);
                    case 2 -> byTrim(french, depth);
                    case 3 -> byNumbers(french, depth);
                    case 4 -> byWords(french, depth);
                    default -> byPieces(french, depth);
                };
                if (reading != null && reading.left() < best.left()) best = reading;
            }
        }
        // Une lecture incomplète trouvée en profondeur a pu être coupée court : seule une lecture complète, ou faite
        // depuis le haut, se retient.
        if (budget < 0) return best; // une recherche coupée faute de temps ne se retient pas
        if (MEMO.size() > 50_000) MEMO.clear();
        if (PARTIAL.size() > 50_000) PARTIAL.clear();
        if (best.left() > 0) PARTIAL.put(deep, best);
        else MEMO.put(french, best);
        return best;
    }

    /** Les séparateurs qui coupent un texte composé en morceaux traduisibles un à un, du plus fort au plus faible. */
    private static final String[] SEPARATORS = {"\n", " · ", " | ", " ; ", " — ", " … ", ". ", " : ", ": ", ", ", " + ", " et ", " ou "};

    private static final java.util.Set<String> WEAK = java.util.Set.of(", ", " : ", ": ", " + ", " et ", " ou ");

    /**
     * Le texte coupé à ce séparateur, hors des parenthèses : « la brane (sa corde se tend, puis part) » ne se coupe
     * pas à sa virgule.
     */
    static String[] splitOutside(String text, String separator) {
        // Les séparateurs forts (lignes, phrases, tirets) coupent partout, comme le dictionnaire a été découpé.
        if (!WEAK.contains(separator)) return text.split(Pattern.quote(separator), -1);
        List<String> pieces = new ArrayList<>();
        int depth = 0, from = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(' || c == '«') depth++;
            else if ((c == ')' || c == '»') && depth > 0) depth--;
            else if (depth == 0 && text.startsWith(separator, i)) {
                pieces.add(text.substring(from, i));
                from = i + separator.length();
                i = from - 1;
            }
        }
        pieces.add(text.substring(from));
        return pieces.toArray(new String[0]);
    }

    /** Ce que devient chaque séparateur en anglais : les deux points et points-virgules collés, « et », « ou » traduits. */
    private static String glue(String separator) {
        return switch (separator) {
            case " : " -> ": ";
            case " ; " -> "; ";
            case " et " -> " and ";
            case " ou " -> " or ";
            default -> separator;
        };
    }

    /**
     * Le modèle qui reconnaît ce texte en laissant le moins de français (« {0} matière noire » laisserait « ✓ Défis
     * de » dans « ✓ Défis de matière noire », qui se lit mieux autrement). Un modèle qui laisse plus de la moitié du
     * texte n'est pas une lecture : « Arbre{0} » ne prend pas « Arbre de matière noire ».
     */
    private static Reading byTemplate(String french, int depth) {
        Reading best = null;
        for (Template template : candidates(french)) {
            if (!possible(template, french)) continue;
            Matcher matcher = template.pattern().matcher(french);
            if (!matcher.matches()) continue;
            if (splitsWord(french, matcher)) continue;
            int count = template.order().length;
            String[] parts = new String[count];
            Reading[] read = new Reading[count];
            for (int k = 0; k < count; k++) {
                parts[k] = matcher.group(k + 1);
                read[k] = translate(parts[k], depth + 1);
            }
            // Deux parties que sépare un seul espace (« {0} {1} » : une molécule et sa formule) se départagent mal ; la
            // coupure se cherche à chaque espace, et celle qui laisse le moins de français l'emporte.
            for (int k = 0; k + 1 < count; k++) {
                if (read[k].left() + read[k + 1].left() == 0 || !" ".equals(between(template, k))) continue;
                String joined = parts[k] + " " + parts[k + 1];
                if (joined.length() > 60) continue; // un nom et sa formule, pas une phrase
                for (int at = joined.indexOf(' '); at > 0; at = joined.indexOf(' ', at + 1)) {
                    Reading first = translate(joined.substring(0, at), depth + 1);
                    Reading second = translate(joined.substring(at + 1), depth + 1);
                    if (first.left() + second.left() < read[k].left() + read[k + 1].left()) {
                        parts[k] = joined.substring(0, at);
                        parts[k + 1] = joined.substring(at + 1);
                        read[k] = first;
                        read[k + 1] = second;
                    }
                }
            }
            String english = template.english();
            int left = 0;
            for (int k = 0; k < count; k++) {
                left += read[k].left();
                english = english.replace("{" + template.order()[k] + "}", read[k].text());
            }
            if (left * 2 > french.length()) continue;
            if (best == null || left < best.left()) best = new Reading(english, left);
            if (left == 0) break;
        }
        return best;
    }

    /** Le texte fixe d'un modèle entre sa partie {@code k} et la suivante, dans l'ordre du français. */
    private static String between(Template template, int k) {
        return k < template.inner().length ? template.inner()[k] : "";
    }

    /** Vrai si une partie variable commence ou finit au milieu d'un mot (« Profil{0} » ne lit pas « Profile »). */
    private static boolean splitsWord(String text, Matcher matcher) {
        for (int k = 1; k <= matcher.groupCount(); k++) {
            if (cuts(text, matcher.start(k)) || cuts(text, matcher.end(k))) return true;
        }
        return false;
    }

    /** Vrai si cette position tombe entre deux lettres. */
    private static boolean cuts(String text, int at) {
        return at > 0 && at < text.length() && Character.isLetter(text.charAt(at - 1)) && Character.isLetter(text.charAt(at));
    }

    /**
     * Le texte coupé à un séparateur, chaque morceau traduit à son tour : le premier séparateur qui laisse tout traduit,
     * sinon celui qui laisse le moins de français.
     */
    private static Reading bySeparators(String french, int depth) {
        Reading best = null;
        int tried = 0;
        for (String separator : SEPARATORS) {
            if (!french.contains(separator)) continue;
            // Les trois plus forts au plus, et le seul plus fort pour un long texte : la recherche reste courte.
            if (++tried > (french.length() > 200 ? 1 : 3)) break;
            String[] pieces = splitOutside(french, separator);
            if (pieces.length < 2) continue;
            List<String> out = new ArrayList<>();
            int left = 0;
            for (int i = 0; i < pieces.length; i++) {
                String piece = pieces[i];
                Reading english = piece.isEmpty() ? new Reading(piece, 0) : translate(piece, depth + 1);
                // « . » coupe une phrase : le morceau garde son point pour être reconnu, puis le rend au séparateur.
                if (separator.equals(". ") && i < pieces.length - 1 && english.left() > 0) {
                    Reading withDot = translate(piece + ".", depth + 1);
                    if (withDot.left() < english.left() && withDot.text().endsWith(".")) {
                        english = new Reading(withDot.text().substring(0, withDot.text().length() - 1), withDot.left());
                    }
                }
                left += english.left();
                out.add(english.text());
            }
            Reading reading = new Reading(String.join(glue(separator), out), left);
            if (best == null || reading.left() < best.left()) best = reading;
            if (best.left() == 0) break;
            // Coupé seulement au premier : « Métaux pauvres : Réduisent les prix : vitesse… » garde sa fin entière.
            if (pieces.length > 2) {
                int at = pieces[0].length();
                Reading head = translate(french.substring(0, at), depth + 1);
                Reading rest = translate(french.substring(at + separator.length()), depth + 1);
                Reading first = new Reading(head.text() + glue(separator) + rest.text(), head.left() + rest.left());
                if (first.left() < best.left()) best = first;
                if (best.left() == 0) break;
            }
        }
        return best;
    }

    /**
     * Version 0.331 : un nombre devant ou derrière des mots (« 100 molécules créées », « Métaux pauvres ×3 »,
     * « Atomes par fusion +200 % », « haut : 113 062 ») : les mots se traduisent, le nombre reste.
     */
    private static Reading byNumbers(String french, int depth) {
        Matcher lead = LEADING_NUMBER.matcher(french);
        if (lead.matches()) {
            Reading rest = translate(lead.group(2), depth + 1);
            if (rest.left() == 0) return new Reading(lead.group(1) + rest.text(), 0);
        }
        int cut = numberTail(french);
        if (cut > 0) {
            Reading head = translate(french.substring(0, cut), depth + 1);
            String number = french.substring(cut);
            if (number.startsWith(" : ")) number = number.substring(1);
            if (head.left() == 0) return new Reading(head.text() + number, 0);
        }
        return null;
    }

    private static final Pattern LEADING_NUMBER = Pattern.compile("^([×÷]?[+−\\-]?\\d[\\d  .,e/+]*(?: ?%)?\\s+)(\\D.*)$", Pattern.DOTALL);

    /**
     * Où commence le nombre qui finit ce texte (« Métaux pauvres ×3 » : 14, « haut : 113 062 » : 4), ou -1. Lu à la main
     * depuis la fin : un motif qui le chercherait hésiterait sans fin sur un long texte.
     */
    static int numberTail(String text) {
        int i = text.length();
        if (text.endsWith(" %") || text.endsWith(" s")) i -= 2;
        int digitsEnd = i;
        boolean digit = false;
        while (i > 0) {
            char c = text.charAt(i - 1);
            if (Character.isDigit(c)) digit = true;
            else if (!(c == ' ' || c == '\u00a0' || c == '\u202f' || c == '.' || c == ',' || c == 'e' || c == '/' || c == '+')) break;
            i--;
        }
        if (!digit || i == digitsEnd) return -1;
        // Le nombre commence à son premier chiffre ou signe, pas aux espaces qui le précèdent.
        while (i < digitsEnd && !Character.isDigit(text.charAt(i)) && text.charAt(i) != '+') i++;
        if (i > 0 && "−-".indexOf(text.charAt(i - 1)) >= 0) i--;
        if (i > 0 && "×÷".indexOf(text.charAt(i - 1)) >= 0) i--;
        while (i > 0 && text.charAt(i - 1) == ' ') i--;
        if (i > 0 && text.charAt(i - 1) == ':') {
            i--;
            while (i > 0 && text.charAt(i - 1) == ' ') i--;
        }
        if (i == 0 || !Character.isLetter(text.charAt(i - 1)) && text.charAt(i - 1) != ')') return -1;
        return i;
    }

    /**
     * Version 0.331 : un petit mot qui relie (« ou ✓ Fusion riche », « dont 3 automatiques ») se traduit seul, le reste
     * à son tour ; et un nom suivi d'une précision entre parenthèses (« Croissance continue (particules) »).
     */
    private static Reading byWords(String french, int depth) {
        for (String[] word : LINKS) {
            if (!french.startsWith(word[0]) || french.length() == word[0].length()) continue;
            Reading rest = translate(french.substring(word[0].length()), depth + 1);
            if (rest.left() == 0) return new Reading(word[1] + rest.text(), 0);
        }
        // Une molécule suivie de sa formule (« Chlorure de lithium LiCl ») : le nom se traduit, la formule reste.
        int space = french.lastIndexOf(' ');
        if (space > 0 && FORMULA.matcher(french.substring(space + 1)).matches()) {
            Reading name = translate(french.substring(0, space), depth + 1);
            if (name.left() == 0) return new Reading(name.text() + french.substring(space), 0);
        }
        Matcher aside = ASIDE.matcher(french);
        if (aside.matches()) {
            Reading name = translate(aside.group(1), depth + 1);
            Reading inside = translate(aside.group(2), depth + 1);
            Reading after = aside.group(3).isEmpty() ? new Reading("", 0) : translate(aside.group(3), depth + 1);
            int left = name.left() + inside.left() + after.left();
            if (left < french.length()) return new Reading(name.text() + " (" + inside.text() + ")" + after.text(), left);
        }
        return null;
    }

    private static final String[][] LINKS = {{"ou ", "or "}, {"et ", "and "}, {"dont ", "of which "}, {"soit ", "i.e. "},
            {"puis ", "then "}, {"sinon ", "otherwise "}};
    private static final Pattern FORMULA = Pattern.compile("(?:[A-Z][a-z]?[0-9₀-₉]*|\\((?:[A-Z][a-z]?[0-9₀-₉]*)+\\)[0-9₀-₉]*)+");
    private static final Pattern ASIDE = Pattern.compile("^(.*?\\S) \\(([^()]+)\\)(\\W*)$", Pattern.DOTALL);

    /** Ce texte avec sa première lettre en minuscule, sauf un sigle (« HP » reste « HP »). */
    private static String lowerFirst(String text) {
        if (text.length() > 1 && Character.isUpperCase(text.charAt(1))) return text;
        return Character.toLowerCase(text.charAt(0)) + text.substring(1);
    }

    /**
     * Un texte entouré d'espaces, de ponctuation ou de signes (le signe d'état devant le nom d'une carte, « ○ Couplage »,
     * un compte entre parenthèses au bout) se traduit sans eux, puis les retrouve, à l'anglaise : guillemets anglais,
     * deux points collés au mot.
     */
    private static Reading byTrim(String french, int depth) {
        Matcher count = COUNT.matcher(french);
        if (count.matches()) {
            Reading english = translate(count.group(1), depth + 1);
            if (english.left() == 0) return new Reading(english.text() + count.group(2), 0);
        }
        Matcher sign = SIGN.matcher(french);
        if (sign.matches()) {
            Reading english = translate(sign.group(2), depth + 1);
            if (english.left() == 0) return new Reading(sign.group(1) + " " + english.text(), 0);
        }
        Matcher edges = EDGES.matcher(french);
        if (!edges.matches()) return null;
        String head = edges.group(1).replace("« ", "“").replace("«", "“");
        // D'abord le début seul (« ✓ Encore ! », « ✓ Le collisionneur (son de fond) » gardent leur fin), puis les deux.
        if (!edges.group(1).isEmpty() && !edges.group(3).isEmpty()) {
            Reading english = translate(french.substring(edges.group(1).length()), depth + 1);
            if (english.left() == 0) return new Reading(head + english.text(), 0);
        }
        String core = edges.group(2);
        if (core.isEmpty() || core.length() == french.length()) return null;
        Reading english = translate(core, depth + 1);
        String tail = edges.group(3).replace(" »", "”").replace("»", "”");
        if (tail.startsWith(" :") || tail.startsWith(" ;") || tail.startsWith(" !") || tail.startsWith(" ?")) tail = tail.substring(1);
        return new Reading(head + english.text() + tail, english.left());
    }

    /** Un compte entre parenthèses au bout d'un nom, avec son unité : « Le fond de la fenêtre (6) », « (15 fm) ». */
    private static final Pattern COUNT = Pattern.compile("^(.+?)( \\(\\d[\\d.,e+/ ]*(?:[a-zµ]{1,3})?\\))$", Pattern.DOTALL);

    /** Un signe d'état écrit en lettre (runes, ou « P », « A »… des lettres) devant le nom d'une carte. */
    private static final Pattern SIGN = Pattern.compile("^([\\p{L}&&\\P{IsLatin}]|[A-Z]) (.+)$", Pattern.DOTALL);

    /** Les bords d'un texte : tout ce qui n'est ni lettre ni chiffre. */
    private static final Pattern EDGES = Pattern.compile("^([^\\p{L}\\p{N}]*)(.*?)([^\\p{L}\\p{N}]*)$", Pattern.DOTALL);

    /**
     * Version 0.330 : un texte que le jeu assemble par bouts (« Exemples : » suivi de nombres, un nombre suivi de
     * « particules », « , le prochain donne » au milieu) se reconnaît à un bout connu ; ce qui l'entoure se traduit à son
     * tour, ou n'a pas de mot à traduire.
     */
    private static Reading byPieces(String french, int depth) {
        // Un long texte se lit par ses phrases, pas par ses bouts.
        if (french.length() > 300) return null;
        int tries = 0;
        // Les bouts qui commencent par un des triplets du texte, les plus longs d'abord : les autres n'y sont pas.
        java.util.Set<String> seen = new java.util.HashSet<>();
        List<String> found = new ArrayList<>();
        for (int i = 0; i + KEY <= french.length(); i++) {
            List<String> starting = fragments.get(french.substring(i, i + KEY));
            if (starting == null) continue;
            for (String piece : starting) if (piece.length() < french.length() && seen.add(piece)) found.add(piece);
        }
        found.sort((a, b) -> Integer.compare(b.length(), a.length()));
        for (String piece : found) {
            if (piece.length() >= french.length()) continue;
            int at = french.indexOf(piece);
            if (at < 0 || cuts(french, at) || cuts(french, at + piece.length())) continue;
            // Quelques bouts au plus, les plus longs : un texte inconnu ne fait pas chercher sans fin.
            if (++tries > 6) return null;
            Reading before = translate(french.substring(0, at), depth + 1);
            if (before.left() > 0) continue;
            Reading after = translate(french.substring(at + piece.length()), depth + 1);
            if (after.left() > 0) continue;
            return new Reading(before.text() + exact.get(piece) + after.text(), 0);
        }
        return null;
    }

    /** Les bouts connus d'un texte assemblé (un espace ou une ponctuation à un bord au moins), les plus longs d'abord. */
    private static Map<String, List<String>> fragments = new HashMap<>();

    /** Les modèles qui peuvent répondre à ce texte : ceux de son début, ceux de sa fin, puis ceux sans bord fixe. */
    private static List<Template> candidates(String french) {
        List<Template> list = new ArrayList<>();
        List<Template> head = byHead.get(key(french, true));
        if (head != null) list.addAll(head);
        List<Template> tail = byTail.get(key(french, false));
        if (tail != null) list.addAll(tail);
        list.addAll(loose);
        return list;
    }

    private static String key(String text, boolean head) {
        if (text.length() < KEY) return null;
        return head ? text.substring(0, KEY) : text.substring(text.length() - KEY);
    }

    private static final int KEY = 3;
    private static Map<String, List<Template>> byHead = new HashMap<>();
    private static Map<String, List<Template>> byTail = new HashMap<>();
    private static List<Template> loose = new ArrayList<>();

    /** Le nombre d'entrées du dictionnaire : textes exacts et modèles. */
    public static int size() {
        load();
        return exact.size() + templates.size();
    }

    private static synchronized void load() {
        if (exact != null) return;
        Map<String, String> words = new HashMap<>();
        List<Template> patterns = new ArrayList<>();
        try (InputStream in = Lang.class.getResourceAsStream("/idle/ui/lang/en.txt")) {
            if (in != null) read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)), words, patterns);
        } catch (IOException | RuntimeException unreadable) {
            // le dictionnaire manque ou s'abîme : tout reste en français
        }
        // Les modèles les plus précis d'abord : plus de texte fixe, moins de parties variables.
        patterns.sort((a, b) -> Integer.compare(b.fixed(), a.fixed()));
        for (Template template : patterns) {
            String head = template.head().length() >= KEY ? template.head().substring(0, KEY) : null;
            String tail = template.tail().length() >= KEY ? template.tail().substring(template.tail().length() - KEY) : null;
            if (head != null) byHead.computeIfAbsent(head, k -> new ArrayList<>()).add(template);
            else if (tail != null) byTail.computeIfAbsent(tail, k -> new ArrayList<>()).add(template);
            else loose.add(template);
        }
        List<String> pieces = new ArrayList<>();
        for (String piece : words.keySet()) {
            if (piece.length() < KEY + 1 || !WORD.matcher(piece).find()) continue;
            boolean open = !Character.isLetterOrDigit(piece.charAt(0)) || !Character.isLetterOrDigit(piece.charAt(piece.length() - 1));
            if (open) pieces.add(piece);
        }
        pieces.sort((a, b) -> Integer.compare(b.length(), a.length()));
        Map<String, List<String>> byGram = new HashMap<>();
        for (String piece : pieces) byGram.computeIfAbsent(piece.substring(0, KEY), k -> new ArrayList<>()).add(piece);
        fragments = byGram;
        templates = patterns;
        exact = words;
    }

    /** Lit un dictionnaire : les textes exacts d'un côté, les modèles de l'autre. Les lignes mal formées sont écartées. */
    static void read(BufferedReader reader, Map<String, String> words, List<Template> patterns) throws IOException {
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            if (line.isBlank() || line.startsWith("#")) continue;
            int tab = line.indexOf('\t');
            if (tab <= 0 || tab == line.length() - 1) continue;
            String french = unescape(line.substring(0, tab));
            String english = unescape(line.substring(tab + 1));
            String[] formatted = slots(french, english);
            french = formatted[0];
            english = formatted[1];
            add(words, patterns, french, english, false);
            // Version 0.331 : un bout de phrase pris d'une concaténation (« Deuxième univers : … » avec son espace de
            // tête, son point final) se reconnaît aussi seul : sans ses espaces, puis sans son point.
            String bareFrench = french.strip(), bareEnglish = english.strip();
            // Un bout pris au milieu d'une liste (« , une sonde lancée ») se reconnaît aussi sans sa virgule.
            for (String joint : new String[] {", ", "; ", " · "}) {
                String jointEnglish = joint.equals("; ") ? "; " : joint;
                if (bareFrench.startsWith(joint.strip()) && bareEnglish.startsWith(jointEnglish.strip())) {
                    bareFrench = bareFrench.substring(joint.strip().length()).strip();
                    bareEnglish = bareEnglish.substring(jointEnglish.strip().length()).strip();
                }
            }
            if (!bareFrench.equals(french) && !bareFrench.isEmpty() && !bareEnglish.isEmpty()) add(words, patterns, bareFrench, bareEnglish, true);
            // Un début de phrase qui finit par ses deux points (« Appui verrouillé à {0} : ») se reconnaît aussi sans eux.
            if (bareFrench.endsWith(" :") && bareEnglish.endsWith(":") && bareFrench.length() > 2) {
                add(words, patterns, bareFrench.substring(0, bareFrench.length() - 2).strip(),
                        bareEnglish.substring(0, bareEnglish.length() - 1).strip(), true);
            }
            if (bareFrench.endsWith(".") && bareEnglish.endsWith(".") && bareFrench.length() > 1 && !bareFrench.endsWith("..")) {
                add(words, patterns, bareFrench.substring(0, bareFrench.length() - 1),
                        bareEnglish.substring(0, bareEnglish.length() - 1), true);
            }
            // Un texte de plusieurs lignes ou de plusieurs phrases, morceau pour morceau de l'anglais : chaque ligne,
            // chaque phrase se reconnaît aussi seule (le jeu coupe un long texte à ses lignes et à ses phrases).
            addParts(words, patterns, french, english, "\n");
            addParts(words, patterns, french, english, ". ");
            addParts(words, patterns, french, english, " ; ");
        }
    }

    /** Les morceaux d'une entrée coupée à ce séparateur, s'ils se répondent un à un (mêmes parties variables). */
    private static void addParts(Map<String, String> words, List<Template> patterns, String french, String english, String separator) {
        String[] frenchParts = french.split(Pattern.quote(separator), -1), englishParts = english.split(Pattern.quote(separator), -1);
        if (frenchParts.length < 2 || frenchParts.length != englishParts.length) return;
        for (int i = 0; i < frenchParts.length; i++) {
            String part = frenchParts[i].strip(), translated = englishParts[i].strip();
            if (part.isEmpty() || translated.isEmpty() || SLOT.matcher(part).matches()) continue;
            if (!slotsOf(part).equals(slotsOf(translated))) continue;
            add(words, patterns, part, translated, true);
            if (part.endsWith(".") && translated.endsWith(".")) {
                add(words, patterns, part.substring(0, part.length() - 1), translated.substring(0, translated.length() - 1), true);
            }
        }
    }

    /** Range une entrée : un texte exact ou un modèle ; une variante ne remplace pas une entrée écrite. */
    private static void add(Map<String, String> words, List<Template> patterns, String french, String english, boolean variant) {
        if (french.isBlank()) return;
        if (!french.contains("{")) {
            if (variant) words.putIfAbsent(french, english);
            else words.put(french, english);
            return;
        }
        Template template = template(french, english);
        if (template != null) patterns.add(template);
    }

    /** Les parties variables à la façon de {@code String.format} : « %.1f », « %d », « %s ». */
    private static final Pattern FORMAT = Pattern.compile("%(?:\\.\\d+)?[dfs]");

    /**
     * Version 0.330 : un texte écrit par {@code String.format} (« En ce moment : %.0f images par seconde ») devient un
     * modèle, chaque « %… » une partie variable, « %% » un simple « % ». Sans le même nombre de parties des deux côtés,
     * l'entrée reste telle quelle.
     */
    static String[] slots(String french, String english) {
        if (french.indexOf('%') < 0 || french.contains("{")) return new String[] {french, english};
        String fr = numbered(french);
        String en = numbered(english);
        if (fr.equals(french) || FORMAT.matcher(french).results().count() != FORMAT.matcher(english).results().count()) {
            return new String[] {french, english};
        }
        return new String[] {fr.replace("%%", "%"), en.replace("%%", "%")};
    }

    private static String numbered(String text) {
        Matcher matcher = FORMAT.matcher(text);
        StringBuilder out = new StringBuilder();
        int k = 0;
        while (matcher.find()) matcher.appendReplacement(out, "{" + k++ + "}");
        matcher.appendTail(out);
        return out.toString();
    }

    /** « \\n » dans le dictionnaire est un retour à la ligne, « \\t » une tabulation. */
    static String unescape(String text) {
        if (text.indexOf('\\') < 0) return text;
        return text.replace("\\n", "\n").replace("\\t", "\t");
    }

    private static final Pattern WORD = Pattern.compile("\\p{L}{2}|(?<!\\p{L})à(?!\\p{L})");

    /** Le modèle d'une entrée à parties variables, ou {@code null} si elle est mal formée. */
    static Template template(String french, String english) {
        Matcher slot = SLOT.matcher(french);
        List<String> literals = new ArrayList<>();
        List<List<Integer>> runs = new ArrayList<>();
        int at = 0;
        while (slot.find()) {
            String literal = french.substring(at, slot.start());
            int index = Integer.parseInt(slot.group(1));
            // Deux parties collées (« {0}{1} ») ne se départagent pas : elles n'en font qu'une, si l'anglais les garde
            // collées dans le même ordre ; sinon le modèle est écarté. Sans cela, le motif hésiterait sans fin.
            if (literal.isEmpty() && !runs.isEmpty()) runs.get(runs.size() - 1).add(index);
            else {
                literals.add(literal);
                runs.add(new ArrayList<>(List.of(index)));
            }
            at = slot.end();
        }
        if (runs.isEmpty()) return null;
        // Un modèle sans mot à lui (« {0}e{1} ») reconnaîtrait n'importe quel texte : il est écarté.
        if (SLOT.matcher(french).replaceAll("").codePoints().filter(Character::isLetter).count() < 2) return null;
        String tail = french.substring(at);
        StringBuilder regex = new StringBuilder("^");
        int[] slots = new int[runs.size()];
        for (int k = 0; k < runs.size(); k++) {
            List<Integer> run = runs.get(k);
            if (run.size() > 1) {
                StringBuilder glued = new StringBuilder();
                for (int index : run) glued.append('{').append(index).append('}');
                if (!english.contains(glued)) return null;
                english = english.replace(glued, "{" + run.get(0) + "}");
            }
            slots[k] = run.get(0);
            regex.append(Pattern.quote(literals.get(k))).append("(.*?)");
        }
        regex.append(Pattern.quote(tail)).append('$');
        String head = literals.get(0);
        String[] inner = literals.subList(1, literals.size()).toArray(new String[0]);
        int fixed = SLOT.matcher(french).replaceAll("").length();
        return new Template(Pattern.compile(regex.toString(), Pattern.DOTALL), english, slots, head, tail, fixed, inner);
    }

    private static final Pattern SLOT = Pattern.compile("\\{(\\d+)}");

    /** Les parties variables d'un texte, triées : une ligne et sa traduction doivent avoir les mêmes. */
    private static java.util.Set<String> slotsOf(String text) {
        java.util.Set<String> found = new java.util.TreeSet<>();
        Matcher matcher = SLOT.matcher(text);
        while (matcher.find()) found.add(matcher.group());
        return found;
    }

    /**
     * Vrai si ce modèle peut reconnaître ce texte : son début, sa fin et ses morceaux fixes, dans l'ordre. Le motif
     * n'est essayé qu'ensuite : un texte qui ne lui ressemble pas ne le fait pas chercher longtemps.
     */
    static boolean possible(Template template, String text) {
        if (text.length() < template.fixed() || !text.startsWith(template.head()) || !text.endsWith(template.tail())) return false;
        int from = template.head().length();
        int limit = text.length() - template.tail().length();
        for (String piece : template.inner()) {
            int found = text.indexOf(piece, from);
            if (found < 0 || found + piece.length() > limit) return false;
            from = found + piece.length();
        }
        return true;
    }
}
