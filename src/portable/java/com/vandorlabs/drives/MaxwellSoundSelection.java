package com.vandorlabs.drives;

/** Stable, bounded nearest-source selection. Preview sources precede ordinary engine sounds. */
public final class MaxwellSoundSelection<T> {
    private final Object[] values;
    private final double[] distances;
    private final boolean[] previews;
    private int size;

    public MaxwellSoundSelection(int capacity) {
        if (capacity < 0) throw new IllegalArgumentException("negative capacity");
        values = new Object[capacity];
        distances = new double[capacity];
        previews = new boolean[capacity];
    }

    /** Retains at most the configured capacity, in the same order as a stable full sort. */
    public void offer(T value, double distance, boolean preview) {
        if (values.length == 0) return;
        if (size == values.length && !before(distance, preview, size - 1)) return;
        int at = Math.min(size, values.length - 1);
        while (at > 0 && before(distance, preview, at - 1)) {
            values[at] = values[at - 1];
            distances[at] = distances[at - 1];
            previews[at] = previews[at - 1];
            at--;
        }
        values[at] = value;
        distances[at] = distance;
        previews[at] = preview;
        if (size < values.length) size++;
    }

    private boolean before(double distance, boolean preview, int at) {
        return preview != previews[at] ? preview : Double.compare(distance, distances[at]) < 0;
    }

    public int size() { return size; }

    @SuppressWarnings("unchecked")
    public T get(int index) {
        if (index < 0 || index >= size) throw new IndexOutOfBoundsException(Integer.toString(index));
        return (T)values[index];
    }
}
