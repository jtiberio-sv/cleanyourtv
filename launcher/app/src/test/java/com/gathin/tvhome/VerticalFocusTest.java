package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class VerticalFocusTest {
    private static final int COLUMNS = 6;
    private static final VerticalFocus.To STAY = VerticalFocus.To.STAY, PASS = VerticalFocus.To.PASS,
            TILE = VerticalFocus.To.TILE, LIBRARY = VerticalFocus.To.LIBRARY, KEYS = VerticalFocus.To.KEYS,
            TOP_BAR = VerticalFocus.To.TOP_BAR;

    private static void is(VerticalFocus.To to, VerticalFocus move) {
        assertEquals(to, move.to);
    }

    private static void isTile(int tile, VerticalFocus move) {
        assertEquals(TILE, move.to);
        assertEquals(tile, move.tile);
    }

    // ---- from a tile ----

    @Test public void upFromTheDockLeavesForTheTopBarOrNowhereWithTheKeys() {
        is(PASS, VerticalFocus.fromTile(2, 14, COLUMNS, false, true, true, false));
        is(STAY, VerticalFocus.fromTile(2, 14, COLUMNS, false, true, true, true));
        is(PASS, VerticalFocus.fromTile(2, 14, COLUMNS, true, true, true, false));
        is(STAY, VerticalFocus.fromTile(2, 14, COLUMNS, true, true, true, true));
    }

    @Test public void upAndDownInsideTheGridMoveARow() {
        isTile(2, VerticalFocus.fromTile(8, 14, COLUMNS, false, true, false, true));
        isTile(8, VerticalFocus.fromTile(2, 14, COLUMNS, false, false, false, true));
        // a short last row: down lands on its last app
        isTile(13, VerticalFocus.fromTile(11, 14, COLUMNS, false, false, false, false));
    }

    @Test public void downFromTheLastRowGoesToTheLibraryElseTheKeys() {
        is(LIBRARY, VerticalFocus.fromTile(12, 14, COLUMNS, false, false, true, true));
        is(KEYS, VerticalFocus.fromTile(12, 14, COLUMNS, false, false, false, true));
        is(STAY, VerticalFocus.fromTile(12, 14, COLUMNS, false, false, false, false));
        is(LIBRARY, VerticalFocus.fromTile(3, 5, COLUMNS, true, false, true, false));
        is(KEYS, VerticalFocus.fromTile(3, 5, COLUMNS, true, false, false, true));
        is(STAY, VerticalFocus.fromTile(3, 5, COLUMNS, true, false, false, false));
    }

    // ---- from the library button ----

    @Test public void upFromTheLibraryLandsUnderTheColumnLastFocused() {
        isTile(14, VerticalFocus.fromLibrary(true, 17, COLUMNS, 2, true));
        // the column is past the short last row: its last app
        isTile(16, VerticalFocus.fromLibrary(true, 17, COLUMNS, 5, false));
    }

    @Test public void upFromTheLibraryWithNoAppsStaysWithTheKeysBelow() {
        is(STAY, VerticalFocus.fromLibrary(true, 0, COLUMNS, 0, true));
        is(TOP_BAR, VerticalFocus.fromLibrary(true, 0, COLUMNS, 0, false));
    }

    @Test public void downFromTheLibraryGoesToTheKeys() {
        is(KEYS, VerticalFocus.fromLibrary(false, 17, COLUMNS, 2, true));
        is(STAY, VerticalFocus.fromLibrary(false, 17, COLUMNS, 2, false));
    }

    // ---- from the top bar / the keys ----

    @Test public void awayFromTheAppsNothingMoves() {
        is(STAY, VerticalFocus.fromTopBar(true, 14, COLUMNS, false, 3, true, false, false));
        is(STAY, VerticalFocus.fromTopBar(false, 14, COLUMNS, false, 3, true, false, true));
    }

    @Test public void withTheAppsHiddenNothingMoves() {
        is(STAY, VerticalFocus.fromTopBar(false, 14, COLUMNS, false, 3, true, true, false));
        is(STAY, VerticalFocus.fromTopBar(true, 14, COLUMNS, false, 3, true, true, true));
    }

    @Test public void upFromTheKeysGoesToTheLibraryElseTheTileLeft() {
        is(LIBRARY, VerticalFocus.fromTopBar(true, 14, COLUMNS, false, 9, true, false, true));
        isTile(9, VerticalFocus.fromTopBar(true, 14, COLUMNS, false, 9, false, false, true));
    }

    @Test public void downFromTheTopBarGoesToTheDockColumnLeft() {
        isTile(3, VerticalFocus.fromTopBar(false, 14, COLUMNS, false, 9, true, false, false));
        isTile(9, VerticalFocus.fromTopBar(false, 14, COLUMNS, true, 9, true, false, false));
    }

    @Test public void withNoAppsTheKeysKeepTheFocus() {
        is(STAY, VerticalFocus.fromTopBar(true, 0, COLUMNS, false, 0, false, false, true));
        is(LIBRARY, VerticalFocus.fromTopBar(true, 0, COLUMNS, false, 0, true, false, true));
        is(LIBRARY, VerticalFocus.fromTopBar(false, 0, COLUMNS, false, 0, true, false, false));
        is(TOP_BAR, VerticalFocus.fromTopBar(false, 0, COLUMNS, false, 0, false, false, false));
    }

    @Test public void theMiddleKeyTakesTheFirstFocus() {
        assertEquals(1, VerticalFocus.middle(3));
        assertEquals(0, VerticalFocus.middle(2));
        assertEquals(0, VerticalFocus.middle(1));
    }
}
