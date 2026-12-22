package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayerSorterTest {
    private record Element(int key, int number) {
    }

    private static final Comparator<Element> BY_KEY = Comparator.comparingInt(Element::key);

    private int number;

    private List<Element> layer(int... keys) {
        var layer = new ArrayList<Element>();
        for (int key : keys) layer.add(new Element(key, number++));
        return layer;
    }

    private static List<Integer> keys(List<Element> layer) {
        return layer.stream().map(Element::key).toList();
    }

    private static List<List<Integer>> sorted(List<List<Element>> layers) {
        new LayerSorter<>(Element::key).sort(layers, BY_KEY);
        return layers.stream().map(LayerSorterTest::keys).toList();
    }

    /** An empty layer draws something else, which is not counted. */
    private static int draws(List<List<Element>> layers) {
        int draws = 0, previous = -1;
        for (var layer : layers) {
            if (layer.isEmpty()) previous = -1;
            for (var element : layer) {
                if (element.key != previous) draws++;
                previous = element.key;
            }
        }
        return draws;
    }

    private static int fewestDraws(List<List<Element>> layers, int from, int previous) {
        if (from == layers.size()) return 0;
        var groups = layers.get(from).stream().map(Element::key).distinct().toList();
        if (groups.isEmpty()) return fewestDraws(layers, from + 1, -1);
        int fewest = Integer.MAX_VALUE;
        for (int first : groups) {
            for (int last : groups) {
                if (first == last && groups.size() > 1) continue;
                fewest = Math.min(fewest, groups.size() - (first == previous ? 1 : 0) + fewestDraws(layers, from + 1, last));
            }
        }
        return fewest;
    }

    @Test
    void bringsTheElementsOfAKeyTogetherInTheOrderAsked() {
        assertEquals(List.of(List.of(1, 1, 2, 2, 3)), sorted(List.of(layer(2, 1, 3, 1, 2))));
    }

    @Test
    void aSharedKeyEndsOneLayerAndBeginsTheNext() {
        assertEquals(List.of(List.of(2, 3, 1), List.of(1, 5, 4), List.of(4)),
                sorted(List.of(layer(1, 2, 3), layer(1, 4, 5), layer(4))));
    }

    @Test
    void leavesAKeyToTheLayersThatHaveNoOther() {
        assertEquals(List.of(List.of(1, 2), List.of(2, 1), List.of(1, 3)),
                sorted(List.of(layer(1, 2), layer(1, 2), layer(1, 3))));
    }

    @Test
    void somethingElseInBetweenBreaksARun() {
        assertEquals(List.of(List.of(1, 2), List.of(), List.of(1, 2)),
                sorted(List.of(layer(1, 2), layer(), layer(1, 2))));
    }

    @Test
    void takesFewDrawsAndLosesNothing() {
        var random = new Random(20261222);
        var sorter = new LayerSorter<>(Element::key);
        int total = 0, fewestTotal = 0;
        for (int run = 0; run < 4000; run++) {
            var layers = new ArrayList<List<Element>>();
            for (int i = random.nextInt(6); i >= 0; i--) {
                layers.add(layer(random.ints(random.nextInt(6), 0, 6).toArray()));
            }
            var before = layers.stream().map(List::copyOf).toList();
            int fewest = fewestDraws(before, 0, -1);
            sorter.sort(layers, BY_KEY);
            int draws = draws(layers);
            // it looks two layers ahead, further apart than that a choice may turn out worse than another
            if (layers.size() <= 3) assertEquals(fewest, draws, before + " became " + layers);
            total += draws;
            fewestTotal += fewest;
            for (int i = 0; i < layers.size(); i++) {
                for (int key = 0; key < 6; key++) {
                    int wanted = key;
                    assertEquals(before.get(i).stream().filter(e -> e.key == wanted).toList(),
                            layers.get(i).stream().filter(e -> e.key == wanted).toList());
                }
            }
        }
        assertTrue(total < fewestTotal * 1.01, total + " draws, " + fewestTotal + " would do");
    }

    @Test
    void growsWithTheFrame() {
        var random = new Random(3);
        var layers = new ArrayList<List<Element>>();
        for (int i = 0; i < 20; i++) layers.add(layer(random.ints(3000, 0, 700).toArray()));
        new LayerSorter<>(Element::key).sort(layers, BY_KEY);
        for (var layer : layers) {
            assertEquals(3000, layer.size());
            long groups = layer.stream().map(Element::key).distinct().count();
            assertEquals(groups, draws(List.of(layer)));
        }
        assertTrue(draws(layers) < 20 * 700);
    }
}
