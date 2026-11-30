package com.vandorlabs.vehicle;

/** The released 12 by 12 by 12 Vehicle Chip silhouette, independent of either block registry. */
public final class VehiclePreviewShape {
    public static final int SIZE = 12;
    public static final int WORDS = SIZE * SIZE * SIZE / Integer.SIZE;
    public final float centerX, centerY, centerZ;
    private final int[] words;

    public VehiclePreviewShape(int[] words) {
        if (words.length != WORDS) throw new IllegalArgumentException("Invalid vehicle silhouette");
        this.words = words.clone();
        int minX = SIZE, minY = SIZE, minZ = SIZE, maxX = -1, maxY = -1, maxZ = -1;
        for (int y = 0; y < SIZE; y++) for (int z = 0; z < SIZE; z++) for (int x = 0; x < SIZE; x++) {
            if (!occupied(x, y, z)) continue;
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }
        centerX = center(minX, maxX);
        centerY = center(minY, maxY);
        centerZ = center(minZ, maxZ);
    }

    private static float center(int min, int max) {
        return max < min ? SIZE / 2F : (min + max + 1) / 2F;
    }

    public boolean occupied(int x, int y, int z) {
        int index = (y * SIZE + z) * SIZE + x;
        return (words[index >>> 5] & (1 << (index & 31))) != 0;
    }

    public int[] words() { return words.clone(); }

    public static void addCell(int[] words, int x, int y, int z, int width, int height, int depth) {
        if (words.length != WORDS || x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= depth)
            throw new IllegalArgumentException("Cell outside vehicle silhouette bounds");
        double scale = (double) SIZE / Math.max(width, Math.max(height, depth));
        int endX = Math.min(SIZE, (int) Math.ceil((x + 1) * scale));
        int endY = Math.min(SIZE, (int) Math.ceil((y + 1) * scale));
        int endZ = Math.min(SIZE, (int) Math.ceil((z + 1) * scale));
        for (int row = (int) (y * scale); row < endY; row++)
            for (int column = (int) (z * scale); column < endZ; column++)
                for (int pixel = (int) (x * scale); pixel < endX; pixel++) {
                    int index = (row * SIZE + column) * SIZE + pixel;
                    words[index >>> 5] |= 1 << (index & 31);
                }
    }
}
