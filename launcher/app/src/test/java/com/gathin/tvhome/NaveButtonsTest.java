package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class NaveButtonsTest {
    @Test public void keysAreCentredUnderTheMapAtTheLampsPitch() {
        assertEquals(960, NaveButtons.slot(1, 3)[0], 0.001f);
        assertEquals(NaveButtons.PITCH, NaveButtons.slot(2, 3)[0] - NaveButtons.slot(1, 3)[0], 0.001f);
        assertEquals(960 - NaveButtons.PITCH / 2, NaveButtons.slot(0, 2)[0], 0.001f);
        assertEquals(NaveButtons.slot(0, 3)[1], NaveButtons.slot(2, 3)[1], 0f);
    }

    @Test public void neighbouringKeysDoNotTouch() {
        assertTrue(2 * NaveButtons.halfWidth() < NaveButtons.PITCH - 10);
    }

    @Test public void theTrayHoldsTheKeysAndCoversTheFourLamps() {
        float[] t = NaveButtons.TRAY;
        assertTrue(NaveButtons.slot(0, 3)[0] - NaveButtons.halfWidth() > t[0] + 10);
        assertTrue(NaveButtons.slot(2, 3)[0] + NaveButtons.halfWidth() < t[2] - 10);
        assertTrue(NaveButtons.Y - NaveButtons.KEY_H / 2 > t[1] + 4);
        assertTrue(NaveButtons.Y + NaveButtons.KEY_H / 2 < NaveScreens.VIDEO_H - 4);
        // the lamps: 767-1152 across, from 1067 down, with their glow
        assertTrue(t[0] < 767 - 12 && t[2] > 1152 + 12 && t[1] < 1060 && t[3] >= NaveScreens.VIDEO_H);
    }

    @Test public void withTheKeysTheFootLampsGoDark() {
        NavePanel.Light[][] all = NavePanel.groups();
        NavePanel.Light[][] kept = NavePanel.withoutFootLamps(all);
        assertEquals(all.length - 1, kept.length);
        for (NavePanel.Light[] group : kept) assertTrue(group[0].level >= NavePanel.ALL);
    }

    @Test public void scaleBringsTheFaceToTheKeySize() {
        float full = NaveButtons.scale(64, 1);
        assertEquals(NaveButtons.KEY_W, 64 * full, 0.001f);
        // On a 1280x720 Home the video is drawn at 2/3, and so are the keys.
        assertEquals(full * 2 / 3, NaveButtons.scale(64, 2f / 3), 0.001f);
    }
}
