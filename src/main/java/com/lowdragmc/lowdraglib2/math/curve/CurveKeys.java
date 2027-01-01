package com.lowdragmc.lowdraglib2.math.curve;

import org.joml.Vector2f;
import org.joml.Vector2fc;

import java.util.ArrayList;
import java.util.List;

/**
 * Edits a curve made of explicit bezier segments as what an artist sees of it: keys with a tangent on either side.
 * All of it works on the list itself, which stays ordered by time and never gets shorter than one segment.
 *
 * <p>A tangent is kept as its slope and how far it reaches into the segment, so that moving a key changes neither. What
 * kind it is ({@link Tangent}) is not stored anywhere but read off the shape.
 */
public final class CurveKeys {
    /** The least time between two keys. */
    public static final float GAP = 0.001f;
    private static final float THIRD = 1 / 3f;
    /** How far a tangent reaches that is as the automatic one would be, but was chosen to be so and stays that way. */
    private static final float CHOSEN = 0.34f;
    private static final float SAME = 2e-3f;

    public enum Tangent {
        /** Follows the neighbours and never goes past them. */
        AUTO,
        /** One straight line on both sides, turned by hand. */
        SMOOTH,
        FLAT,
        /** Straight to the neighbours. */
        LINEAR,
        /** Each side by itself. */
        BROKEN,
        /** Holds the value until the next key. */
        STEP
    }

    private CurveKeys() {
    }

    public static int count(List<ExplicitCubicBezierCurve2> segments) {
        return segments.isEmpty() ? 0 : segments.size() + 1;
    }

    public static Vector2fc key(List<ExplicitCubicBezierCurve2> segments, int index) {
        return index == 0 ? segments.getFirst().p0 : segments.get(index - 1).p1;
    }

    /** The value at a time, the first and last one going on beyond the keys. */
    public static float sample(List<ExplicitCubicBezierCurve2> segments, float x) {
        if (segments.isEmpty()) return 0;
        if (x < segments.getFirst().p0.x()) return segments.getFirst().p0.y();
        for (var segment : segments) {
            if (x > segment.p1.x()) continue;
            float span = segment.p1.x() - segment.p0.x();
            return span <= 0 ? segment.p1.y() : segment.getY((x - segment.p0.x()) / span);
        }
        return segments.getLast().p1.y();
    }

