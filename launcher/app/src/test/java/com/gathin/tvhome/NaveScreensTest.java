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
}
