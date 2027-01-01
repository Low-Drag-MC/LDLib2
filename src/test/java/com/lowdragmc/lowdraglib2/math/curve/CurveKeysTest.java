package com.lowdragmc.lowdraglib2.math.curve;

import com.lowdragmc.lowdraglib2.math.curve.CurveKeys.Tangent;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CurveKeysTest {
    private static List<ExplicitCubicBezierCurve2> random(Random random, int keys, boolean steps) {
        var segments = new ArrayList<ExplicitCubicBezierCurve2>();
        float x = random.nextFloat() * 0.2f, y = random.nextFloat();
        for (int i = 1; i < keys; i++) {
            float x1 = x + 0.03f + random.nextFloat() * 0.8f / keys, y1 = random.nextFloat();
            float span = x1 - x;
            segments.add(new ExplicitCubicBezierCurve2(new Vector2f(x, y), new Vector2f(x + span * (0.05f + 0.6f * random.nextFloat()), random.nextFloat()),
                    new Vector2f(x + span * (0.35f + 0.6f * random.nextFloat()), random.nextFloat()), new Vector2f(x1, y1)));
            x = x1;
            y = y1;
        }
        if (steps) CurveKeys.setTangent(segments, random.nextInt(keys - 1), Tangent.STEP);
        return segments;
    }

    private static float[] samples(List<ExplicitCubicBezierCurve2> segments) {
        var y = new float[301];
        for (int i = 0; i < y.length; i++) y[i] = CurveKeys.sample(segments, i / 300f * 1.2f - 0.1f);
        return y;
    }

    private static void assertJoined(List<ExplicitCubicBezierCurve2> segments) {
        for (int i = 1; i < segments.size(); i++) {
            assertEquals(segments.get(i - 1).p1, segments.get(i).p0);
            assertNotSame(segments.get(i - 1).p1, segments.get(i).p0);
            assertTrue(segments.get(i).p0.x() < segments.get(i).p1.x());
        }
    }

    @Test
    void aTangentBetweenKeysAtTheSameTimeCanBeDragged() {
        var at = new Vector2f(0.5f, 0.5f);
        var segments = new ArrayList<ExplicitCubicBezierCurve2>();
        for (int i = 0; i < 2; i++) {
            segments.add(new ExplicitCubicBezierCurve2(new Vector2f(at), new Vector2f(at), new Vector2f(at), new Vector2f(at)));
        }
        CurveKeys.move(segments, 1, 0.5f, 0.2f);
        assertDoesNotThrow(() -> CurveKeys.dragTangent(segments, 1, false, 0.7f, 0.3f, true));
        assertDoesNotThrow(() -> CurveKeys.dragTangent(segments, 1, true, 0.3f, 0.3f, true));
    }

    @Test
    void aKeyAddedOnTheCurveKeepsItsShape() {
        var random = new Random(1);
        for (int n = 0; n < 2000; n++) {
            var segments = random(random, 2 + random.nextInt(5), n % 3 == 0);
            var before = samples(segments);
            int keys = CurveKeys.count(segments);
            float x = random.nextFloat() * 1.2f - 0.1f;
            int at = CurveKeys.insert(segments, x);
            if (CurveKeys.count(segments) == keys) {
                assertEquals(x, CurveKeys.key(segments, at).x(), CurveKeys.GAP);
                continue;
            }
            assertEquals(keys + 1, CurveKeys.count(segments));
            assertEquals(x, CurveKeys.key(segments, at).x(), 1e-6f);
            assertJoined(segments);
            var after = samples(segments);
            for (int i = 0; i < before.length; i++) {
                float t = i / 300f * 1.2f - 0.1f;
                // where a step jumps, one side is as right as the other
                boolean jump = false;
                for (var segment : segments) jump |= segment.isStep() && (Math.abs(t - segment.p0.x()) < 0.005f || Math.abs(t - segment.p1.x()) < 0.005f);
                // as steep as it gets, a hair to the side is another value
                float steep = Math.abs(before[Math.max(i - 1, 0)] - before[Math.min(i + 1, 300)]);
                if (!jump) assertEquals(before[i], after[i], 2e-3f + 0.1f * steep, "at " + t);
            }
        }
    }

    @Test
    void automaticTangentsGoPastNoKey() {
        var random = new Random(2);
        for (int n = 0; n < 2000; n++) {
            var segments = random(random, 2 + random.nextInt(6), false);
            for (int i = 0; i < CurveKeys.count(segments); i++) CurveKeys.setTangent(segments, i, Tangent.AUTO);
            for (var segment : segments) {
                float low = Math.min(segment.p0.y(), segment.p1.y()), high = Math.max(segment.p0.y(), segment.p1.y()), last = segment.p0.y();
                for (int i = 0; i <= 50; i++) {
                    float y = segment.getY(i / 50f);
                    assertTrue(y >= low - 1e-4f && y <= high + 1e-4f);
                    assertTrue((y - last) * (segment.p1.y() - segment.p0.y()) >= -1e-4f, "goes back");
                    last = y;
                }
            }
            for (int i = 0; i < CurveKeys.count(segments); i++) assertEquals(Tangent.AUTO, CurveKeys.tangentOf(segments, i));
        }
    }

    @Test
    void automaticTangentsFollowAKeyThatMoves() {
        var segments = CurveKeys.through(0, 0, 0.3f, 0.2f, 0.6f, 0.8f, 1, 1);
        CurveKeys.move(segments, 2, 0.5f, 0);
        for (int i = 0; i < 4; i++) assertEquals(Tangent.AUTO, CurveKeys.tangentOf(segments, i));
        assertEquals(0, CurveKeys.slope(segments, 1, false), 1e-6f);
        assertJoined(segments);
    }

    @Test
    void tangentsAreToldApart() {
        for (var tangent : Tangent.values()) {
            var segments = CurveKeys.lines(0, 0, 0.4f, 0.9f, 1, 0.2f);
            if (tangent == Tangent.SMOOTH || tangent == Tangent.BROKEN) {
                CurveKeys.dragTangent(segments, 1, true, 0.3f, 0.2f, tangent == Tangent.SMOOTH);
            } else {
                CurveKeys.setTangent(segments, 1, tangent);
            }
            assertEquals(tangent, CurveKeys.tangentOf(segments, 1));
        }
        // chosen where the automatic ones are the same
        for (var tangent : new Tangent[]{Tangent.SMOOTH, Tangent.LINEAR}) {
            var straight = CurveKeys.lines(0, 0, 0.4f, 0.4f, 1, 1);
            CurveKeys.setTangent(straight, 1, Tangent.AUTO);
            assertEquals(Tangent.AUTO, CurveKeys.tangentOf(straight, 1));
            CurveKeys.setTangent(straight, 1, tangent);
            assertNotEquals(Tangent.AUTO, CurveKeys.tangentOf(straight, 1));
            assertEquals(0.7f, CurveKeys.sample(straight, 0.7f), 1e-4f);
            CurveKeys.move(straight, 2, 1, 0);
            assertEquals(1, CurveKeys.slope(straight, 1, true), 1e-3f);
        }
        var slope = CurveKeys.lines(0, 0, 0.4f, 0.2f, 1, 1);
        CurveKeys.setTangent(slope, 1, Tangent.FLAT);
        assertEquals(Tangent.FLAT, CurveKeys.tangentOf(slope, 1));
        CurveKeys.setTangent(slope, 1, Tangent.SMOOTH);
        assertEquals(CurveKeys.slope(slope, 1, true), CurveKeys.slope(slope, 1, false), 1e-6f);
    }

    @Test
    void movingKeepsOrderAndSlopes() {
        var random = new Random(3);
        for (int n = 0; n < 2000; n++) {
            var segments = random(random, 3 + random.nextInt(4), n % 4 == 0);
            int key = random.nextInt(CurveKeys.count(segments));
            var autos = CurveKeys.autos(segments);
            float in = CurveKeys.slope(segments, key, true), out = CurveKeys.slope(segments, key, false);
            CurveKeys.move(segments, key, random.nextFloat() * 3 - 1, random.nextFloat());
            assertJoined(segments);
            if (autos.get(key)) continue;
            assertEquals(in, CurveKeys.slope(segments, key, true), 0.02f * (1 + Math.abs(in)));
            assertEquals(out, CurveKeys.slope(segments, key, false), 0.02f * (1 + Math.abs(out)));
        }
    }

    @Test
    void removingLeavesAtLeastOneSegment() {
        var random = new Random(4);
        for (int n = 0; n < 500; n++) {
            var segments = random(random, 2 + random.nextInt(5), n % 2 == 0);
            while (CurveKeys.count(segments) > 2) {
                int key = random.nextInt(CurveKeys.count(segments));
                float first = CurveKeys.key(segments, 0).y();
                assertTrue(CurveKeys.remove(segments, key));
                if (key > 0) assertEquals(first, CurveKeys.key(segments, 0).y());
                assertJoined(segments);
            }
            assertFalse(CurveKeys.remove(segments, 0));
        }
    }

    @Test
    void anotherRangeKeepsTheValues() {
        var random = new Random(5);
        for (int n = 0; n < 500; n++) {
            var segments = random(random, 2 + random.nextInt(5), n % 2 == 0);
            var before = samples(segments);
            // turned upside down as well
            float lower = -1, upper = 2, newLower = n % 3 == 0 ? 4 : -3, newUpper = n % 3 == 0 ? -3 : 7;
            CurveKeys.fitRange(segments, lower, upper, newLower, newUpper);
            var after = samples(segments);
            for (int i = 0; i < before.length; i++) {
                assertEquals(lower + (upper - lower) * before[i], newLower + (newUpper - newLower) * after[i], 1e-3f);
            }
        }
    }

    @Test
    void mirroringTwiceChangesNothing() {
        var random = new Random(6);
        for (int n = 0; n < 200; n++) {
            var segments = random(random, 2 + random.nextInt(5), n % 2 == 0);
            var before = CurveKeys.copy(segments);
            CurveKeys.mirror(segments);
            float x = 0.1f + 0.8f * random.nextFloat();
            boolean step = segments.stream().anyMatch(ExplicitCubicBezierCurve2::isStep);
            if (!step) assertEquals(CurveKeys.sample(before, 1 - x), CurveKeys.sample(segments, x), 2e-3f);
            CurveKeys.mirror(segments);
            for (int i = 0; i < before.size(); i++) assertTrue(before.get(i).c0.equals(segments.get(i).c0, 1e-5f) && before.get(i).p1.equals(segments.get(i).p1, 1e-5f));
        }
    }

    @Test
    void presetsStayInTheirRange() {
        for (var preset : CurvePreset.values()) {
            var segments = preset.create();
            assertTrue(segments.size() <= 8, preset.name());
            assertEquals(0, CurveKeys.key(segments, 0).x());
            assertEquals(1, CurveKeys.key(segments, segments.size()).x());
            assertJoined(segments);
            var extent = CurveKeys.extent(segments);
            assertTrue(extent.x >= -1e-3f && extent.y <= 1 + 1e-3f, preset + " " + extent);
        }
    }
}
