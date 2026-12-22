package com.lowdragmc.lowdraglib2.gui.ui.rendering;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.jetbrains.annotations.ApiStatus;

import java.util.Arrays;

/**
 * Measures what extracting {@code ModularUI}s into the GUI render state costs, frame by frame. Off unless a benchmark
 * turns it on; every hook is a single static boolean check while it is off.
 *
 * <p>A "UI frame" is the outermost {@code ModularUI} draw pass of a rendered frame, after style and layout; its CPU
 * time is what is measured. Minecraft's GUI renderer turns the render state into GPU draws later, for the whole GUI at
 * once, so its own CPU time and the number of draws are collected per rendered frame rather than per UI.
 */
@ApiStatus.Internal
public final class UIRenderProfiler {
    private static boolean enabled;
    private static int depth;
    private static long frameStart;
    private static long lastFrameStart;
    private static long guiStart;

    private static final LongArrayList cpuNanos = new LongArrayList();
    private static final LongArrayList framePeriods = new LongArrayList();
    private static final LongArrayList guiNanos = new LongArrayList();
    private static final LongArrayList guiDraws = new LongArrayList();

    private UIRenderProfiler() {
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
        var result = new Result(cpuNanos.toLongArray(), framePeriods.toLongArray(), guiNanos.toLongArray(),
                guiDraws.toLongArray());
        reset();
        return result;
    }

    private static void reset() {
        depth = 0;
        lastFrameStart = 0;
        cpuNanos.clear();
        framePeriods.clear();
        guiNanos.clear();
        guiDraws.clear();
        guiStart = 0;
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

    /** The GUI renderer starts turning the game's GUI into draws. */
    public static void beginGuiDraw() {
        if (enabled) guiStart = System.nanoTime();
    }

    /** The GUI renderer drew the game's GUI for this frame, in {@code draws} GPU draws. */
    public static void guiDrawn(int draws) {
        if (!enabled || guiStart == 0) return;
        guiNanos.add(System.nanoTime() - guiStart);
        guiDraws.add(draws);
    }

    /**
     * Everything one collection produced: one entry per UI frame, and in {@code guiNanos} and {@code guiDraws}
     * one per rendered frame.
     */
    public record Result(long[] cpuNanos, long[] framePeriods, long[] guiNanos, long[] guiDraws) {

        public int frames() {
            return cpuNanos.length;
        }

        public static Stats stats(long[] values) {
            if (values.length == 0) return new Stats(0, 0, 0);
            var sorted = values.clone();
            Arrays.sort(sorted);
            double sum = 0;
            for (long v : sorted) sum += v;
            return new Stats(sum / sorted.length, percentile(sorted, 0.5), percentile(sorted, 0.95));
        }

        private static double percentile(long[] sorted, double p) {
            int index = (int) Math.ceil(p * sorted.length) - 1;
            return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
        }
    }

    public record Stats(double mean, double p50, double p95) {
    }
}
