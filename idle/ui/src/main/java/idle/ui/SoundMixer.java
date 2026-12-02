package idle.ui;

import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Version 0.331 : les bruitages passent par une seule sortie audio, ouverte une fois, où un fil les mêle bloc par bloc.
 * Avant, chaque son ouvrait sa propre ligne (un {@code Clip}) : l'ouverture prend plusieurs millisecondes sur certains
 * systèmes, et au clicker, où chaque clic joue son tapotement puis la note du point gagné, les ouvertures s'empilaient
 * plus vite qu'elles ne se faisaient : des sons partaient en retard, groupés, ou pas du tout. Ici un son de plus n'est
 * qu'une voix de plus dans le prochain bloc (un centième de seconde).
 *
 * <p>La sortie reste ouverte quelques secondes après le dernier son (du silence), puis se ferme ; le son suivant la
 * rouvre. Si elle ne s'ouvre pas, {@link #add} répond faux et le son part à l'ancienne.
 */
final class SoundMixer {
    /** Un bloc : un centième de seconde, en trames stéréo. */
    static final int BLOCK = 441;
    /** La réserve de la sortie, en blocs : le retard d'un son sur son geste, au plus. */
    static final int BUFFERED_BLOCKS = 6;
    /** Le silence tenu après le dernier son avant de fermer la sortie. */
    static final long IDLE_NANOS = 3_000_000_000L;

    private static final AudioFormat STEREO = new AudioFormat(Sound.RATE, 16, 2, true, false);

    /** Un son qui joue : ses échantillons (entrelacés s'il est stéréo) et où il en est, en trames. */
    static final class Voice {
        final short[] samples;
        final boolean stereo;
        int frame;

        Voice(short[] samples, boolean stereo) {
            this.samples = samples;
            this.stereo = stereo;
        }

        int frames() { return stereo ? samples.length / 2 : samples.length; }
    }

    private final List<Voice> voices = new ArrayList<>();
    private SourceDataLine line;
    private Thread thread;
    /** La sortie a refusé de s'ouvrir : les sons repartent à l'ancienne, sans réessayer à chaque fois. */
    private volatile boolean refused;

    /** Fait jouer ce son (octets 16 bits petit-boutistes). Faux si la sortie ne s'ouvre pas. */
    synchronized boolean add(byte[] bytes, boolean stereo) {
        if (refused) return false;
        if (line == null) {
            try {
                SourceDataLine opened = AudioSystem.getSourceDataLine(STEREO);
                opened.open(STEREO, BLOCK * 4 * BUFFERED_BLOCKS);
                opened.start();
                line = opened;
            } catch (Exception | LinkageError noLine) {
                refused = true;
                return false;
            }
        }
        voices.add(new Voice(shorts(bytes), stereo));
        if (thread == null) {
            SourceDataLine output = line;
            thread = new Thread(() -> run(output), "sons mêlés");
            thread.setDaemon(true);
            thread.start();
        }
        return true;
    }

    /** Le nombre de sons qui jouent (pour les essais). */
    synchronized int playing() { return voices.size(); }

    private void run(SourceDataLine output) {
        int[] sum = new int[BLOCK * 2];
        byte[] bytes = new byte[BLOCK * 4];
        long quietSince = System.nanoTime();
        while (true) {
            synchronized (this) {
                if (voices.isEmpty() && System.nanoTime() - quietSince > IDLE_NANOS) {
                    output.drain();
                    output.close();
                    line = null;
                    thread = null;
                    return;
                }
                if (!voices.isEmpty()) quietSince = System.nanoTime();
                mix(voices, sum);
            }
            pack(sum, bytes);
            output.write(bytes, 0, bytes.length);
        }
    }

    /** Le prochain bloc : la somme des voix, chacune avancée d'un bloc ; celles qui finissent s'en vont. */
    static void mix(List<Voice> voices, int[] sum) {
        java.util.Arrays.fill(sum, 0);
        for (int v = voices.size() - 1; v >= 0; v--) {
            Voice voice = voices.get(v);
            int frames = Math.min(BLOCK, voice.frames() - voice.frame);
            for (int i = 0; i < frames; i++) {
                int at = voice.frame + i;
                if (voice.stereo) {
                    sum[2 * i] += voice.samples[2 * at];
                    sum[2 * i + 1] += voice.samples[2 * at + 1];
                } else {
                    sum[2 * i] += voice.samples[at];
                    sum[2 * i + 1] += voice.samples[at];
                }
            }
            voice.frame += frames;
            if (voice.frame >= voice.frames()) voices.remove(v);
        }
    }

    /** Le bloc en octets, chaque échantillon borné : plusieurs sons forts ensemble saturent sans déborder. */
    static void pack(int[] sum, byte[] bytes) {
        for (int i = 0; i < sum.length; i++) {
            int sample = Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum[i]));
            bytes[2 * i] = (byte) sample;
            bytes[2 * i + 1] = (byte) (sample >> 8);
        }
    }

    static short[] shorts(byte[] bytes) {
        short[] out = new short[bytes.length / 2];
        for (int i = 0; i < out.length; i++) out[i] = (short) ((bytes[2 * i] & 0xff) | (bytes[2 * i + 1] << 8));
        return out;
    }

    /** Une voix à essayer (pour les essais). */
    static List<Voice> voicesOf(short[] samples, boolean stereo) {
        List<Voice> list = new ArrayList<>();
        list.add(new Voice(samples, stereo));
        return list;
    }

    /** Ajoute une voix à une liste d'essai. */
    static void addVoice(List<Voice> list, short[] samples, boolean stereo) { list.add(new Voice(samples, stereo)); }
}