    /** The lowest and highest value, as x and y. */
    public static Vector2f extent(List<ExplicitCubicBezierCurve2> segments) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (var segment : segments) {
            for (int i = 0; i <= 32; i++) {
                float y = i == 0 ? segment.p0.y() : i == 32 ? segment.p1.y() : segment.getY(i / 32f);
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        return low > high ? new Vector2f(0, 1) : new Vector2f(low, high);
    }

    /**
     * Adds a key on the curve, which keeps its shape.
     *
     * @return the index of the new key, or of the one that is there already
     */
    public static int insert(List<ExplicitCubicBezierCurve2> segments, float x) {
        for (int i = 0; i < count(segments); i++) {
            if (Math.abs(key(segments, i).x() - x) < GAP) return i;
        }
        float y = sample(segments, x);
        if (x < segments.getFirst().p0.x()) {
            segments.addFirst(line(x, y, segments.getFirst().p0.x(), y));
            return 0;
        }
        if (x > segments.getLast().p1.x()) {
            segments.add(line(segments.getLast().p1.x(), y, x, y));
            return segments.size();
        }
        int at = 0;
        while (segments.get(at).p1.x() < x) at++;
        var left = segments.get(at);
        segments.add(at + 1, left.split((x - left.p0.x()) / (left.p1.x() - left.p0.x())));
        return at + 1;
    }

    public static boolean canRemove(List<ExplicitCubicBezierCurve2> segments, int index) {
        return index >= 0 && index < count(segments) && segments.size() > 1;
    }

    public static boolean remove(List<ExplicitCubicBezierCurve2> segments, int index) {
        if (!canRemove(segments, index)) return false;
        var autos = autos(segments);
        if (index == 0) {
            segments.removeFirst();
        } else if (index == segments.size()) {
            segments.removeLast();
        } else {
            var left = segments.get(index - 1);
            var right = segments.remove(index);
            if (left.isStep()) {
                left.c1 = new Vector2f(left.c1).sub(left.p1).add(right.p1);
            } else {
                left.c1 = right.c1;
            }
            left.p1 = right.p1;
        }
        autos.remove(index);
        applyAutos(segments, autos);
        return true;
    }

    /**
     * Moves a key, as far as its neighbours let it. Slopes stay, and automatic tangents follow.
     *
     * @return where it went
     */
    public static Vector2fc move(List<ExplicitCubicBezierCurve2> segments, int index, float x, float y) {
        var autos = autos(segments);
        float low = index > 0 ? key(segments, index - 1).x() + GAP : Float.NEGATIVE_INFINITY;
        float high = index < segments.size() ? key(segments, index + 1).x() - GAP : Float.POSITIVE_INFINITY;
        // closer than two gaps: the lower bound wins
        place(segments, index, Math.max(low, Math.min(high, x)), y);
        applyAutos(segments, autos);
        return key(segments, index);
    }

    /** Puts a key somewhere without a look at its neighbours. */
    public static void place(List<ExplicitCubicBezierCurve2> segments, int index, float x, float y) {
        if (index > 0) {
            var segment = segments.get(index - 1);
            stretch(segment, segment.p0.x(), segment.p0.y(), x, y);
        }
        if (index < segments.size()) {
            var segment = segments.get(index);
            stretch(segment, x, y, segment.p1.x(), segment.p1.y());
        }
    }

    /** Moves the ends; the tangents keep their slope and what part of the span they take. */
    private static void stretch(ExplicitCubicBezierCurve2 segment, float x0, float y0, float x1, float y1) {
        float from = segment.p1.x() - segment.p0.x(), to = x1 - x0;
        float scale = segment.isStep() || from <= 0 || to <= 0 ? 1 : to / from;
        segment.c0 = new Vector2f(segment.c0).sub(segment.p0).mul(scale).add(x0, y0);
        segment.c1 = new Vector2f(segment.c1).sub(segment.p1).mul(scale).add(x1, y1);
        segment.p0 = new Vector2f(x0, y0);
        segment.p1 = new Vector2f(x1, y1);
    }

    // ---- tangents ----------------------------------------------------------------------------

    /** The slope into a key (or out of it); 0 where there is nothing. */
    public static float slope(List<ExplicitCubicBezierCurve2> segments, int index, boolean in) {
        if (in ? index <= 0 : index >= segments.size()) return 0;
        var segment = segments.get(in ? index - 1 : index);
        if (segment.isStep()) return 0;
        var d = in ? new Vector2f(segment.p1).sub(segment.c1) : new Vector2f(segment.c0).sub(segment.p0);
        // a tangent of no length: the curve starts off towards the other one, or straight to the other key
        if (d.x <= 1e-7f) d = in ? new Vector2f(segment.p1).sub(segment.c0) : new Vector2f(segment.c1).sub(segment.p0);
        return d.x <= 1e-7f ? secant(segment) : d.y / d.x;
    }

    /** What part of the segment a tangent reaches over. */
    private static float reach(ExplicitCubicBezierCurve2 segment, boolean in) {
        float span = segment.p1.x() - segment.p0.x();
        if (span <= 0 || segment.isStep()) return THIRD;
        return Math.clamp((in ? segment.p1.x() - segment.c1.x() : segment.c0.x() - segment.p0.x()) / span, 0, 1);
    }

    private static float secant(ExplicitCubicBezierCurve2 segment) {
        float span = segment.p1.x() - segment.p0.x();
        return span <= 0 ? 0 : (segment.p1.y() - segment.p0.y()) / span;
    }

    private static void turn(List<ExplicitCubicBezierCurve2> segments, int index, boolean in, float slope, boolean third) {
        if (in ? index <= 0 : index >= segments.size()) return;
        var segment = segments.get(in ? index - 1 : index);
        if (in && segment.isStep()) return;
        boolean step = segment.isStep();
        float reach = reach(segment, in);
        if (third || reach < 0.02f) reach = THIRD;
        float dx = reach * (segment.p1.x() - segment.p0.x());
        if (in) {
            segment.c1 = new Vector2f(segment.p1.x() - dx, segment.p1.y() - slope * dx);
        } else {
            segment.c0 = new Vector2f(segment.p0.x() + dx, segment.p0.y() + slope * dx);
            if (step) segment.c1 = new Vector2f(segment.p1.x() - (segment.p1.x() - segment.p0.x()) * THIRD, segment.p1.y());
        }
    }

    /**
     * The slope with which a key goes neither above nor below its neighbours: that of the monotone cubic through them
     * (Fritsch and Butland), and level at a peak.
     */
    public static float autoSlope(List<ExplicitCubicBezierCurve2> segments, int index) {
        int last = segments.size();
        if (index <= 0 || index >= last) {
            boolean first = index <= 0;
            var near = segments.get(first ? 0 : last - 1);
            float d0 = secant(near);
            if (last < 2) return d0;
            var far = segments.get(first ? 1 : last - 2);
            float d1 = secant(far), h0 = near.p1.x() - near.p0.x(), h1 = far.p1.x() - far.p0.x();
            if (h0 + h1 <= 0) return 0;
            float slope = ((2 * h0 + h1) * d0 - h0 * d1) / (h0 + h1);
            if (slope * d0 <= 0) return 0;
            return Math.abs(slope) > 3 * Math.abs(d0) ? 3 * d0 : slope;
        }
        var left = segments.get(index - 1);
        var right = segments.get(index);
        float d0 = left.isStep() ? 0 : secant(left), d1 = right.isStep() ? 0 : secant(right);
        if (d0 * d1 <= 0) return 0;
        float h0 = left.p1.x() - left.p0.x(), h1 = right.p1.x() - right.p0.x();
        float w0 = 2 * h1 + h0, w1 = h1 + 2 * h0;
        return (w0 + w1) / (w0 / d0 + w1 / d1);
    }

    public static void setTangent(List<ExplicitCubicBezierCurve2> segments, int index, Tangent tangent) {
        if (index < 0 || index >= count(segments)) return;
        shape(segments, index, tangent);
        if (tangent != Tangent.AUTO && tangent != Tangent.STEP && isAuto(segments, index)) {
            if (index > 0 && !segments.get(index - 1).isStep()) reachChosen(segments.get(index - 1), true);
            if (index < segments.size()) reachChosen(segments.get(index), false);
        }
    }

    private static void reachChosen(ExplicitCubicBezierCurve2 segment, boolean in) {
        float reach = reach(segment, in);
        if (reach <= 0) return;
        var end = in ? segment.p1 : segment.p0;
        var tangent = new Vector2f(in ? segment.c1 : segment.c0).sub(end).mul(CHOSEN / reach).add(end);
        if (in) segment.c1 = tangent;
        else segment.c0 = tangent;
    }

    private static void shape(List<ExplicitCubicBezierCurve2> segments, int index, Tangent tangent) {
        boolean step = index < segments.size() && segments.get(index).isStep();
        switch (tangent) {
            case AUTO -> {
                if (step) turn(segments, index, false, 0, true);
                float slope = autoSlope(segments, index);
                turn(segments, index, true, slope, true);
                turn(segments, index, false, slope, true);
            }
            case FLAT -> {
                turn(segments, index, true, 0, false);
                turn(segments, index, false, 0, false);
            }
            case LINEAR -> {
                if (index > 0) turn(segments, index, true, secant(segments.get(index - 1)), true);
                if (index < segments.size()) turn(segments, index, false, secant(segments.get(index)), true);
            }
            case SMOOTH -> {
                float slope;
                if (index == 0 || index == segments.size() || step) {
                    if (step) turn(segments, index, false, 0, true);
                    slope = step || index == 0 ? autoSlope(segments, index) : slope(segments, index, true);
                } else {
                    slope = (slope(segments, index, true) + slope(segments, index, false)) / 2;
                }
                turn(segments, index, true, slope, false);
                turn(segments, index, false, slope, false);
            }
            case BROKEN -> {
                if (step) turn(segments, index, false, secant(segments.get(index)), true);
            }
            case STEP -> {
                if (index >= segments.size()) return;
                var segment = segments.get(index);
                segment.c0 = new Vector2f(segment.p0.x(), segment.p0.y() + 1);
                segment.c1 = new Vector2f(segment.p1.x() - (segment.p1.x() - segment.p0.x()) * THIRD, segment.p1.y());
            }
        }
    }

    /** What kind of tangents a key has, by the look of them. */
    public static Tangent tangentOf(List<ExplicitCubicBezierCurve2> segments, int index) {
        if (index < segments.size() && segments.get(index).isStep()) return Tangent.STEP;
        if (isAuto(segments, index)) return Tangent.AUTO;
        boolean left = index > 0 && !segments.get(index - 1).isStep(), right = index < segments.size();
        float in = slope(segments, index, true), out = slope(segments, index, false);
        if ((!left || isSame(in, 0)) && (!right || isSame(out, 0))) return Tangent.FLAT;
        if ((!left || isSame(in, secant(segments.get(index - 1)))) && (!right || isSame(out, secant(segments.get(index))))) return Tangent.LINEAR;
        return !left || !right || isSame(in, out) ? Tangent.SMOOTH : Tangent.BROKEN;
    }

    private static boolean isAuto(List<ExplicitCubicBezierCurve2> segments, int index) {
        float slope = autoSlope(segments, index);
        for (var in : new boolean[]{true, false}) {
            if (in ? index <= 0 : index >= segments.size()) continue;
            var segment = segments.get(in ? index - 1 : index);
            if (segment.isStep()) {
                if (in) continue;
                return false;
            }
            float reach = reach(segment, in);
            if (reach < 0.2f || reach > 0.45f || Math.abs(reach - CHOSEN) < 1e-3f || !isSame(slope(segments, index, in), slope)) return false;
        }
        return true;
    }

    private static boolean isSame(float a, float b) {
        return Math.abs(a - b) <= SAME * Math.max(1, Math.max(Math.abs(a), Math.abs(b)));
    }

    /** Which keys are automatic; to be given to {@link #applyAutos} once the keys around them have changed. */
    public static List<Boolean> autos(List<ExplicitCubicBezierCurve2> segments) {
        var autos = new ArrayList<Boolean>();
        for (int i = 0; i < count(segments); i++) {
            autos.add(isAuto(segments, i));
        }
        return autos;
    }

    public static void applyAutos(List<ExplicitCubicBezierCurve2> segments, List<Boolean> autos) {
        for (int i = 0; i < Math.min(autos.size(), count(segments)); i++) {
            if (autos.get(i)) setTangent(segments, i, Tangent.AUTO);
        }
    }

    /**
     * Drags the end of a tangent to a place. The one on the other side turns with it if it is to stay one line, and keeps
     * how far it reaches.
     */
    public static void dragTangent(List<ExplicitCubicBezierCurve2> segments, int index, boolean in, float x, float y, boolean together) {
        if (in ? index <= 0 : index >= segments.size()) return;
        var segment = segments.get(in ? index - 1 : index);
        float span = segment.p1.x() - segment.p0.x();
        // of no length it would be a step
        float from = segment.p0.x() + (in ? 0 : 0.01f * span), to = segment.p1.x() - (in ? 0.01f * span : 0);
        float inside = Math.max(from, Math.min(to, x));
        if (in) segment.c1 = new Vector2f(inside, y);
        else segment.c0 = new Vector2f(inside, y);
        if (together && !(in && index < segments.size() && segments.get(index).isStep())) turn(segments, index, !in, slope(segments, index, in), false);
    }

    // ---- the whole curve ---------------------------------------------------------------------

    /** Back to front within 0 to 1. */
    public static void mirror(List<ExplicitCubicBezierCurve2> segments) {
        var mirrored = new ArrayList<ExplicitCubicBezierCurve2>();
        for (var segment : segments.reversed()) {
            mirrored.add(new ExplicitCubicBezierCurve2(new Vector2f(1 - segment.p1.x(), segment.p1.y()), new Vector2f(1 - segment.c1.x(), segment.c1.y()),
                    new Vector2f(1 - segment.c0.x(), segment.c0.y()), new Vector2f(1 - segment.p0.x(), segment.p0.y())));
        }
        segments.clear();
        segments.addAll(mirrored);
    }

    /** Multiplies and shifts all values. */
    public static void scale(List<ExplicitCubicBezierCurve2> segments, float factor, float shift) {
        for (var segment : segments) {
            boolean step = segment.isStep();
            float up0 = segment.c0.y() - segment.p0.y(), up1 = segment.c1.y() - segment.p1.y();
            segment.p0 = scaled(segment.p0, factor, shift);
            segment.c0 = scaled(segment.c0, factor, shift);
            segment.c1 = scaled(segment.c1, factor, shift);
            segment.p1 = scaled(segment.p1, factor, shift);
            // only the side its handle is on tells which value a step holds
            if (step) {
                if (segment.c0.x() == segment.p0.x() && up0 != 0) segment.c0 = new Vector2f(segment.c0.x(), segment.p0.y() + Math.signum(up0));
                if (segment.c1.x() == segment.p1.x() && up1 != 0) segment.c1 = new Vector2f(segment.c1.x(), segment.p1.y() + Math.signum(up1));
            }
        }
    }

    private static Vector2f scaled(Vector2fc point, float factor, float shift) {
        return new Vector2f(point.x(), point.y() * factor + shift);
    }

    public static void invert(List<ExplicitCubicBezierCurve2> segments) {
        scale(segments, -1, 1);
    }

    /** Keeps the real values when the range that 0 and 1 stand for becomes another. */
    public static void fitRange(List<ExplicitCubicBezierCurve2> segments, float lower, float upper, float newLower, float newUpper) {
        float span = newUpper - newLower;
        if (span == 0) return;
        scale(segments, (upper - lower) / span, (lower - newLower) / span);
    }

    // ---- making them -------------------------------------------------------------------------

    public static ExplicitCubicBezierCurve2 line(float x0, float y0, float x1, float y1) {
        float dx = (x1 - x0) / 3, dy = (y1 - y0) / 3;
        return new ExplicitCubicBezierCurve2(new Vector2f(x0, y0), new Vector2f(x0 + dx, y0 + dy), new Vector2f(x1 - dx, y1 - dy), new Vector2f(x1, y1));
    }

    /** Straight lines through points given as x, y, x, y… */
    public static List<ExplicitCubicBezierCurve2> lines(float... points) {
        var segments = new ArrayList<ExplicitCubicBezierCurve2>();
        for (int i = 2; i < points.length; i += 2) {
            segments.add(line(points[i - 2], points[i - 1], points[i], points[i + 1]));
        }
        return segments;
    }

    /** A smooth curve through points that goes past none of them. */
    public static List<ExplicitCubicBezierCurve2> through(float... points) {
        var segments = lines(points);
        for (int i = 0; i < count(segments); i++) {
            setTangent(segments, i, Tangent.AUTO);
        }
        return segments;
    }

    public static List<ExplicitCubicBezierCurve2> copy(List<ExplicitCubicBezierCurve2> segments) {
        var copy = new ArrayList<ExplicitCubicBezierCurve2>();
        for (var segment : segments) copy.add(segment.copy());
        return copy;
    }
}
