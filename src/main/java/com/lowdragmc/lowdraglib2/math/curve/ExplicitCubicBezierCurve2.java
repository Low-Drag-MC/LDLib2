package com.lowdragmc.lowdraglib2.math.curve;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.math.Interpolations;
import lombok.EqualsAndHashCode;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.joml.Vector2f;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

@EqualsAndHashCode(callSuper = false)
public class ExplicitCubicBezierCurve2 extends Curve<Vector2f> implements INBTSerializable<ListTag> {
    public Vector2f p0, c0, c1, p1;

    public ExplicitCubicBezierCurve2(Vector2f start, Vector2f control1, Vector2f control2, Vector2f end) {
        this.p0 = start;
        this.c0 = control1;
        this.c1 = control2;
        this.p1 = end;
    }

    public ExplicitCubicBezierCurve2(HolderLookup.Provider provider, ListTag list) {
        deserializeNBT(provider, list);
    }

    public ExplicitCubicBezierCurve2(ListTag list) {
        deserializeNBT(Platform.getFrozenRegistry(), list);
    }

    private enum StepHold {
        NONE,
        LEFT,
        RIGHT
    }

    private StepHold stepHold() {
        // Collapsed X with a distinct Y marks a step; equal XY is a zero-weight smooth handle.
        if (c0.x == p0.x && c0.y != p0.y) {
            return c0.y > p0.y ? StepHold.LEFT : StepHold.RIGHT;
        }
        if (c1.x == p1.x && c1.y != p1.y) {
            return c1.y > p1.y ? StepHold.RIGHT : StepHold.LEFT;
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
            return new Vector2f(p0.x + t * (p1.x - p0.x), step == StepHold.LEFT ? p0.y : p1.y);
        }
        if (Float.isNaN(t) || t <= 0f) {
            return new Vector2f(p0);
        }
        if (t >= 1f) {
            return new Vector2f(p1);
        }
        float dx = p1.x - p0.x;
        if (dx <= 0f) {
            return new Vector2f(p1);
        }
        return new Vector2f(p0.x + t * dx, getY(t));
    }

    /** {@code getPoint(t).y}, bit for bit, without allocating. */
    public float getY(float t) {
        var p0 = this.p0;
        var c0 = this.c0;
        var c1 = this.c1;
        var p1 = this.p1;
        if (c0.x == p0.x && c0.y != p0.y) {
            return c0.y > p0.y ? p0.y : p1.y;
        }
        if (c1.x == p1.x && c1.y != p1.y) {
            return c1.y > p1.y ? p1.y : p0.y;
        }
        if (Float.isNaN(t) || t <= 0f) {
            return p0.y;
        }
        if (t >= 1f) {
            return p1.y;
        }
        float dx = p1.x - p0.x;
        if (dx <= 0f) {
            return p1.y;
        }
        double left = Math.clamp((double) (c0.x - p0.x) / dx, 0.0, 1.0);
        double right = Math.clamp((double) (c1.x - p0.x) / dx, 0.0, 1.0);
        double u = Math.abs(left - 1.0 / 3.0) <= 1e-6 && Math.abs(right - 2.0 / 3.0) <= 1e-6
                ? t
                : solveParameterForX(left, right, t);
        return (float) Interpolations.CubicBezier(u, p0.y, c0.y, c1.y, p1.y);
    }

