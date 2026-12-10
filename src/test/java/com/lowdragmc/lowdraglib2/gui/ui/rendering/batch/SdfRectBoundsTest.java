package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks {@link SdfRectBounds} against a CPU replica of {@code sdf_rect_batched.fsh}: every pixel the shader gives
 * a non-zero colour must lie inside the bounds.
 */
class SdfRectBoundsTest {

    /** Local-to-window affine map: window = c + lx * u + ly * v. */
    private record Affine(float cx, float cy, float ux, float uy, float vx, float vy) {
        float x(float lx, float ly) {
            return cx + lx * ux + ly * vx;
        }

        float y(float lx, float ly) {
            return cy + lx * uy + ly * vy;
        }

        float[] toLocal(float wx, float wy) {
            float det = ux * vy - vx * uy;
            float dx = wx - cx, dy = wy - cy;
            return new float[]{(dx * vy - dy * vx) / det, (ux * dy - uy * dx) / det};
        }
    }

    private record Shape(float halfW, float halfH, float radius, float border, float margin) {
    }

    /** sdRRect with all four corner radii equal, the only case the bounds claim to cover. */
    private static float sdRRect(float px, float py, float hx, float hy, float r) {
        float qx = Math.abs(px) - (hx - r), qy = Math.abs(py) - (hy - r);
        float mx = Math.max(qx, 0), my = Math.max(qy, 0);
        return Math.min(Math.max(qx, qy), 0f) + (float) Math.sqrt(mx * mx + my * my) - r;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Math.min(1f, Math.max(0f, (x - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }

    private static float[] distances(Shape s, float px, float py) {
        float outer = sdRRect(px, py, s.halfW, s.halfH, s.radius);
        float ihx = Math.max(s.halfW - s.border, 0), ihy = Math.max(s.halfH - s.border, 0);
        float ir = Math.max(s.radius - s.border, 0);
        float inner = sdRRect(px, py, ihx, ihy, ir);
        return new float[]{outer, inner};
    }

    /** Whether the fragment at window pixel (x, y) writes anything, with fine derivatives over its 2x2 quad. */
    private static boolean touches(Affine m, Shape s, int x, int y) {
        int qx = x & ~1, qy = y & ~1;
        float[][] d = new float[4][];
        for (int i = 0; i < 4; i++) {
            float[] l = m.toLocal(qx + (i & 1) + 0.5f, qy + (i >> 1) + 0.5f);
            d[i] = distances(s, l[0], l[1]);
        }
        int self = (x - qx) + 2 * (y - qy);
        int row = (y - qy) * 2, column = x - qx;
        float[] aa = new float[2];
        for (int k = 0; k < 2; k++) {
            float ddx = d[row + 1][k] - d[row][k];
            float ddy = d[2 + column][k] - d[column][k];
            aa[k] = Math.max(Math.abs(ddx) + Math.abs(ddy), 1e-3f);
        }
        float dOuter = d[self][0], dInner = d[self][1];
        float covOuter = 1f - smoothstep(-0.5f * aa[0], 0.5f * aa[0], dOuter);
        float fillA = 1f - smoothstep(-0.5f * aa[1], 0.5f * aa[1], dInner);
        float borderA = Math.min(1f, Math.max(0f, covOuter - fillA));
        return fillA > 0 || borderA > 0;
    }

    private static boolean insideQuad(Affine m, Shape s, float wx, float wy) {
        float[] l = m.toLocal(wx, wy);
        float qx = s.halfW + s.margin, qy = s.halfH + s.margin;
        return Math.abs(l[0]) <= qx && Math.abs(l[1]) <= qy;
    }

    /** Runs the bounds and the replica and returns how many touched pixels the quad's margin had beyond the bounds. */
    private static int check(Affine m, Shape s) {
        float qx = s.halfW + s.margin, qy = s.halfH + s.margin;
        float[] local = {-qx, qy, qx, qy, qx, -qy, -qx, -qy};
        float[] window = new float[8];
        for (int k = 0; k < 4; k++) {
            window[2 * k] = m.x(local[2 * k], local[2 * k + 1]);
            window[2 * k + 1] = m.y(local[2 * k], local[2 * k + 1]);
        }
        float[] out = new float[4];
        assertTrue(SdfRectBounds.quad(window, local, s.halfW, s.halfH, out), "an affine quad must be accepted");
        int bx0 = (int) Math.floor(out[0]), by0 = (int) Math.floor(out[1]);
        int bx1 = (int) Math.ceil(out[2]), by1 = (int) Math.ceil(out[3]);
        // the reach alone, without the slack, must already hold every drawn pixel centre
        float tolerance = 1e-3f;
        float cx0 = out[0] + SdfRectBounds.SLACK - tolerance, cy0 = out[1] + SdfRectBounds.SLACK - tolerance;
        float cx1 = out[2] - SdfRectBounds.SLACK + tolerance, cy1 = out[3] - SdfRectBounds.SLACK + tolerance;

        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int k = 0; k < 4; k++) {
            minX = Math.min(minX, window[2 * k]);
            maxX = Math.max(maxX, window[2 * k]);
            minY = Math.min(minY, window[2 * k + 1]);
            maxY = Math.max(maxY, window[2 * k + 1]);
        }
        int excluded = 0;
        for (int y = (int) Math.floor(minY) - 1; y <= (int) Math.ceil(maxY); y++) {
            for (int x = (int) Math.floor(minX) - 1; x <= (int) Math.ceil(maxX); x++) {
                if (!insideQuad(m, s, x + 0.5f, y + 0.5f)) continue;
                boolean inBounds = x >= bx0 && x < bx1 && y >= by0 && y < by1;
                if (touches(m, s, x, y)) {
                    float px = x + 0.5f, py = y + 0.5f;
                    assertTrue(px >= cx0 && px <= cx1 && py >= cy0 && py <= cy1,
                            () -> "pixel centre (%s,%s) is drawn but outside [%s,%s]x[%s,%s] for %s %s"
                                    .formatted(px, py, cx0, cx1, cy0, cy1, m, s));
                    assertTrue(inBounds);
                } else if (!inBounds) {
                    excluded++;
                }
            }
        }
        return excluded;
    }

    @Test
    void axisAlignedAtHighGuiScaleDropsMostOfTheMargin() {
        // gui scale 4: one local unit is four pixels, and the quad's margin is one local unit
        var m = new Affine(200.25f, 120.75f, 4, 0, 0, -4);
        int excluded = check(m, new Shape(30, 8, 3, 1, 1));
        assertTrue(excluded > 0, "the margin should mostly fall outside the bounds");

        float[] out = new float[4];
        float[] local = {-31, 9, 31, 9, 31, -9, -31, -9};
        float[] window = new float[8];
        for (int k = 0; k < 4; k++) {
            window[2 * k] = m.x(local[2 * k], local[2 * k + 1]);
            window[2 * k + 1] = m.y(local[2 * k], local[2 * k + 1]);
        }
        assertTrue(SdfRectBounds.quad(window, local, 30, 8, out));
        // the shape spans 200.25 +- 120 pixels; the bound adds the AA reach (one pixel here) and the slack, which is
        // well short of the four-pixel margin
        assertTrue(out[0] >= 200.25f - 120 - 1.51f && out[2] <= 200.25f + 120 + 1.51f, java.util.Arrays.toString(out));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8})
    void randomTransformsNeverLoseADrawnPixel(int seed) {
        var random = new Random(seed);
        for (int round = 0; round < 60; round++) {
            float scale = 0.5f + random.nextFloat() * 5.5f;
            float aspect = random.nextInt(3) == 0 ? 0.4f + random.nextFloat() * 2f : 1f;
            double angle = random.nextInt(3) == 0 ? 0 : random.nextDouble() * Math.PI * 2;
            float skew = random.nextInt(4) == 0 ? (random.nextFloat() - 0.5f) : 0f;
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            float ux = cos * scale, uy = sin * scale;
            float vx = (-sin + skew * cos) * scale * aspect, vy = (cos + skew * sin) * scale * aspect;
            if (random.nextBoolean()) {
                vx = -vx;
                vy = -vy;
            }
            var m = new Affine(100 + random.nextFloat() * 10, 100 + random.nextFloat() * 10, ux, uy, vx, vy);
            float halfW = random.nextInt(8) == 0 ? 0 : random.nextFloat() * 14;
            float halfH = random.nextInt(8) == 0 ? 0 : random.nextFloat() * 14;
            float radius = random.nextInt(4) == 0 ? 0 : random.nextFloat() * 12;
            float border = random.nextInt(3) == 0 ? 0 : random.nextFloat() * 5;
            check(m, new Shape(halfW, halfH, radius, border, 1f));
        }
    }

    @Test
    void rejectsQuadsThatAreNotParallelograms() {
        float[] local = {-5, 5, 5, 5, 5, -5, -5, -5};
        float[] window = {0, 10, 10, 10, 13, 0, 0, 0};
        assertFalse(SdfRectBounds.quad(window, local, 4, 4, new float[4]));
    }

    @Test
    void rejectsDegenerateQuads() {
        float[] local = {-5, 5, 5, 5, 5, -5, -5, -5};
        float[] window = {0, 0, 10, 0, 10, 0, 0, 0};
        assertFalse(SdfRectBounds.quad(window, local, 4, 4, new float[4]));
    }
}
