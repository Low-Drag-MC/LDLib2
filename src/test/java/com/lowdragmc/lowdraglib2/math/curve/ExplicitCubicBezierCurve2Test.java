package com.lowdragmc.lowdraglib2.math.curve;

import com.lowdragmc.lowdraglib2.math.Interpolations;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExplicitCubicBezierCurve2Test {

    @Test
    void thirdPointHandlesMatchLegacyYOnlyCubic() {
        var curve = new ExplicitCubicBezierCurve2(
                new Vector2f(10f, 0.2f),
                new Vector2f(10f + 40f / 3f, 0.9f),
                new Vector2f(10f + 80f / 3f, 0.1f),
                new Vector2f(50f, 0.8f)
        );
        assertFalse(curve.isStep());
        for (int i = 0; i <= 20; i++) {
            float t = i / 20f;
            var pt = curve.getPoint(t);
            assertEquals(10f + t * 40f, pt.x, 1e-4f);
            assertEquals((float) Interpolations.CubicBezier(t, 0.2, 0.9, 0.1, 0.8), pt.y, 1e-5f);
        }
    }

    @Test
    void horizontalHandlesAffectCurveShapeAccurately() {
        // Steep start (c0.x = 0, c0.y = 1) vs flat start (c0.x = 1, c0.y = 0)
        var fastRise = new ExplicitCubicBezierCurve2(
                new Vector2f(0f, 0f),
                new Vector2f(0.05f, 1f),
                new Vector2f(0.2f, 1f),
                new Vector2f(1f, 1f)
        );
        var slowRise = new ExplicitCubicBezierCurve2(
                new Vector2f(0f, 0f),
                new Vector2f(0.8f, 0f),
                new Vector2f(0.95f, 0f),
                new Vector2f(1f, 1f)
        );
        assertTrue(fastRise.getPoint(0.25f).y > 0.8f, "fast rise should be near 1 at x=0.25");
        assertTrue(slowRise.getPoint(0.75f).y < 0.2f, "slow rise should still be near 0 at x=0.75");

        // Verify parametric consistency: for every parameter u, getPoint((B_x(u)-p0.x)/dx).y == B_y(u)
        var asymmetric = new ExplicitCubicBezierCurve2(
                new Vector2f(2f, 0.1f),
                new Vector2f(2.4f, 0.95f),
                new Vector2f(5.8f, 0.05f),
                new Vector2f(6f, 0.9f)
        );
        for (int i = 1; i < 20; i++) {
            double u = i / 20.0;
            double bx = Interpolations.CubicBezier(u, 2.0, 2.4, 5.8, 6.0);
            double by = Interpolations.CubicBezier(u, 0.1, 0.95, 0.05, 0.9);
            float t = (float) ((bx - 2.0) / 4.0);
            var pt = asymmetric.getPoint(t);
            assertEquals((float) bx, pt.x, 1e-4f);
            assertEquals((float) by, pt.y, 1e-4f);
        }
    }

    @Test
    void zeroWeightHandlesAreSmoothNotStep() {
        var curve = new ExplicitCubicBezierCurve2(
                new Vector2f(0f, 0f),
                new Vector2f(0f, 0f),
                new Vector2f(1f, 1f),
                new Vector2f(1f, 1f)
        );
        assertFalse(curve.isStep());
        assertEquals(0.5f, curve.getPoint(0.5f).y, 1e-4f);
        // Should smoothly transition, not jump to 0 or 1
        float y25 = curve.getPoint(0.25f).y;
        assertTrue(y25 > 0.1f && y25 < 0.4f, "expected smooth value at t=0.25, got " + y25);
    }

    @Test
    void stepMarkersHoldExpectedEndpointAndPlotCrispStep() {
        var holdLeft = new ExplicitCubicBezierCurve2(
                new Vector2f(0f, 0.2f),
                new Vector2f(0f, 0.8f),
                new Vector2f(0.8f, 0.9f),
                new Vector2f(1f, 0.9f)
        );
        assertTrue(holdLeft.isStep());
        assertEquals(0.2f, holdLeft.getPoint(0.5f).y, 1e-5f);
        var pts = holdLeft.getPoints(10);
        assertEquals(3, pts.size());
        assertEquals(new Vector2f(0f, 0.2f), pts.get(0));
        assertEquals(new Vector2f(1f, 0.2f), pts.get(1));
        assertEquals(new Vector2f(1f, 0.9f), pts.get(2));

        var holdRight = new ExplicitCubicBezierCurve2(
                new Vector2f(0f, 0.8f),
                new Vector2f(0f, 0.2f),
                new Vector2f(0.8f, 0.3f),
                new Vector2f(1f, 0.3f)
        );
        assertTrue(holdRight.isStep());
        assertEquals(0.3f, holdRight.getPoint(0.5f).y, 1e-5f);
        // Returned point list stays mutable like Curve.getPoints
        pts.add(new Vector2f(2f, 0.9f));
        assertEquals(4, pts.size());
    }

    @Test
    void handlesCrossedHandlesZeroWidthAndNonFiniteT() {
        // Crossed handles (left > right) still keep B_x(u) monotonic and converge accurately
        var crossed = new ExplicitCubicBezierCurve2(
                new Vector2f(0f, 0f),
                new Vector2f(0.95f, 0.1f),
                new Vector2f(0.05f, 0.9f),
                new Vector2f(1f, 1f)
        );
        for (int i = 1; i < 10; i++) {
            double u = i / 10.0;
            double bx = Interpolations.CubicBezier(u, 0.0, 0.95, 0.05, 1.0);
            double by = Interpolations.CubicBezier(u, 0.0, 0.1, 0.9, 1.0);
            assertEquals((float) by, crossed.getPoint((float) bx).y, 1e-4f);
        }

        // Non-finite / out-of-range t clamps safely without NaN
        assertEquals(new Vector2f(0f, 0f), crossed.getPoint(Float.NaN));
        assertEquals(new Vector2f(0f, 0f), crossed.getPoint(Float.NEGATIVE_INFINITY));
        assertEquals(new Vector2f(1f, 1f), crossed.getPoint(Float.POSITIVE_INFINITY));

        // Zero-width segment returns p1 without dividing by zero
        var zeroWidth = new ExplicitCubicBezierCurve2(
                new Vector2f(5f, 2f), new Vector2f(5f, 2f), new Vector2f(5f, 2f), new Vector2f(5f, 2f));
        assertEquals(new Vector2f(5f, 2f), zeroWidth.getPoint(0.5f));
    }
}
