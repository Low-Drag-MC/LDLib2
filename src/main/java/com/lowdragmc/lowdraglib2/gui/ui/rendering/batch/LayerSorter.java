package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import org.jetbrains.annotations.ApiStatus;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Puts the elements of every layer in an order that takes few draws, where one draw covers a run of elements
 * with the same key: those of a layer are brought together, and where two layers in a row have a key in common, it ends
 * the first and begins the second. Elements with the same key keep their order.
 */
@ApiStatus.Internal
public final class LayerSorter<T> {
    private static final int NONE = -1;

    private final ToIntFunction<? super T> keys;
    private Layer current = new Layer(), next = new Layer(), afterNext = new Layer();
    private Object[] sorted = new Object[64];

    /** {@code keys} numbers the ways elements are drawn, from 0 up. */
    public LayerSorter(ToIntFunction<? super T> keys) {
        this.keys = keys;
    }

    /**
     * Sorts each of {@code layers}, which are drawn one after another. An empty one stands for something else drawn in
     * between. {@code order} is asked only about elements with different keys, and only where the count of draws does
     * not decide.
     */
    public void sort(List<? extends List<T>> layers, Comparator<? super T> order) {
        int count = layers.size();
        load(next, layers, 0);
        load(afterNext, layers, 1);
        int previous = NONE;
        for (int i = 0; i < count; i++) {
            var loaded = current;
            current = next;
            next = afterNext;
            afterNext = loaded;
            load(afterNext, layers, i + 2);
            previous = arrange(layers.get(i), order, previous);
        }
        current.clear();
        next.clear();
        afterNext.clear();
    }

    private void load(Layer layer, List<? extends List<T>> layers, int index) {
        layer.load(index < layers.size() ? layers.get(index) : List.of(), keys);
    }

    /** Sorts {@link #current}, drawn after an element with key {@code previous}, and returns the key it ends with. */
    @SuppressWarnings("unchecked")
    private int arrange(List<T> elements, Comparator<? super T> order, int previous) {
        int count = current.groupCount;
        if (count == 0) return NONE;
        if (count == 1) return current.groups[0].key;
        int first = current.has(previous) ? previous : NONE;
        int last = NONE;
        for (int i = 0; i < count; i++) {
            int key = current.groups[i].key;
            if (key == first || !next.has(key)) continue;
            last = key;
            // one the layer after that has as well is worth more there
            if (!afterNext.has(key)) break;
        }
        Arrays.sort(current.groups, 0, count, (a, b) -> order.compare((T) a.first, (T) b.first));
        if (first != NONE) move(first, 0);
        if (last != NONE) move(last, count - 1);
        write(elements);
        return current.groups[count - 1].key;
    }

    private void move(int key, int to) {
        var groups = current.groups;
        int from = 0;
        while (groups[from].key != key) from++;
        var group = groups[from];
        if (from > to) {
            System.arraycopy(groups, to, groups, to + 1, from - to);
        } else {
            System.arraycopy(groups, from + 1, groups, from, to - from);
        }
        groups[to] = group;
    }

    @SuppressWarnings("unchecked")
    private void write(List<T> elements) {
        int size = elements.size();
        if (sorted.length < size) sorted = new Object[Math.max(size, sorted.length * 2)];
        int offset = 0;
        for (int i = 0; i < current.groupCount; i++) {
            var group = current.groups[i];
            group.offset = offset;
            offset += group.size;
        }
        for (int i = 0; i < size; i++) {
            sorted[current.groupOf[i].offset++] = elements.get(i);
        }
        for (int i = 0; i < size; i++) {
            elements.set(i, (T) sorted[i]);
        }
        Arrays.fill(sorted, 0, size, null);
    }

    private static final class Group {
        private int key;
        private int size;
        private int offset;
        private Object first;
    }

    /** The elements of a layer by key. */
    private static final class Layer {
        private Group[] groups = new Group[8];
        private int groupCount;
        /** By element. */
        private Group[] groupOf = new Group[64];
        private Group[] byKey = new Group[16];

        private <T> void load(List<T> elements, ToIntFunction<? super T> keys) {
            clear();
            int size = elements.size();
            if (groupOf.length < size) groupOf = Arrays.copyOf(groupOf, Math.max(size, groupOf.length * 2));
            Group group = null;
            for (int i = 0; i < size; i++) {
                var element = elements.get(i);
                int key = keys.applyAsInt(element);
                if (group == null || group.key != key) group = group(key, element);
                group.size++;
                groupOf[i] = group;
            }
        }

        private Group group(int key, Object element) {
            if (key >= byKey.length) byKey = Arrays.copyOf(byKey, Math.max(key + 1, byKey.length * 2));
            var group = byKey[key];
            if (group != null) return group;
            if (groupCount == groups.length) groups = Arrays.copyOf(groups, groupCount * 2);
            group = groups[groupCount];
            if (group == null) group = groups[groupCount] = new Group();
            groupCount++;
            group.key = key;
            group.size = 0;
            group.first = element;
            return byKey[key] = group;
        }

        private boolean has(int key) {
            return key >= 0 && key < byKey.length && byKey[key] != null;
        }

        private void clear() {
            for (int i = 0; i < groupCount; i++) {
                byKey[groups[i].key] = null;
                groups[i].first = null;
            }
            groupCount = 0;
        }
    }
}
