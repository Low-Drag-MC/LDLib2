package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class UIBatchPlannerTest {

    private record Cmd(int key, int x0, int y0, int x1, int y1) {
        boolean overlaps(Cmd o) {
            return x0 < o.x1 && o.x0 < x1 && y0 < o.y1 && o.y0 < y1;
        }
    }

    private static UIBatchPlanner plan(Cmd... cmds) {
        var planner = new UIBatchPlanner();
        planner.reset(cmds.length);
        for (var c : cmds) planner.add(c.key, c.x0, c.y0, c.x1, c.y1);
        planner.plan();
        verify(planner, cmds);
        return planner;
    }

    private static void verify(UIBatchPlanner planner, Cmd[] cmds) {
        int n = cmds.length;
        assertEquals(n, planner.orderCount());
        int[] pos = new int[n];
        java.util.Arrays.fill(pos, -1);
        for (int p = 0; p < n; p++) {
            int i = planner.order(p);
            assertEquals(-1, pos[i], "command emitted twice");
            pos[i] = p;
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (cmds[i].overlaps(cmds[j])) {
                    assertTrue(pos[i] < pos[j], "overlapping commands " + i + " and " + j + " swapped");
                }
            }
        }
        int covered = 0;
        for (int b = 0; b < planner.batchCount(); b++) {
            assertEquals(covered, planner.batchStart(b));
            for (int p = planner.batchStart(b); p < planner.batchEnd(b); p++) {
                assertEquals(planner.batchKey(b), cmds[planner.order(p)].key, "batch mixes keys");
            }
            if (b > 0) assertNotEquals(planner.batchKey(b - 1), planner.batchKey(b), "adjacent batches not merged");
            covered = planner.batchEnd(b);
        }
        assertEquals(n, covered);
        for (int i = 0; i < n; i++) {
            int expected = 0;
            for (int j = 0; j < i; j++) {
                if (cmds[i].overlaps(cmds[j])) {
                    expected = Math.max(expected, planner.layer(j) + (cmds[j].key == cmds[i].key ? 0 : 1));
                }
            }
            assertEquals(expected, planner.layer(i), "layer of " + i);
        }
    }

    @Test
    void empty() {
        var planner = plan();
        assertEquals(0, planner.batchCount());
    }

    @Test
    void cardsWithTextCollapseToTwoBatches() {
        var cmds = new Cmd[200];
        for (int i = 0; i < 100; i++) {
            int x = (i % 10) * 50, y = (i / 10) * 30;
            cmds[i * 2] = new Cmd(0, x, y, x + 45, y + 25);
            cmds[i * 2 + 1] = new Cmd(1, x + 5, y + 5, x + 40, y + 15);
        }
        assertEquals(2, plan(cmds).batchCount());
    }

    @Test
    void sandwichKeepsThreeBatches() {
        assertEquals(3, plan(
                new Cmd(0, 0, 0, 10, 10),
                new Cmd(1, 0, 0, 10, 10),
                new Cmd(0, 0, 0, 10, 10)).batchCount());
    }

    @Test
    void sameKeyOverlapStaysInOneBatch() {
        assertEquals(1, plan(
                new Cmd(3, 0, 0, 10, 10),
                new Cmd(3, 5, 5, 15, 15),
                new Cmd(3, 2, 2, 8, 8)).batchCount());
    }

    @Test
    void touchingEdgesDoNotOverlap() {
        assertEquals(2, plan(
                new Cmd(0, 0, 0, 10, 10),
                new Cmd(1, 10, 0, 20, 10),
                new Cmd(0, 20, 0, 30, 10),
                new Cmd(1, 0, 10, 10, 20)).batchCount());
    }

    @Test
    void layerBoundaryMergesMatchingKeys() {
        // layer 0: A(bg), B(other); layer 1: B over A; the planner should end layer 0 with B so it merges
        var planner = plan(
                new Cmd(0, 0, 0, 100, 100),
                new Cmd(1, 200, 0, 300, 100),
                new Cmd(1, 10, 10, 20, 20));
        assertEquals(2, planner.batchCount());
    }

    @Test
    void fullScreenBackgroundsAreFences() {
        var cmds = new Cmd[]{
                new Cmd(0, 0, 0, 3840, 2160),
                new Cmd(1, 10, 10, 20, 20),
                new Cmd(0, 0, 0, 3840, 2160),
                new Cmd(1, 30, 30, 40, 40)
        };
        assertEquals(4, plan(cmds).batchCount());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5, 8, 13, 21, 34})
    void randomScenesKeepOverlapOrder(int seed) {
        var random = new Random(seed);
        for (int round = 0; round < 20; round++) {
            int n = 1 + random.nextInt(seed < 8 ? 40 : 600);
            int keys = 1 + random.nextInt(6);
            int size = 200 + random.nextInt(4000);
            var cmds = new Cmd[n];
            for (int i = 0; i < n; i++) {
                int w = 1 + (random.nextInt(10) == 0 ? random.nextInt(size) : random.nextInt(Math.max(1, size / 10)));
                int h = 1 + (random.nextInt(10) == 0 ? random.nextInt(size) : random.nextInt(Math.max(1, size / 10)));
                int x = random.nextInt(size) - size / 8, y = random.nextInt(size) - size / 8;
                cmds[i] = new Cmd(random.nextInt(keys), x, y, x + w, y + h);
            }
            plan(cmds);
        }
    }

    @Test
    void addingPastTheInitialCapacityKeepsEarlierCommands() {
        var planner = new UIBatchPlanner();
        planner.reset(1);
        var random = new Random(11);
        var cmds = new Cmd[700];
        for (int i = 0; i < cmds.length; i++) {
            int x = random.nextInt(2000), y = random.nextInt(2000);
            cmds[i] = new Cmd(random.nextInt(5), x, y, x + 1 + random.nextInt(150), y + 1 + random.nextInt(150));
            planner.add(cmds[i].key, cmds[i].x0, cmds[i].y0, cmds[i].x1, cmds[i].y1);
        }
        assertEquals(cmds.length, planner.size());
        planner.plan();
        verify(planner, cmds);
    }

    @Test
    void plannerIsReusable() {
        var planner = new UIBatchPlanner();
        var random = new Random(7);
        for (int round = 0; round < 50; round++) {
            int n = random.nextInt(300);
            var cmds = new Cmd[n];
            planner.reset(round % 2 == 0 ? n : 0);
            for (int i = 0; i < n; i++) {
                int x = random.nextInt(1000), y = random.nextInt(1000);
                cmds[i] = new Cmd(random.nextInt(4), x, y, x + 1 + random.nextInt(200), y + 1 + random.nextInt(200));
                planner.add(cmds[i].key, cmds[i].x0, cmds[i].y0, cmds[i].x1, cmds[i].y1);
            }
            planner.plan();
            verify(planner, cmds);
        }
    }
}
