package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link LayerIndex} against comparing every element with every other. */
class LayerIndexTest {
    private static final float WIDTH = 480, HEIGHT = 270;

    private record Box(int key, float left, float top, float right, float bottom) {
        boolean sharesWith(Box below) {
            return key == LayerIndex.LAST || key != LayerIndex.ALONE && key == below.key;
        }

        boolean overlaps(Box other) {
            return left < other.right && right > other.left && top < other.bottom && bottom > other.top;
        }
    }

    private static int place(LayerIndex index, Box box) {
        return index.place(box.key, box.left, box.top, box.right, box.bottom);
    }

    private static int expected(List<Box> below, List<Integer> layers, Box box) {
        int highest = -1;
        boolean shared = true;
        for (int i = 0; i < below.size(); i++) {
            if (!below.get(i).overlaps(box)) continue;
            boolean shares = box.sharesWith(below.get(i));
            if (layers.get(i) > highest) {
                highest = layers.get(i);
                shared = shares;
            } else if (layers.get(i) == highest) {
                shared &= shares;
            }
        }
        return highest < 0 ? 0 : shared ? highest : highest + 1;
    }

    private static Box random(Random random, List<Box> placed) {
        float width = extent(random), height = extent(random);
        float left = random.nextFloat() * (WIDTH + 80) - 60, top = random.nextFloat() * (HEIGHT + 80) - 60;
        if (random.nextBoolean()) {
            left = Math.round(left);
            top = Math.round(top);
            width = Math.round(width);
            height = Math.round(height);
        }
        if (!placed.isEmpty() && random.nextInt(4) == 0) {
            // edge to edge with one placed before
            var neighbour = placed.get(random.nextInt(placed.size()));
            left = random.nextBoolean() ? neighbour.right : neighbour.left - width;
            top = neighbour.top;
        }
        return new Box(random.nextInt(5) - 2, left, top, left + width, top + height);
    }

    private static float extent(Random random) {
        return switch (random.nextInt(12)) {
            case 0 -> 0;
            case 1 -> -random.nextFloat() * 4;
            case 2 -> random.nextFloat() * 700;
            default -> random.nextFloat() * 50;
        };
    }

    @Test
    void placesLikeComparingWithEveryElement() {
        var random = new Random(20261222);
        var index = new LayerIndex();
        for (int run = 0; run < 300; run++) {
            index.clear(WIDTH, HEIGHT);
            var boxes = new ArrayList<Box>();
            var layers = new ArrayList<Integer>();
            int count = random.nextInt(run % 10 == 0 ? 900 : 120);
            for (int i = 0; i < count; i++) {
                var box = random(random, boxes);
                int layer;
                if (random.nextInt(20) == 0) {
                    layer = random.nextInt(6);
                    index.add(box.key, box.left, box.top, box.right, box.bottom, layer);
                } else {
                    layer = place(index, box);
                    assertEquals(expected(boxes, layers, box), layer, "run " + run + ", element " + i + ": " + box);
                }
                boxes.add(box);
                layers.add(layer);
            }
            assertEquals(count, index.size());
        }
    }

    @Test
    void sortingALayerByKeyKeepsOverlappingElementsInOrder() {
        var random = new Random(7);
        var index = new LayerIndex();
        index.clear(WIDTH, HEIGHT);
        var boxes = new ArrayList<Box>();
        var layers = new ArrayList<Integer>();
        for (int i = 0; i < 1500; i++) {
            var box = random(random, boxes);
            layers.add(place(index, box));
            boxes.add(box);
        }
        int overlapping = 0;
        for (int above = 0; above < boxes.size(); above++) {
            for (int below = 0; below < above; below++) {
                if (!boxes.get(below).overlaps(boxes.get(above))) continue;
                overlapping++;
                int gap = layers.get(above) - layers.get(below);
                assertTrue(gap > 0 || gap == 0 && boxes.get(above).sharesWith(boxes.get(below)),
                        boxes.get(above) + " over " + boxes.get(below));
            }
        }
        assertTrue(overlapping > 1000, "the boxes overlap: " + overlapping);
    }

    @Test
    void touchingElementsShareALayer() {
        var index = new LayerIndex();
        index.clear(WIDTH, HEIGHT);
        for (int i = 0; i < 200; i++) {
            float x = i % 20 * 10.25f, y = i / 20 * 10.25f;
            assertEquals(0, place(index, new Box(i, x, y, x + 10.25f, y + 10.25f)));
        }
        assertEquals(1, place(index, new Box(0, 10, 10, 11, 11)));
    }

    @Test
    void lastSharesWithWhateverIsBelowButNothingSharesWithIt() {
        var index = new LayerIndex();
        index.clear(WIDTH, HEIGHT);
        assertEquals(0, place(index, new Box(0, 0, 0, 10, 10)));
        assertEquals(1, place(index, new Box(1, 0, 0, 10, 10)));
        assertEquals(1, place(index, new Box(LayerIndex.LAST, 0, 0, 10, 10)));
        assertEquals(1, place(index, new Box(LayerIndex.LAST, 0, 0, 10, 10)));
        assertEquals(2, place(index, new Box(1, 0, 0, 10, 10)));
        assertEquals(3, place(index, new Box(LayerIndex.ALONE, 0, 0, 10, 10)));
        assertEquals(4, place(index, new Box(LayerIndex.ALONE, 0, 0, 10, 10)));
    }

    @Test
    void forgetsEverythingWhenCleared() {
        var index = new LayerIndex();
        for (int frame = 0; frame < 3; frame++) {
            index.clear(WIDTH, HEIGHT);
            for (int i = 0; i < 100; i++) {
                assertEquals(i, place(index, new Box(i, 0, 0, 30, 30)));
            }
        }
    }
}
