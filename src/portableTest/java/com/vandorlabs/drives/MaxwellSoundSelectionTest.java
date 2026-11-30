package com.vandorlabs.drives;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Bounded selection must preserve the old stable ordering, including preview priority and ties. */
public final class MaxwellSoundSelectionTest {
    private static final class Source {
        final double distance;
        final boolean preview;
        Source(double distance, boolean preview) { this.distance = distance; this.preview = preview; }
    }

    public static void main(String[] args) {
        Random random = new Random(581631);
        for (int capacity : new int[]{0, 1, 4, 8}) {
            compare(new ArrayList<Source>(), capacity);
            List<Source> ties = new ArrayList<>();
            List<Source> ascending = new ArrayList<>();
            List<Source> descending = new ArrayList<>();
            List<Source> shuffled = new ArrayList<>();
            for (int i = 0; i < 10000; i++) {
                ties.add(new Source(12, false));
                ascending.add(new Source(i, false));
                descending.add(new Source(10000 - i, false));
                shuffled.add(new Source(random.nextInt(1000), random.nextInt(3000) == 0));
            }
            // A distant preview must still displace a closer ordinary source at full capacity.
            ties.add(new Source(100000, true));
            ascending.add(new Source(100000, true));
            descending.add(new Source(100000, true));
            compare(ties, capacity);
            compare(ascending, capacity);
            compare(descending, capacity);
            compare(shuffled, capacity);
        }
        System.out.println("MaxwellSoundSelectionTest PASS stable ties, preview priority, nearest order and bounded retention");
    }

    private static void compare(List<Source> sources, int capacity) {
        MaxwellSoundSelection<Source> selected = new MaxwellSoundSelection<>(capacity);
        for (Source source : sources) {
            selected.offer(source, source.distance, source.preview);
            need(selected.size() <= capacity, "selection grew with the source count");
        }
        List<Source> sorted = new ArrayList<>(sources);
        sorted.sort(Comparator.comparing((Source source) -> !source.preview).thenComparingDouble(source -> source.distance));
        need(selected.size() == Math.min(capacity, sorted.size()), "selection size differs from full sort");
        for (int i = 0; i < selected.size(); i++)
            need(selected.get(i) == sorted.get(i), "selection differs from stable full sort at " + i);
    }

    private static void need(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