    @Override
    public List<Vector2f> getPoints(int size) {
        if (size < 2) throw new IllegalArgumentException("size should be greater than 2.");
        var step = stepHold();
        if (step != StepHold.NONE) {
            var jump = step == StepHold.LEFT ? new Vector2f(p1.x, p0.y) : new Vector2f(p0.x, p1.y);
            var points = new ArrayList<Vector2f>(3);
            points.add(new Vector2f(p0));
            points.add(jump);
            points.add(new Vector2f(p1));
            return points;
        }
        float minX = Math.min(p0.x, p1.x);
        float maxX = Math.max(p0.x, p1.x);
        double c0x = Math.clamp(c0.x, minX, maxX);
        double c1x = Math.clamp(c1.x, minX, maxX);
        List<Vector2f> points = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            double u = (double) i / (size - 1);
            points.add(new Vector2f(
                    (float) Interpolations.CubicBezier(u, p0.x, c0x, c1x, p1.x),
                    (float) Interpolations.CubicBezier(u, p0.y, c0.y, c1.y, p1.y)
            ));
        }
        return points;
    }

    /**
     * Cuts the curve in two without changing its shape: this one becomes the part before.
     *
     * @param t where, from 0 to 1 of the way in x
     * @return the part after
     */
    public ExplicitCubicBezierCurve2 split(float t) {
        var step = stepHold();
        float x = p0.x + t * (p1.x - p0.x);
        if (step != StepHold.NONE) {
            float y = step == StepHold.LEFT ? p0.y : p1.y;
            var right = new ExplicitCubicBezierCurve2(new Vector2f(x, y), new Vector2f(c0).sub(p0).add(x, y), new Vector2f(c1), new Vector2f(p1));
            if (step == StepHold.LEFT) {
                right.c0.set(x, y + 1);
                set(p0.x, y, x, y);
            } else {
                right.set(x, y, p1.x, y);
                p1 = new Vector2f(x, y);
                c0 = new Vector2f(p0.x + (x - p0.x) / 3, p0.y);
                c1 = new Vector2f(x, y + 1);
            }
            return right;
        }
        double span = p1.x - p0.x;
        double left = Math.clamp((c0.x - p0.x) / span, 0.0, 1.0), right = Math.clamp((c1.x - p0.x) / span, 0.0, 1.0);
        float u = (float) solveParameterForX(left, right, t);
        var a = new Vector2f((float) (p0.x + left * span), c0.y);
        var b = new Vector2f((float) (p0.x + right * span), c1.y);
        var middle = new Vector2f(a).lerp(b, u);
        var a1 = new Vector2f(p0).lerp(a, u);
        var b1 = new Vector2f(b).lerp(p1, u);
        var a2 = new Vector2f(a1).lerp(middle, u);
        var b2 = new Vector2f(middle).lerp(b1, u);
        var at = new Vector2f(a2).lerp(b2, u);
        at.x = x;
        var after = new ExplicitCubicBezierCurve2(new Vector2f(at), b2, b1, new Vector2f(p1));
        c0 = a1;
        c1 = a2;
        p1 = at;
        return after;
    }

    /** Makes a straight line of it. */
    private void set(float x0, float y0, float x1, float y1) {
        p0 = new Vector2f(x0, y0);
        c0 = new Vector2f(x0 + (x1 - x0) / 3, y0 + (y1 - y0) / 3);
        c1 = new Vector2f(x1 - (x1 - x0) / 3, y1 - (y1 - y0) / 3);
        p1 = new Vector2f(x1, y1);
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
    public ListTag serializeNBT(@Nonnull HolderLookup.Provider provider) {
        var list = new ListTag();
        list.add(FloatTag.valueOf(p0.x));
        list.add(FloatTag.valueOf(p0.y));

        list.add(FloatTag.valueOf(c0.x));
        list.add(FloatTag.valueOf(c0.y));

        list.add(FloatTag.valueOf(c1.x));
        list.add(FloatTag.valueOf(c1.y));

        list.add(FloatTag.valueOf(p1.x));
        list.add(FloatTag.valueOf(p1.y));
        return list;
    }

    @Override
    public void deserializeNBT(@Nonnull HolderLookup.Provider provider, ListTag list) {
        p0 = new Vector2f(list.getFloat(0), list.getFloat(1));
        c0 = new Vector2f(list.getFloat(2), list.getFloat(3));
        c1 = new Vector2f(list.getFloat(4), list.getFloat(5));
        p1 = new Vector2f(list.getFloat(6), list.getFloat(7));
    }

    public ExplicitCubicBezierCurve2 copy() {
        return new ExplicitCubicBezierCurve2(new Vector2f(p0), new Vector2f(c0), new Vector2f(c1), new Vector2f(p1));
    }
}
