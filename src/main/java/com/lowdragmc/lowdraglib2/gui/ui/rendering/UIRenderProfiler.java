package com.lowdragmc.lowdraglib2.gui.ui.rendering;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.jetbrains.annotations.ApiStatus;

import java.util.Arrays;

/**
 * Measures what extracting {@code ModularUI}s into the GUI render state costs, frame by frame. Off unless a benchmark
 * turns it on; every hook is a single static boolean check while it is off.
 *
 * <p>A "UI frame" is the outermost {@code ModularUI} draw pass of a rendered frame, after style and layout. Only CPU
 * time is measured: the GPU work happens later, in Minecraft's GUI renderer, the same way for every screen.
 */
@ApiStatus.Internal
public final class UIRenderProfiler {
    private static boolean enabled;
    private static int depth;
    private static long frameStart;
    private static long lastFrameStart;

    private static final LongArrayList cpuNanos = new LongArrayList();
    private static final LongArrayList framePeriods = new LongArrayList();

    private UIRenderProfiler() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void start() {
        RenderSystem.assertOnRenderThread();
        reset();
        enabled = true;
    }

    /** Stops collecting and returns everything collected since {@link #start}. */
    public static Result stop() {
        RenderSystem.assertOnRenderThread();
        enabled = false;
        var result = new Result(cpuNanos.toLongArray(), framePeriods.toLongArray());
        reset();
        return result;
    }

    private static void reset() {
        depth = 0;
        lastFrameStart = 0;
        cpuNanos.clear();
        framePeriods.clear();
    }

    public static void beginUIFrame() {
        if (!enabled || depth++ > 0) return;
        frameStart = System.nanoTime();
        if (lastFrameStart != 0) {
            framePeriods.add(frameStart - lastFrameStart);
        }
        lastFrameStart = frameStart;
    }

    public static void endUIFrame() {
        if (!enabled || depth == 0 || --depth > 0) return;
        cpuNanos.add(System.nanoTime() - frameStart);
    }

    /** Everything one collection produced, one entry per UI frame. */
    public record Result(long[] cpuNanos, long[] framePeriods) {

        public int frames() {
            return cpuNanos.length;
        }

        public static Stats stats(long[] values) {
            if (values.length == 0) return new Stats(0, 0, 0, 0, 0);
            var sorted = values.clone();
            Arrays.sort(sorted);
            double sum = 0;
            for (long v : sorted) sum += v;
            return new Stats(sum / sorted.length, percentile(sorted, 0.5), percentile(sorted, 0.95),
                    sorted[0], sorted[sorted.length - 1]);
        }

        private static double percentile(long[] sorted, double p) {
            int index = (int) Math.ceil(p * sorted.length) - 1;
            return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
        }
    }

    public record Stats(double mean, double p50, double p95, long min, long max) {
    }
}
