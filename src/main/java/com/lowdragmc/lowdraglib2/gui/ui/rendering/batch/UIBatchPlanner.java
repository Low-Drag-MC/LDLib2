package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import org.jetbrains.annotations.ApiStatus;

import java.util.Arrays;

/**
 * Reorders recorded draw commands into as few same-key batches as possible while keeping every pair of
 * commands whose pixel bounds intersect in their original relative order.
 * <p>
 * Each command gets the lowest layer that is not below any earlier overlapping command of the same key and
 * strictly above any earlier overlapping command of a different key. Different-key commands in one layer
 * therefore never overlap, so a layer can be drawn key by key. Adjacent groups that share a key are merged,
 * including across layer boundaries.
 */
@ApiStatus.Internal
public final class UIBatchPlanner {
    private static final int BIG_CELLS = 64;

    private int n;
    private int[] key = new int[0];
    private int[] x0 = new int[0], y0 = new int[0], x1 = new int[0], y1 = new int[0];
    private int[] layer = new int[0];
    private int[] stamp = new int[0];

    private int[] cellHead = new int[0];
    private int[] nodeCmd = new int[0], nodeNext = new int[0];
    private int nodeCount;
    private int[] big = new int[0];
    private int bigCount;

    private int[] order = new int[0];
    private int orderCount;
    private int[] batchStart = new int[0], batchKey = new int[0];
    private int batchCount;

    private int[] groupKey = new int[0], groupHead = new int[0], groupTail = new int[0];
    private int[] groupNextInLayer = new int[0], layerGroups = new int[0];
    private int[] layerFirstGroup = new int[0], layerLastGroup = new int[0];
    private int[] cmdNext = new int[0];
    private int groupCount, maxLayer;

    public void reset(int capacity) {
        n = 0;
        grow(capacity);
    }

    private void grow(int capacity) {
        if (key.length < capacity) {
            int c = Math.max(capacity, key.length * 2);
            key = Arrays.copyOf(key, c);
            x0 = Arrays.copyOf(x0, c);
            y0 = Arrays.copyOf(y0, c);
            x1 = Arrays.copyOf(x1, c);
            y1 = Arrays.copyOf(y1, c);
        }
    }

    /**
     * Adds a command with half-open pixel bounds {@code [x0, x1) x [y0, y1)}; the bounds must not be empty.
     */
    public void add(int keyId, int minX, int minY, int maxX, int maxY) {
        if (n == key.length) grow(n + 1);
        key[n] = keyId;
        x0[n] = minX;
        y0[n] = minY;
        x1[n] = maxX;
        y1[n] = maxY;
        n++;
    }

    public int size() {
        return n;
    }

    /**
     * Plans the commands added since the last {@link #reset(int)}. Afterwards {@link #order(int)} lists command
     * indices in draw order and {@link #batchStart(int)} splits that order into single-key batches.
     */
    public void plan() {
        orderCount = 0;
        batchCount = 0;
        if (n == 0) return;
        ensure();
        assignLayers();
        group();
        emit();
    }

    public int orderCount() {
        return orderCount;
    }

    public int order(int i) {
        return order[i];
    }

    public int batchCount() {
        return batchCount;
    }

    /**
     * First position in the draw order of batch {@code b}; the batch ends at {@code batchStart(b + 1)} or at
     * {@link #orderCount()} for the last one.
     */
    public int batchStart(int b) {
        return batchStart[b];
    }

    public int batchEnd(int b) {
        return b + 1 < batchCount ? batchStart[b + 1] : orderCount;
    }

    public int batchKey(int b) {
        return batchKey[b];
    }

    public int layer(int i) {
        return layer[i];
    }

    public int key(int i) {
        return key[i];
    }

    public int minX(int i) {
        return x0[i];
    }

    public int minY(int i) {
        return y0[i];
    }

    public int maxX(int i) {
        return x1[i];
    }

    public int maxY(int i) {
        return y1[i];
    }

    private void ensure() {
        if (layer.length < n) {
            int c = Math.max(n, layer.length * 2);
            layer = new int[c];
            stamp = new int[c];
            order = new int[c];
            batchStart = new int[c];
            batchKey = new int[c];
            groupKey = new int[c];
            groupHead = new int[c];
            groupTail = new int[c];
            groupNextInLayer = new int[c];
            layerGroups = new int[c];
            cmdNext = new int[c];
            big = new int[c];
        }
        Arrays.fill(stamp, 0, n, -1);
    }

    private void assignLayers() {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            minX = Math.min(minX, x0[i]);
            minY = Math.min(minY, y0[i]);
            maxX = Math.max(maxX, x1[i]);
            maxY = Math.max(maxY, y1[i]);
        }
        int w = maxX - minX, h = maxY - minY;
        int cell = Math.max(16, (Math.max(w, h) + 63) / 64);
        int cols = (w + cell - 1) / cell, rows = (h + cell - 1) / cell;
        int cells = Math.max(1, cols * rows);
        if (cellHead.length < cells) cellHead = new int[Math.max(cells, cellHead.length * 2)];
        Arrays.fill(cellHead, 0, cells, -1);
        nodeCount = 0;
        bigCount = 0;

