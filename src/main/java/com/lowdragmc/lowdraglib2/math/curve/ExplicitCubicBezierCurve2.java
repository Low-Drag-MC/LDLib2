package com.lowdragmc.lowdraglib2.math.curve;

import com.lowdragmc.lowdraglib2.math.Interpolations;
import lombok.EqualsAndHashCode;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import org.joml.Vector2f;
import org.joml.Vector2fc;

import java.util.ArrayList;
import java.util.List;

@EqualsAndHashCode(callSuper = false)
public class ExplicitCubicBezierCurve2 extends Curve<Vector2f> implements ValueIOSerializable {
    public Vector2fc p0, c0, c1, p1;

    public ExplicitCubicBezierCurve2(Vector2fc start, Vector2fc control1, Vector2fc control2, Vector2fc end) {
        this.p0 = start;
        this.c0 = control1;
        this.c1 = control2;
        this.p1 = end;
    }

    public ExplicitCubicBezierCurve2(ValueInput input) {
        deserialize(input);
    }

    private enum StepHold {
        NONE,
        LEFT,
        RIGHT
    }

    private StepHold stepHold() {
        // Collapsed X with a distinct Y marks a step; equal XY is a zero-weight smooth handle.
        if (c0.x() == p0.x() && c0.y() != p0.y()) {
            return c0.y() > p0.y() ? StepHold.LEFT : StepHold.RIGHT;
        }
        if (c1.x() == p1.x() && c1.y() != p1.y()) {
            return c1.y() > p1.y() ? StepHold.RIGHT : StepHold.LEFT;
        }
        return StepHold.NONE;
    }

    public boolean isStep() {
        return stepHold() != StepHold.NONE;
    }

    @Override
    public Vector2f getPoint(float t) {
        var step = stepHold();
        if (step != StepHold.NONE) {
            return new Vector2f(p0.x() + t * (p1.x() - p0.x()), step == StepHold.LEFT ? p0.y() : p1.y());
        }
        if (Float.isNaN(t) || t <= 0f) {
            return new Vector2f(p0);
        }
        if (t >= 1f) {
            return new Vector2f(p1);
        }
        float dx = p1.x() - p0.x();
        if (dx <= 0f) {
            return new Vector2f(p1);
        }
        return new Vector2f(p0.x() + t * dx, getY(t));
    }

    /** {@code getPoint(t).y}, bit for bit, without allocating. */
    public float getY(float t) {
        var p0 = this.p0;
        var c0 = this.c0;
        var c1 = this.c1;
        var p1 = this.p1;
        if (c0.x() == p0.x() && c0.y() != p0.y()) {
            return c0.y() > p0.y() ? p0.y() : p1.y();
        }
        if (c1.x() == p1.x() && c1.y() != p1.y()) {
            return c1.y() > p1.y() ? p1.y() : p0.y();
        }
        if (Float.isNaN(t) || t <= 0f) {
            return p0.y();
        }
        if (t >= 1f) {
            return p1.y();
        }
        float dx = p1.x() - p0.x();
        if (dx <= 0f) {
            return p1.y();
        }
        double left = Math.clamp((double) (c0.x() - p0.x()) / dx, 0.0, 1.0);
        double right = Math.clamp((double) (c1.x() - p0.x()) / dx, 0.0, 1.0);
        double u = Math.abs(left - 1.0 / 3.0) <= 1e-6 && Math.abs(right - 2.0 / 3.0) <= 1e-6
                ? t
                : solveParameterForX(left, right, t);
        return (float) Interpolations.CubicBezier(u, p0.y(), c0.y(), c1.y(), p1.y());
    }

    @Override
    public List<Vector2f> getPoints(int size) {
        if (size < 2) throw new IllegalArgumentException("size should be greater than 2.");
        var step = stepHold();
        if (step != StepHold.NONE) {
            var jump = step == StepHold.LEFT ? new Vector2f(p1.x(), p0.y()) : new Vector2f(p0.x(), p1.y());
            var points = new ArrayList<Vector2f>(3);
            points.add(new Vector2f(p0));
            points.add(jump);
            points.add(new Vector2f(p1));
            return points;
        }
        float minX = Math.min(p0.x(), p1.x());
        float maxX = Math.max(p0.x(), p1.x());
        double c0x = Math.clamp(c0.x(), minX, maxX);
        double c1x = Math.clamp(c1.x(), minX, maxX);
        List<Vector2f> points = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            double u = (double) i / (size - 1);
            points.add(new Vector2f(
                    (float) Interpolations.CubicBezier(u, p0.x(), c0x, c1x, p1.x()),
                    (float) Interpolations.CubicBezier(u, p0.y(), c0.y(), c1.y(), p1.y())
            ));
        }
        return points;
    }

    private static double solveParameterForX(double left, double right, double target) {
        double lo = 0.0;
        double hi = 1.0;
        double u = target;
        double eps = Math.max(1e-7, 4.0 * Math.ulp(target));
        for (int i = 0; i < 40; i++) {
            // CubicBezier(u, 0, left, right, 1) term by term: u stays in [0, 1], so the first term is exactly +0
            double inv = 1.0 - u;
            double uu = u * u;
            double error = 3 * inv * inv * u * left + 3 * inv * u * u * right + uu * u - target;
            if (Math.abs(error) <= eps) {
                return u;
            }
            if (error < 0.0) {
                lo = u;
            } else {
                hi = u;
            }
            double slope = 3.0 * (inv * inv * left + 2.0 * inv * u * (right - left) + uu * (1.0 - right));
            double next = slope > 1e-12 ? u - error / slope : Double.NaN;
            u = (next > lo && next < hi) ? next : 0.5 * (lo + hi);
        }
        return u;
    }

    @Override
    public void serialize(ValueOutput output) {
        output.store("p0", net.minecraft.util.ExtraCodecs.VECTOR2F, p0);
        output.store("c0", net.minecraft.util.ExtraCodecs.VECTOR2F, c0);
        output.store("c1", net.minecraft.util.ExtraCodecs.VECTOR2F, c1);
        output.store("p1", net.minecraft.util.ExtraCodecs.VECTOR2F, p1);
    }

    @Override
    public void deserialize(ValueInput input) {
        p0 = input.read("p0", net.minecraft.util.ExtraCodecs.VECTOR2F).orElseGet(Vector2f::new);
        c0 = input.read("c0", net.minecraft.util.ExtraCodecs.VECTOR2F).orElseGet(Vector2f::new);
        c1 = input.read("c1", net.minecraft.util.ExtraCodecs.VECTOR2F).orElseGet(Vector2f::new);
        p1 = input.read("p1", net.minecraft.util.ExtraCodecs.VECTOR2F).orElseGet(Vector2f::new);
    }

    public ExplicitCubicBezierCurve2 copy() {
        return new ExplicitCubicBezierCurve2(new Vector2f(p0), new Vector2f(c0), new Vector2f(c1), new Vector2f(p1));
    }
}
