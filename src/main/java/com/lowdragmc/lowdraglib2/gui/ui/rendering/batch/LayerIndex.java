package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import org.jetbrains.annotations.ApiStatus;

import java.util.Arrays;

/**
 * Finds the layer an element belongs on: above everything it overlaps, or level with the highest of it when that has
 * the same key. Layers are drawn from 0 up, and the elements of one layer by key but otherwise in the order they were
 * placed, so of two that overlap the later is drawn last.
 *
 * <p>A few elements are compared one by one. More are sorted into a grid over the screen, so that placing one looks
 * only at those near it.
 */
@ApiStatus.Internal
public final class LayerIndex {
    /** The key of an element nothing that overlaps it can share a layer with. */
    public static final int ALONE = -1;
    /** The key of an element drawn after everything else on its layer, so on top of it wherever it is. */
    public static final int LAST = -2;

    private static final int GRID = 64;
    /** Up to this many elements a grid costs more than it saves. */
    private static final int LINEAR = 24;
    /** An element over more cells than this is kept apart and compared with every other. */
    private static final int BIG_CELLS = 64;

    private int size;
    private int[] keys = new int[LINEAR];
    private float[] boxes = new float[LINEAR * 4];
    private int[] layers = new int[LINEAR];
    private int layerCount;

    private float cellsPerX, cellsPerY;
    private boolean gridded;
    private int[] cellHead, cellTop;
    private int[] linkElement, linkNext;
    private int linkCount;
    private int[] big;
    private int bigCount;

    private int placing;
    private float left, top, right, bottom;
    private int highest;
    private boolean shareable;

    /** Forgets every element. The screen's size only decides how the grid is spread; elements may lie outside it. */
    public void clear(float screenWidth, float screenHeight) {
        size = 0;
        layerCount = 0;
        gridded = false;
        cellsPerX = GRID / Math.max(1, screenWidth);
        cellsPerY = GRID / Math.max(1, screenHeight);
    }

    public int size() {
        return size;
    }

    /**
     * Adds an element that covers {@code [left, right) x [top, bottom)} and returns its layer. {@code key} is what
     * decides the order on a layer, from 0 up, or {@link #ALONE} or {@link #LAST}.
     */
    public int place(int key, float left, float top, float right, float bottom) {
        placing = key;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        highest = -1;
        shareable = true;
        if (gridded) {
            findInGrid();
        } else {
            for (int i = size - 1; i >= 0; i--) compare(i);
        }
        int layer = Math.max(0, shareable ? highest : highest + 1);
        add(key, left, top, right, bottom, layer);
        return layer;
    }

    /** Adds an element that was put on {@code layer} without asking. */
    public void add(int key, float left, float top, float right, float bottom, int layer) {
        if (size == keys.length) {
            keys = Arrays.copyOf(keys, size * 2);
            boxes = Arrays.copyOf(boxes, size * 8);
            layers = Arrays.copyOf(layers, size * 2);
        }
        int i = size++;
        keys[i] = key;
        boxes[i * 4] = left;
        boxes[i * 4 + 1] = top;
        boxes[i * 4 + 2] = right;
        boxes[i * 4 + 3] = bottom;
        layers[i] = layer;
        layerCount = Math.max(layerCount, layer + 1);
        if (gridded) {
            link(i);
        } else if (size > LINEAR) {
            buildGrid();
        }
    }

    private void buildGrid() {
        gridded = true;
        if (cellHead == null) {
            cellHead = new int[GRID * GRID];
            cellTop = new int[GRID * GRID];
            linkElement = new int[1024];
            linkNext = new int[1024];
            big = new int[32];
        }
        Arrays.fill(cellHead, -1);
        Arrays.fill(cellTop, -1);
        linkCount = 0;
        bigCount = 0;
        for (int i = 0; i < size; i++) link(i);
    }

    private void link(int i) {
        int x0 = column(boxes[i * 4]), x1 = Math.max(x0, column(boxes[i * 4 + 2]));
        int y0 = row(boxes[i * 4 + 1]), y1 = Math.max(y0, row(boxes[i * 4 + 3]));
        int cells = (x1 - x0 + 1) * (y1 - y0 + 1);
        if (cells > BIG_CELLS) {
            if (bigCount == big.length) big = Arrays.copyOf(big, bigCount * 2);
            big[bigCount++] = i;
            return;
        }
        if (linkCount + cells > linkElement.length) {
            linkElement = Arrays.copyOf(linkElement, linkElement.length * 2);
            linkNext = Arrays.copyOf(linkNext, linkNext.length * 2);
        }
        int layer = layers[i];
        for (int y = y0; y <= y1; y++) {
            for (int cell = y * GRID + x0, end = y * GRID + x1; cell <= end; cell++) {
                linkElement[linkCount] = i;
                linkNext[linkCount] = cellHead[cell];
                cellHead[cell] = linkCount++;
                if (layer > cellTop[cell]) cellTop[cell] = layer;
            }
        }
    }

    private void findInGrid() {
        for (int b = bigCount - 1; b >= 0; b--) compare(big[b]);
        int x0 = column(left), x1 = Math.max(x0, column(right));
        int y0 = row(top), y1 = Math.max(y0, row(bottom));
        for (int y = y0; y <= y1; y++) {
            for (int cell = y * GRID + x0, end = y * GRID + x1; cell <= end; cell++) {
                if (!matters(cellTop[cell])) continue;
                for (int link = cellHead[cell]; link >= 0; link = linkNext[link]) compare(linkElement[link]);
                if (highest == layerCount - 1 && !shareable) return;
            }
        }
    }

    private boolean matters(int layer) {
        return layer > highest || layer == highest && shareable;
    }

    private void compare(int i) {
        int layer = layers[i];
        if (!matters(layer)) return;
        int box = i * 4;
        if (!(boxes[box] < right && boxes[box + 2] > left && boxes[box + 1] < bottom && boxes[box + 3] > top)) return;
        boolean share = placing == LAST || placing >= 0 && placing == keys[i];
        shareable = layer > highest ? share : shareable && share;
        highest = layer;
    }

    private int column(float x) {
        return cell(x * cellsPerX);
    }

    private int row(float y) {
        return cell(y * cellsPerY);
    }

    private static int cell(float cell) {
        // the cast truncates toward zero and turns NaN into 0, so everything left of the screen lands in cell 0
        return Math.clamp((int) cell, 0, GRID - 1);
    }
}
