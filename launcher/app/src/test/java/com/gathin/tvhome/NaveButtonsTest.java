package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class NaveButtonsTest {
    @Test public void buttonsContinueTheLedRowAtItsPitch() {
        float pitch = (NaveScreens.LED_X1 - NaveScreens.LED_X0) / (NaveScreens.LEDS - 1);
        assertEquals(NaveScreens.LED_X1 + pitch, NaveButtons.slot(0)[0], 0.001f);
        assertEquals(pitch, NaveButtons.slot(2)[0] - NaveButtons.slot(1)[0], 0.001f);
        assertEquals(NaveButtons.slot(0)[1], NaveButtons.slot(2)[1], 0f);
    }

    @Test public void neighbouringButtonsDoNotTouch() {
        assertTrue(2 * NaveButtons.halfWidth() < NaveButtons.PITCH - 4);
    }

    @Test public void threeButtonsFitOnTheScreen() {
        assertTrue(NaveButtons.slot(2)[0] + NaveButtons.halfWidth() < NaveScreens.VIDEO_W - 60);
    }

    @Test public void scaleBringsTheFaceToTheLensSize() {
        float full = NaveButtons.scale(32, 1);
        assertEquals(NaveButtons.R, 32 * full, 0.001f);
        // On a 1280x720 Home the video is drawn at 2/3, and so are the lenses.
        assertEquals(full * 2 / 3, NaveButtons.scale(32, 2f / 3), 0.001f);
    }
}
