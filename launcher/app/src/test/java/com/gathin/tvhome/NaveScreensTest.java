package com.gathin.tvhome;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Locale;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class NaveScreensTest {
    @Test public void dateIsWeekdayDayAndMonthInCapitals() {
        LocalDateTime tuesday = LocalDateTime.of(2026, 12, 8, 21, 47);
        assertEquals("TER · 8 DEZ", NaveScreens.dateLabel(tuesday, new Locale("pt", "BR")));
        assertEquals("TUE · 8 DEC", NaveScreens.dateLabel(tuesday, Locale.US));
    }

    @Test public void glassMatchesTheVideoOnAFullHdScreen() {
        assertArrayEquals(NaveScreens.LEFT, NaveScreens.glassOnView(NaveScreens.LEFT, 1920, 1080), 0.001f);
    }

    @Test public void glassFollowsTheCroppedVideoOnANarrowerScreen() {
        // 4:3 view: the video is scaled to the height and its sides cropped evenly.
        float[] out = NaveScreens.glassOnView(new float[]{960, 540, 0, 0, 1920, 1080, 0, 1080}, 1440, 1080);
        assertEquals(720, out[0], 0.001f);
        assertEquals(540, out[1], 0.001f);
        assertEquals(-240, out[2], 0.001f);
        assertEquals(1680, out[4], 0.001f);
    }

    @Test public void silenceGivesEmptyBars() {
        float[] levels = new float[18];
        float ceiling = NowPlaying.bands(new byte[1024], 44_100, levels, 30);
        for (float level : levels) assertEquals(0, level, 0f);
        assertTrue(ceiling < 30);
    }

    @Test public void aLoudBassLightsTheLowBars() {
        byte[] fft = new byte[1024];
        // 44.1 kHz over 1024 points: about 43 Hz a bin; bins 2-3 are the bass.
        fft[4] = 100; fft[6] = 100;
        float[] levels = new float[18];
        float ceiling = NowPlaying.bands(fft, 44_100, levels, 12);
        assertEquals(40, ceiling, 0.01f);
        assertEquals(1, levels[3], 0.001f);
        assertEquals(0, levels[17], 0.001f);
    }

    @Test public void ledsAreMirroredWithTheBassInTheMiddle() {
        assertEquals(0, NaveScreens.ledBar(8));
        assertEquals(0, NaveScreens.ledBar(9));
        assertEquals(8, NaveScreens.ledBar(0));
        assertEquals(8, NaveScreens.ledBar(17));
        for (int i = 0; i < NaveScreens.LEDS; i++) {
            assertEquals(NaveScreens.ledBar(i), NaveScreens.ledBar(NaveScreens.LEDS - 1 - i));
            assertTrue(2 * NaveScreens.ledBar(i) + 1 < NaveScreens.MusicScreen.BARS);
        }
    }

    @Test public void ledRowSpansTheMeasuredLensesSymmetrically() {
        float[] first = NaveScreens.led(0), last = NaveScreens.led(17), middle = NaveScreens.led(8);
        assertEquals(362.5f, first[0], 0.01f);
        assertEquals(1556.5f, last[0], 0.01f);
        assertEquals(1920 - first[0], last[0] + 1, 0.01f);
        assertEquals(first[2], last[2], 0.001f);
        assertTrue(middle[2] < first[2]);
    }

    @Test public void tyberGradientRunsCyanToPink() {
        assertEquals(0xFF00D9FF, NaveScreens.LedRow.tyber(0));
        assertEquals(0xFFEC4899, NaveScreens.LedRow.tyber(1));
        assertEquals(0xFF8B5CF6, NaveScreens.LedRow.tyber(0.5f));
    }

    @Test public void ledLayerCoversOnlyTheTopStrip() {
        float[] area = NaveScreens.ledArea(1920, 1080);
        assertTrue(area[1] <= 36.5f - 15 * 0.88f);
        assertTrue(area[3] < 120);
        assertTrue(area[0] > 250 && area[2] < 1670);
    }
}
