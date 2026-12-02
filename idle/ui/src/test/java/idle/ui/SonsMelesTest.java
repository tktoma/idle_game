package idle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Version 0.331 : les bruitages se mêlent dans une seule sortie, bloc par bloc. Un son mono sonne des deux côtés, un son
 * stéréo garde ses côtés, les sons se somment sans déborder, et un son fini quitte le mélange. Sans carte son.
 */
class SonsMelesTest {
    @Test
    void unSonMonoSonneDesDeuxCotes() {
        short[] mono = new short[SoundMixer.BLOCK];
        java.util.Arrays.fill(mono, (short) 1000);
        List<SoundMixer.Voice> voices = SoundMixer.voicesOf(mono, false);
        int[] sum = new int[SoundMixer.BLOCK * 2];
        SoundMixer.mix(voices, sum);
        assertEquals(1000, sum[0]);
        assertEquals(1000, sum[1]);
        assertEquals(1000, sum[sum.length - 1]);
        assertTrue(voices.isEmpty(), "un son joué jusqu'au bout quitte le mélange");
    }

    @Test
    void unSonStereoGardeSesCotesEtLesSonsSeSomment() {
        short[] stereo = {100, -100, 200, -200};
        short[] mono = {10, 20};
        List<SoundMixer.Voice> voices = SoundMixer.voicesOf(stereo, true);
        SoundMixer.addVoice(voices, mono, false);
        int[] sum = new int[SoundMixer.BLOCK * 2];
        SoundMixer.mix(voices, sum);
        assertEquals(110, sum[0]);
        assertEquals(-90, sum[1]);
        assertEquals(220, sum[2]);
        assertEquals(-180, sum[3]);
        assertEquals(0, sum[4], "après les sons, le silence");
    }

    @Test
    void unLongSonAvanceDUnBlocAChaqueFois() {
        short[] long_ = new short[SoundMixer.BLOCK * 2 + 10];
        long_[SoundMixer.BLOCK] = 7;
        List<SoundMixer.Voice> voices = SoundMixer.voicesOf(long_, false);
        int[] sum = new int[SoundMixer.BLOCK * 2];
        SoundMixer.mix(voices, sum);
        assertEquals(1, voices.size());
        SoundMixer.mix(voices, sum);
        assertEquals(7, sum[0], "le deuxième bloc reprend où le premier s'est arrêté");
        SoundMixer.mix(voices, sum);
        assertTrue(voices.isEmpty());
    }

    @Test
    void desSonsFortsEnsembleSaturentSansDeborder() {
        int[] sum = {40_000, -40_000, 12};
        byte[] bytes = new byte[6];
        SoundMixer.pack(sum, bytes);
        short[] back = SoundMixer.shorts(bytes);
        assertEquals(Short.MAX_VALUE, back[0]);
        assertEquals(Short.MIN_VALUE, back[1]);
        assertEquals(12, back[2]);
    }

    @Test
    void lePointGagneParUnClicNeSonnePasEnPlus() {
        long[] gestures = new long[11];
        gestures[7] = 1_000_000_000L;
        assertTrue(SoundEvents.justGestured(gestures, 7, 1_100_000_000L));
        assertTrue(!SoundEvents.justGestured(gestures, 7, 1_300_000_000L), "un point gagné plus tard sonne");
        assertTrue(!SoundEvents.justGestured(gestures, 3, 1_100_000_000L), "une autre dimension sonne");
        assertTrue(!SoundEvents.justGestured(gestures, 0, 1_100_000_000L), "hors des dimensions : rien");
    }
}
