package com.vandorlabs.render;

/** Positions the alternating authored half-leaves inside one continuously moving joined leaf. */
public final class JoinedDoorTiles {
    private JoinedDoorTiles() {}

    public static boolean rightArtwork(boolean rightLeaf, int columns, int column) {
        return ((column + (rightLeaf ? columns : 0)) & 1) != 0;
    }

    public static double span(double minimum, double maximum, int count) {
        return (maximum - minimum) / count;
    }
}
