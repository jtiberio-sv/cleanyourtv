package com.gathin.tvhome;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Locale;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

    @Test public void logoShowsTwelveSecondsEveryHalfMinuteWithFades() {
        long start = NaveLogo.AT_MS + 10 * NaveLogo.EVERY_MS;
        assertEquals(0, NaveLogo.amount(start - 1), 0f);
        assertEquals(0, NaveLogo.amount(start), 0f);
        assertEquals(0.5f, NaveLogo.amount(start + NaveLogo.FADE_MS / 2), 0.001f);
        assertEquals(1, NaveLogo.amount(start + 5_000), 0f);
        assertEquals(0, NaveLogo.amount(start + NaveLogo.FOR_MS), 0f);
        assertEquals(0, NaveLogo.amount(start + 60_000), 0f);
        assertEquals(12_000, NaveLogo.FOR_MS);
        assertEquals(30_000, NaveLogo.EVERY_MS);
        // never while the minute turns (the clock changes then)
        for (long minute = 0; minute < 10 * 60_000; minute += 60_000) {
            assertEquals(0, NaveLogo.amount(minute), 0f);
            assertEquals(0, NaveLogo.amount(minute - 1_000), 0f);
        }
    }

    @Test public void logoWakesOnlyForItsFades() {
        long start = NaveLogo.AT_MS + 3 * NaveLogo.EVERY_MS;
        assertEquals(33, NaveLogo.nextChangeIn(start + 100, 33));
        assertEquals(NaveLogo.FOR_MS - NaveLogo.FADE_MS - 2_000, NaveLogo.nextChangeIn(start + 2_000, 33));
        assertEquals(33, NaveLogo.nextChangeIn(start + NaveLogo.FOR_MS - 100, 33));
        assertEquals(NaveLogo.EVERY_MS - 20_000, NaveLogo.nextChangeIn(start + 20_000, 33));
    }

    @Test public void flatBoxCornersLandOnTheGlassCorners() {
        float[] g = NaveScreens.LEFT;
        assertArrayEquals(new float[]{g[0], g[1]}, NaveLogo.onGlass(g, 0, 0), 0.01f);
        assertArrayEquals(new float[]{g[2], g[3]}, NaveLogo.onGlass(g, 1, 0), 0.01f);
        assertArrayEquals(new float[]{g[4], g[5]}, NaveLogo.onGlass(g, 1, 1), 0.01f);
        assertArrayEquals(new float[]{g[6], g[7]}, NaveLogo.onGlass(g, 0, 1), 0.01f);
    }

    @Test public void logoIsWidenedSoTheLeftScreenDoesNotStretchIt() {
        // Measured on the video frame: across the left glass a flat unit is 0.494 px, down it 0.568 px.
        float factor = NaveLogo.widthFactor(NaveScreens.LEFT, NaveScreens.FLAT_W, NaveScreens.FLAT_H);
        assertEquals(1.15f, factor, 0.01f);
        float h = NaveScreens.FLAT_H * NaveLogo.HEIGHT * (1 + NaveLogo.PULSE);
        assertTrue(h < NaveScreens.FLAT_H);
        assertTrue(h * NaveLogo.ASPECT * factor < NaveScreens.FLAT_W);
    }

    @Test public void logoIsTheChestVersionWithTheTriangle() {
        assertEquals(4, NaveLogo.PIECES.length);
        assertEquals(6, NaveLogo.PIECES[1].length);
        assertEquals(1.129f, NaveLogo.ASPECT, 0.001f);
    }

    @Test public void facetsFacingDownRightAreLit() {
        // An edge on the right of a piece (normal pointing right) is lit; on the left, in shadow.
        assertTrue(NaveLogo.facetLight(10, 0, 10, 10, 5, 5) > 0);
        assertTrue(NaveLogo.facetLight(0, 10, 0, 0, 5, 5) < 0);
    }

    @Test public void spectrumSplitsIntoFourBandsBassFirst() {
        float[] bars = new float[NaveScreens.MusicScreen.BARS];
        bars[0] = 0.9f;
        bars[17] = 0.4f;
        assertEquals(0.9f, NaveScreens.MusicScreen.bandLevel(bars, 0), 0f);
        assertEquals(0, NaveScreens.MusicScreen.bandLevel(bars, 1), 0f);
        assertEquals(0, NaveScreens.MusicScreen.bandLevel(bars, 2), 0f);
        assertEquals(0.4f, NaveScreens.MusicScreen.bandLevel(bars, 3), 0f);
    }

    @Test public void panelLightsStayOnTheFrameAndSymmetric() {
        NavePanel.Light[][] groups = NavePanel.groups();
        assertEquals(6, groups.length);
        for (NavePanel.Light[] group : groups) {
            float[] area = NavePanel.area(group, 1920, 1080);
            assertTrue(area[1] > 680);
            assertTrue(area[0] > -60 && area[2] < 1980);
        }
        // the two square lamps and the two halves of the strip mirror each other around the middle
        for (int g = 0; g < 4; g += 2) {
            float[] left = NavePanel.area(groups[g], 1920, 1080), right = NavePanel.area(groups[g + 1], 1920, 1080);
            assertEquals(1920 - left[0], right[2], 1.01f);
            assertEquals(left[1], right[1], 1.01f);
        }
        assertEquals(4, groups[4].length);
        assertEquals(4, groups[5].length);
        for (NavePanel.Light visor : groups[5]) assertEquals(NavePanel.KICK, visor.level);
    }

    @Test public void silenceHasNoBass() {
        byte[] wave = new byte[1024];
        java.util.Arrays.fill(wave, (byte) 128);
        assertTrue(NowPlaying.bassDb(wave, 44_100) < 0);
    }

    @Test public void theBassOutweighsTheTrebleAtTheSameLevel() {
        byte[] low = new byte[1024], high = new byte[1024];
        for (int i = 0; i < 1024; i++) {
            low[i] = (byte) (128 + Math.round(100 * Math.sin(2 * Math.PI * 60 * i / 44_100.0)));
            high[i] = (byte) (128 + Math.round(100 * Math.sin(2 * Math.PI * 4_000 * i / 44_100.0)));
        }
        assertTrue(NowPlaying.bassDb(low, 44_100) > NowPlaying.bassDb(high, 44_100) + 20);
    }

    @Test public void aKickIsABassJumpOncePerBeat() {
        NaveScreens.MusicScreen.Kick kick = new NaveScreens.MusicScreen.Kick();
        int hits = 0;
        // 124 BPM, captures every 50 ms: the bass rests at 25 dB and jumps to 31 dB on the beat, for three captures.
        for (int i = 0; i < 200; i++) {
            long ms = i * 50L;
            boolean beat = ms % 484 < 150;
            if (kick.hit(beat ? 31 : 25, ms)) hits++;
        }
        assertTrue("hits " + hits, hits >= 19 && hits <= 21);
    }

    @Test public void aSteadyBassHasNoKick() {
        NaveScreens.MusicScreen.Kick kick = new NaveScreens.MusicScreen.Kick();
        for (int i = 0; i < 100; i++) assertFalse(kick.hit(30, i * 50L));
    }

    @Test public void theLedGainSwingsABarThatOnlyWavers() {
        NaveScreens.MusicScreen.LedGain gain = new NaveScreens.MusicScreen.LedGain();
        float low = 1, high = 0;
        // loud music: the bar wavers between 0.7 and 0.9, about twice a second
        for (int i = 0; i < 300; i++) {
            float lit = gain.level(0.8f + 0.1f * (float) Math.sin(i * 2 * Math.PI / 15));
            if (i < 150) continue;
            low = Math.min(low, lit);
            high = Math.max(high, lit);
        }
        assertTrue("low " + low, low < 0.1f);
        assertTrue("high " + high, high > 0.9f);
    }

    @Test public void theLedGainKeepsASteadyBarQuiet() {
        NaveScreens.MusicScreen.LedGain gain = new NaveScreens.MusicScreen.LedGain();
        float high = 0;
        for (int i = 0; i < 300; i++) {
            float lit = gain.level(0.8f + (i % 2 == 0 ? 0.005f : -0.005f));
            if (i >= 150) high = Math.max(high, lit);
        }
        assertTrue("high " + high, high < 0.1f);
    }
}
