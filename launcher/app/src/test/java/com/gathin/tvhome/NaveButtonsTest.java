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

    @Test public void thePatchCoversTheFourLampsSolidly() {
        // the lamps: 767-1152 across, from 1067 down, with their glow; fully covered inside the feather
        assertEquals(1, NaveButtons.trayOpacity(767 - 12, 1060), 0.001f);
        assertEquals(1, NaveButtons.trayOpacity(1152 + 12, 1060), 0.001f);
        assertEquals(1, NaveButtons.trayOpacity(960, NaveScreens.VIDEO_H - 0.5f), 0.001f);
        assertEquals(1, NaveButtons.trayOpacity(767 - 12, NaveScreens.VIDEO_H - 0.5f), 0.001f);
    }

    @Test public void thePatchFadesOutOnEverySide() {
        float[] t = NaveButtons.TRAY;
        assertEquals(0, NaveButtons.trayOpacity(t[0], 1070), 0.001f);
        assertEquals(0, NaveButtons.trayOpacity(t[2], 1070), 0.001f);
        assertEquals(0, NaveButtons.trayOpacity(960, t[1]), 0.001f);
        assertEquals(0, NaveButtons.trayOpacity(960, t[3]), 0.001f);
        float half = NaveButtons.trayOpacity(t[0] + NaveButtons.TRAY_FEATHER / 2, 1070);
        assertTrue(half > 0.4f && half < 0.6f);
        // the bottom fade lies past the frame's edge
        assertTrue(t[3] - NaveButtons.TRAY_FEATHER >= NaveScreens.VIDEO_H);
    }

    @Test public void thePatchTakesThePanelsColourRowByRow() {
        assertEquals(0xFF2B2A2D, NaveButtons.panelColour(1044));
        assertEquals(0xFF1A1F24, NaveButtons.panelColour(1080));
        assertEquals(0xFF1A1F24, NaveButtons.panelColour(1200));
        assertEquals(0xFF2B2B2D, NaveButtons.panelColour(1000));
        // halfway between 1064 (36,39,43) and 1070 (32,36,41)
        int mid = NaveButtons.panelColour(1067);
        assertEquals(34, mid >> 16 & 0xFF);
        assertEquals(42, mid & 0xFF);
    }

    @Test public void theFocusHaloStaysClearOfTheFramesEdge() {
        float bottom = NaveButtons.Y + (NaveButtons.KEY_H / 2 + NaveButtons.HALO) * NaveButtons.FOCUS_SCALE;
        assertTrue(bottom < NaveScreens.VIDEO_H - 4);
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
