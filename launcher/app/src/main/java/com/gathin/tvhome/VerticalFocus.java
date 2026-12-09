package com.gathin.tvhome;

/**
 * Where Up and Down send the focus on Home, from a tile, the library button or a top-bar button. With nave_buttons
 * the top bar is drawn as keys under the apps, so it is reached going down and left going up.
 *
 * <p>Pure: the activity reads the answer and moves the focus.
 */
final class VerticalFocus {
    enum To {
        /** Consume the key; the focus stays. */
        STAY,
        /** Let Android's focus finder move (from the dock up to the top bar). */
        PASS,
        /** The tile at {@link #tile}. */
        TILE,
        /** The library button after the apps. */
        LIBRARY,
        /** nave_buttons: the key last left, or the middle one. */
        KEYS,
        /** The first top-bar button. */
        TOP_BAR
    }

    final To to;
    final int tile;

    private VerticalFocus(To to, int tile) {
        this.to = to;
        this.tile = tile;
    }

    private static VerticalFocus go(To to) {
        return new VerticalFocus(to, -1);
    }

    private static VerticalFocus tile(int position) {
        return new VerticalFocus(To.TILE, position);
    }

    /** Down past the last row of apps: the library button, else the keys, else nowhere. */
    private static VerticalFocus below(boolean library, boolean keys) {
        return go(library ? To.LIBRARY : keys ? To.KEYS : To.STAY);
    }

    /**
     * From the tile at {@code position} of {@code count} apps, in rows of {@code columns} (or {@code singleRow}).
     * {@code library}: the library button follows the apps. {@code keys}: nave_buttons.
     */
    static VerticalFocus fromTile(int position, int count, int columns, boolean singleRow, boolean up,
                                  boolean library, boolean keys) {
        if (singleRow) return up ? go(keys ? To.STAY : To.PASS) : below(library, keys);
        if (up) return position < columns ? go(keys ? To.STAY : To.PASS) : tile(position - columns);
        int lastRowStart = ((count - 1) / columns) * columns;
        if (position >= lastRowStart) return below(library, keys);
        return tile(Math.min(position + columns, count - 1));
    }

    /** From the library button: Up to the last row, under the column last focused; Down to the keys. */
    static VerticalFocus fromLibrary(boolean up, int count, int columns, int lastFocused, boolean keys) {
        if (!up) return go(keys ? To.KEYS : To.STAY);
        // No apps: nothing above. The top bar is above only without nave_buttons; with them it is below.
        if (count == 0) return go(keys ? To.STAY : To.TOP_BAR);
        int lastRow = ((count - 1) / columns) * columns;
        return tile(Math.min(lastRow + lastFocused % columns, count - 1));
    }

    /**
     * From a top-bar button (a key, with nave_buttons): away from the apps nothing; toward them the library button
     * right above the keys, or the tile the focus left, or in the dock the column it left.
     */
    static VerticalFocus fromTopBar(boolean up, int count, int columns, boolean singleRow, int lastFocused,
                                    boolean library, boolean appsHidden, boolean keys) {
        boolean towardApps = keys == up;
        if (!towardApps || appsHidden) return go(To.STAY);
        if (library && (keys || count == 0)) return go(To.LIBRARY);
        if (count == 0) return go(keys ? To.STAY : To.TOP_BAR);
        return tile(singleRow || keys ? lastFocused : lastFocused % columns);
    }

    /** Which of {@code count} keys takes the focus when none was used yet: the middle one (left of centre if even). */
    static int middle(int count) {
        return (count - 1) / 2;
    }
}