        for (int i = 0; i < n; i++) {
            int cx0 = (x0[i] - minX) / cell, cy0 = (y0[i] - minY) / cell;
            int cx1 = (x1[i] - 1 - minX) / cell, cy1 = (y1[i] - 1 - minY) / cell;
            int k = key[i];
            int top = -1;
            boolean foreignOnTop = false;

            for (int b = 0; b < bigCount; b++) {
                int j = big[b];
                if (overlaps(i, j)) {
                    int l = layer[j];
                    if (l > top) {
                        top = l;
                        foreignOnTop = key[j] != k;
                    } else if (l == top && key[j] != k) {
                        foreignOnTop = true;
                    }
                }
            }
            for (int cy = cy0; cy <= cy1; cy++) {
                for (int cx = cx0; cx <= cx1; cx++) {
                    for (int node = cellHead[cy * cols + cx]; node >= 0; node = nodeNext[node]) {
                        int j = nodeCmd[node];
                        if (stamp[j] == i) continue;
                        stamp[j] = i;
                        if (overlaps(i, j)) {
                            int l = layer[j];
                            if (l > top) {
                                top = l;
                                foreignOnTop = key[j] != k;
                            } else if (l == top && key[j] != k) {
                                foreignOnTop = true;
                            }
                        }
                    }
                }
            }
            layer[i] = top < 0 ? 0 : (foreignOnTop ? top + 1 : top);

            int covered = (cx1 - cx0 + 1) * (cy1 - cy0 + 1);
            if (covered > BIG_CELLS) {
                big[bigCount++] = i;
            } else {
                int need = nodeCount + covered;
                if (nodeCmd.length < need) {
                    int c = Math.max(need, nodeCmd.length * 2);
                    nodeCmd = Arrays.copyOf(nodeCmd, c);
                    nodeNext = Arrays.copyOf(nodeNext, c);
                }
                for (int cy = cy0; cy <= cy1; cy++) {
                    for (int cx = cx0; cx <= cx1; cx++) {
                        int c = cy * cols + cx;
                        nodeCmd[nodeCount] = i;
                        nodeNext[nodeCount] = cellHead[c];
                        cellHead[c] = nodeCount++;
                    }
                }
            }
        }
    }

    private boolean overlaps(int a, int b) {
        return x0[a] < x1[b] && x0[b] < x1[a] && y0[a] < y1[b] && y0[b] < y1[a];
    }

    private void group() {
        groupCount = 0;
        maxLayer = 0;
        for (int i = 0; i < n; i++) maxLayer = Math.max(maxLayer, layer[i]);
        if (layerFirstGroup.length < maxLayer + 1) {
            int c = Math.max(maxLayer + 1, layerFirstGroup.length * 2);
            layerFirstGroup = new int[c];
            layerLastGroup = new int[c];
        }
        Arrays.fill(layerFirstGroup, 0, maxLayer + 1, -1);
        Arrays.fill(layerLastGroup, 0, maxLayer + 1, -1);
        for (int i = 0; i < n; i++) {
            int l = layer[i], k = key[i];
            int g = layerFirstGroup[l];
            while (g >= 0 && groupKey[g] != k) g = groupNextInLayer[g];
            if (g < 0) {
                g = groupCount++;
                groupKey[g] = k;
                groupHead[g] = i;
                groupTail[g] = i;
                groupNextInLayer[g] = -1;
                if (layerLastGroup[l] < 0) layerFirstGroup[l] = g;
                else groupNextInLayer[layerLastGroup[l]] = g;
                layerLastGroup[l] = g;
            } else {
                cmdNext[groupTail[g]] = i;
                groupTail[g] = i;
            }
            cmdNext[i] = -1;
        }
    }

    private void emit() {
        int prevKey = Integer.MIN_VALUE;
        for (int l = 0; l <= maxLayer; l++) {
            int count = 0;
            for (int g = layerFirstGroup[l]; g >= 0; g = groupNextInLayer[g]) layerGroups[count++] = g;
            if (count == 0) continue;
            int first = -1;
            for (int t = 0; t < count; t++) {
                if (groupKey[layerGroups[t]] == prevKey) {
                    first = t;
                    break;
                }
            }
            int last = -1;
            if (l < maxLayer && count > 1) {
                for (int ng = layerFirstGroup[l + 1]; ng >= 0 && last < 0; ng = groupNextInLayer[ng]) {
                    for (int t = 0; t < count; t++) {
                        if (t != first && groupKey[layerGroups[t]] == groupKey[ng]) {
                            last = t;
                            break;
                        }
                    }
                }
            }
            if (first >= 0) emitGroup(layerGroups[first]);
            for (int t = 0; t < count; t++) {
                if (t != first && t != last) emitGroup(layerGroups[t]);
            }
            if (last >= 0) emitGroup(layerGroups[last]);
            prevKey = batchKey[batchCount - 1];
        }
    }

    private void emitGroup(int g) {
        int k = groupKey[g];
        if (batchCount == 0 || batchKey[batchCount - 1] != k) {
            batchStart[batchCount] = orderCount;
            batchKey[batchCount] = k;
            batchCount++;
        }
        for (int i = groupHead[g]; i >= 0; i = cmdNext[i]) order[orderCount++] = i;
    }
}
