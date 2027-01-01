package com.lowdragmc.lowdraglib2.math.curve;

import com.lowdragmc.lowdraglib2.math.curve.CurveKeys.Tangent;
import org.joml.Vector2f;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** Shapes to start from, within 0 to 1 both ways and of no more than eight segments. */
public enum CurvePreset {
    CONSTANT(() -> CurveKeys.lines(0, 1, 1, 1)),
    LINEAR_UP(() -> CurveKeys.lines(0, 0, 1, 1)),
    LINEAR_DOWN(() -> CurveKeys.lines(0, 1, 1, 0)),
    EASE_IN(() -> ease(0, 1 / 3f)),
    EASE_OUT(() -> ease(2 / 3f, 1)),
    EASE_IN_OUT(() -> flat(CurveKeys.lines(0, 0, 1, 1), 0, 1)),
    EASE_DOWN(() -> flat(CurveKeys.lines(0, 1, 1, 0), 0, 1)),
    BUMP(() -> flat(CurveKeys.lines(0, 0, 0.5f, 1, 1, 0), 0, 1, 2)),
    BURST(() -> flat(CurveKeys.through(0, 0, 0.12f, 1, 0.45f, 0.3f, 1, 0), 3)),
    PLATEAU(() -> flat(CurveKeys.lines(0, 0, 0.15f, 1, 0.75f, 1, 1, 0), 0, 1, 2, 3)),
    BOUNCE(CurvePreset::bounce),
    WAVE(() -> flat(CurveKeys.lines(0, 0.5f, 0.125f, 1, 0.375f, 0, 0.625f, 1, 0.875f, 0, 1, 0.5f), 1, 2, 3, 4)),
    SPIKES(() -> CurveKeys.lines(0, 0, 0.1f, 1, 0.2f, 0, 0.45f, 0.7f, 0.55f, 0, 0.75f, 1, 0.85f, 0, 1, 0.4f)),
    SAW(() -> CurveKeys.lines(0, 0, 0.249f, 1, 0.25f, 0, 0.499f, 1, 0.5f, 0, 0.749f, 1, 0.75f, 0, 1, 1)),
    STAIRS(CurvePreset::stairs);

    private final Supplier<List<ExplicitCubicBezierCurve2>> shape;

    CurvePreset(Supplier<List<ExplicitCubicBezierCurve2>> shape) {
        this.shape = shape;
    }

    public List<ExplicitCubicBezierCurve2> create() {
        return shape.get();
    }

    public String langKey() {
        return "ldlib.gui.curve.preset." + name().toLowerCase(Locale.ROOT);
    }

    private static List<ExplicitCubicBezierCurve2> flat(List<ExplicitCubicBezierCurve2> segments, int... keys) {
        for (int key : keys) CurveKeys.setTangent(segments, key, Tangent.FLAT);
        return segments;
    }

    private static List<ExplicitCubicBezierCurve2> ease(float y0, float y1) {
        var segments = CurveKeys.lines(0, 0, 1, 1);
        var segment = segments.getFirst();
        segment.c0 = new Vector2f(segment.c0.x(), y0);
        segment.c1 = new Vector2f(segment.c1.x(), y1);
        return segments;
    }

    /** What falls lands three times, a little lower each. */
    private static List<ExplicitCubicBezierCurve2> bounce() {
        var segments = CurveKeys.lines(0, 1, 0.34f, 0, 0.52f, 0.5f, 0.7f, 0, 0.8f, 0.2f, 0.9f, 0, 1, 0);
        return flat(segments, 0, 2, 4, 6);
    }

    private static List<ExplicitCubicBezierCurve2> stairs() {
        var segments = CurveKeys.lines(0, 0, 0.2f, 0.25f, 0.4f, 0.5f, 0.6f, 0.75f, 0.8f, 1, 1, 1);
        for (int i = 0; i < 4; i++) CurveKeys.setTangent(segments, i, Tangent.STEP);
        return segments;
    }
}
