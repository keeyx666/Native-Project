package com.keey.x;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Pure shuffle-bag operations: one visit per track per cycle, excluding the current track. */
public final class ShuffleQueuePolicy {
    private ShuffleQueuePolicy() {}

    public static ArrayList<Integer> createBag(int size, int currentIndex, Random random) {
        ArrayList<Integer> bag = new ArrayList<>();
        if (size <= 1 || random == null) return bag;
        for (int i = 0; i < size; i++) {
            if (i != currentIndex) bag.add(i);
        }
        Collections.shuffle(bag, random);
        return bag;
    }

    /** Removes and returns a valid next item; repairs stale/duplicate bag entries safely. */
    public static int takeNext(List<Integer> bag, int size, int currentIndex, Random random) {
        if (size <= 0) return -1;
        if (size == 1) return 0;
        if (bag == null) return fallback(currentIndex, size);
        for (int i = bag.size() - 1; i >= 0; i--) {
            Integer value = bag.get(i);
            if (value == null || value < 0 || value >= size || value == currentIndex
                    || bag.indexOf(value) != i) {
                bag.remove(i);
            }
        }
        if (bag.isEmpty()) bag.addAll(createBag(size, currentIndex, random));
        if (bag.isEmpty()) return fallback(currentIndex, size);
        return bag.remove(bag.size() - 1);
    }

    private static int fallback(int currentIndex, int size) {
        return currentIndex >= 0 && currentIndex < size ? (currentIndex + 1) % size : 0;
    }
}
