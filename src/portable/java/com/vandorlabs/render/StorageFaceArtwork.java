package com.vandorlabs.render;

/** Artwork for a Storage face in the cabinet's local orientation (north faces forward). */
public final class StorageFaceArtwork {
    private StorageFaceArtwork() {}

    public static <T> T select(int face, T front, T side, T top) {
        if (face == 2) return front;
        return face <= 1 ? top : side;
    }
}
