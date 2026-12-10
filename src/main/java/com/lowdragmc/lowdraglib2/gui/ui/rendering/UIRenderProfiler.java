package com.lowdragmc.lowdraglib2.gui.ui.rendering;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

import java.util.ArrayList;
import java.util.List;

/**
 * Measures what drawing {@code ModularUI}s costs, frame by frame. Off unless a benchmark turns it on;
 * every hook is a single static boolean check while it is off.
 *
 * <p>A "UI frame" is the outermost {@code ModularUI} draw pass of a rendered frame. CPU time is wall
 * time across it, GPU time comes from {@code GL_TIME_ELAPSED} queries read back a few frames later so
 * nothing stalls, and the counters only count GL work issued inside it.
 */
@ApiStatus.Internal
@OnlyIn(Dist.CLIENT)
public final class UIRenderProfiler {
    private static final int QUERY_RING = 8;

    private static boolean enabled;
    private static boolean detailed;
    private static int depth;
    private static int inRenderTypeDraw;

    private static long frameStart;
    private static long lastFrameStart;
    private static int drawCalls;
    private static int shaderApplies;
    private static int bufferUploads;
    private static int renderTypeDraws;
    private static int immediateDraws;
    private static int barrierFlushes;
    private static int batchFlushes;
    private static int batchedCommands;
    private static int batches;

    private static final LongArrayList cpuNanos = new LongArrayList();
    private static final LongArrayList gpuNanos = new LongArrayList();
    private static final LongArrayList framePeriods = new LongArrayList();
    private static final LongArrayList drawCallSamples = new LongArrayList();
    private static final LongArrayList shaderApplySamples = new LongArrayList();
    private static final LongArrayList uploadSamples = new LongArrayList();
    private static final LongArrayList renderTypeDrawSamples = new LongArrayList();
    private static final LongArrayList immediateDrawSamples = new LongArrayList();
    private static final LongArrayList barrierSamples = new LongArrayList();
    private static final LongArrayList flushSamples = new LongArrayList();
    private static final LongArrayList commandSamples = new LongArrayList();
    private static final LongArrayList batchSamples = new LongArrayList();
    private static final Object2IntLinkedOpenHashMap<String> renderTypeCounts = new Object2IntLinkedOpenHashMap<>();
    private static final Object2IntLinkedOpenHashMap<String> immediateCounts = new Object2IntLinkedOpenHashMap<>();

    private static int[] queries;
    private static final boolean[] queryPending = new boolean[QUERY_RING];
    private static int queryCursor;
    private static boolean queryActive;

    private UIRenderProfiler() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    /**
     * Starts collecting. {@code detailed} also records which render types and immediate shaders the
     * draws came from, which costs a map lookup per draw.
     */
    public static void start(boolean detailed) {
        RenderSystem.assertOnRenderThread();
        reset();
        UIRenderProfiler.detailed = detailed;
        if (queries == null && timerQueriesSupported()) {
            queries = new int[QUERY_RING];
            GL15C.glGenQueries(queries);
        }
        enabled = true;
    }

    /** Stops collecting and returns everything collected since {@link #start}. */
    public static Result stop() {
        RenderSystem.assertOnRenderThread();
        if (queryActive) {
            GL15C.glEndQuery(GL33C.GL_TIME_ELAPSED);
            queryActive = false;
        }
        drainQueries(true);
        enabled = false;
        var result = new Result(cpuNanos.toLongArray(), gpuNanos.toLongArray(), framePeriods.toLongArray(),
                drawCallSamples.toLongArray(), shaderApplySamples.toLongArray(), uploadSamples.toLongArray(),
                renderTypeDrawSamples.toLongArray(), immediateDrawSamples.toLongArray(), barrierSamples.toLongArray(),
                flushSamples.toLongArray(), commandSamples.toLongArray(), batchSamples.toLongArray(),
                new Object2IntLinkedOpenHashMap<>(renderTypeCounts), new Object2IntLinkedOpenHashMap<>(immediateCounts));
        reset();
        return result;
    }

    private static void reset() {
        depth = 0;
        inRenderTypeDraw = 0;
        lastFrameStart = 0;
        cpuNanos.clear();
        gpuNanos.clear();
        framePeriods.clear();
        drawCallSamples.clear();
        shaderApplySamples.clear();
        uploadSamples.clear();
        renderTypeDrawSamples.clear();
        immediateDrawSamples.clear();
        barrierSamples.clear();
        flushSamples.clear();
        commandSamples.clear();
        batchSamples.clear();
        renderTypeCounts.clear();
        immediateCounts.clear();
        java.util.Arrays.fill(queryPending, false);
    }

    private static boolean timerQueriesSupported() {
        var caps = GL.getCapabilities();
        return caps.OpenGL33 || caps.GL_ARB_timer_query;
    }

    public static void beginUIFrame() {
        if (!enabled || depth++ > 0) return;
        drawCalls = shaderApplies = bufferUploads = renderTypeDraws = immediateDraws = barrierFlushes = 0;
        batchFlushes = batchedCommands = batches = 0;
        if (queries != null) {
            drainQueries(false);
            if (!queryPending[queryCursor]) {
                GL15C.glBeginQuery(GL33C.GL_TIME_ELAPSED, queries[queryCursor]);
                queryActive = true;
            }
        }
        frameStart = System.nanoTime();
        if (lastFrameStart != 0) {
            framePeriods.add(frameStart - lastFrameStart);
        }
        lastFrameStart = frameStart;
    }

    public static void endUIFrame() {
        if (!enabled || depth == 0 || --depth > 0) return;
        cpuNanos.add(System.nanoTime() - frameStart);
        if (queryActive) {
            GL15C.glEndQuery(GL33C.GL_TIME_ELAPSED);
            queryActive = false;
            queryPending[queryCursor] = true;
            queryCursor = (queryCursor + 1) % QUERY_RING;
        }
        drawCallSamples.add(drawCalls);
        shaderApplySamples.add(shaderApplies);
        uploadSamples.add(bufferUploads);
        renderTypeDrawSamples.add(renderTypeDraws);
        immediateDrawSamples.add(immediateDraws);
        barrierSamples.add(barrierFlushes);
        flushSamples.add(batchFlushes);
        commandSamples.add(batchedCommands);
        batchSamples.add(batches);
    }

    private static void drainQueries(boolean wait) {
        if (queries == null) return;
        for (int i = 1; i <= QUERY_RING; i++) {
            int index = (queryCursor + i) % QUERY_RING;
            if (!queryPending[index]) continue;
            if (!wait && GL15C.glGetQueryObjecti(queries[index], GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
            gpuNanos.add(GL33C.glGetQueryObjecti64(queries[index], GL15C.GL_QUERY_RESULT));
            queryPending[index] = false;
        }
    }

    private static boolean counting() {
        return enabled && depth > 0;
    }

    public static void onDrawCall() {
        if (counting()) drawCalls++;
    }

    public static void onShaderApply() {
        if (counting()) shaderApplies++;
    }

    public static void onBufferUpload() {
        if (counting()) bufferUploads++;
    }

    public static void onBarrierFlush() {
        if (counting()) barrierFlushes++;
    }

    /** The batcher replayed {@code commands} recorded draws as {@code batches} draw calls. */
    public static void onBatchFlush(int commands, int batches) {
        if (!counting()) return;
        batchFlushes++;
        batchedCommands += commands;
        UIRenderProfiler.batches += batches;
    }

    public static void onRenderTypeDraw(RenderType renderType) {
        if (!counting()) return;
        inRenderTypeDraw++;
        renderTypeDraws++;
        if (detailed) renderTypeCounts.addTo(renderTypeName(renderType), 1);
    }

    /** A render type draw the batcher took over; it is counted but did not draw by itself. */
    public static void onRenderTypeRecorded(RenderType renderType) {
        if (!counting()) return;
        renderTypeDraws++;
        if (detailed) renderTypeCounts.addTo(renderTypeName(renderType), 1);
    }

    public static void onRenderTypeDrawEnd() {
        if (inRenderTypeDraw > 0) inRenderTypeDraw--;
    }

    /** A {@code BufferUploader.drawWithShader} that did not come from a {@code RenderType}. */
    public static void onImmediateDraw() {
        if (!counting() || inRenderTypeDraw > 0) return;
        immediateDraws++;
        if (detailed) {
            var shader = RenderSystem.getShader();
            immediateCounts.addTo(shader == null ? "<none>" : shader.getName(), 1);
        }
    }

    public static String renderTypeName(RenderType renderType) {
        var full = renderType.toString();
        // CompositeRenderType#toString appends the whole state; the name is enough to group by
        if (full.startsWith("RenderType[")) {
            int end = full.indexOf(':');
            if (end > 0) return full.substring("RenderType[".length(), end);
        }
        return full;
    }

    /**
     * Everything one collection produced. Arrays hold one entry per UI frame, except {@code gpuNanos},
     * which can be a few entries short when the driver had not finished every query.
     */
    public record Result(long[] cpuNanos, long[] gpuNanos, long[] framePeriods,
                         long[] drawCalls, long[] shaderApplies, long[] bufferUploads,
                         long[] renderTypeDraws, long[] immediateDraws, long[] barrierFlushes,
                         long[] batchFlushes, long[] batchedCommands, long[] batches,
                         Object2IntLinkedOpenHashMap<String> renderTypeCounts,
                         Object2IntLinkedOpenHashMap<String> immediateCounts) {

        public int frames() {
            return cpuNanos.length;
        }

        public static Stats stats(long[] values) {
            if (values.length == 0) return new Stats(0, 0, 0, 0, 0);
            var sorted = values.clone();
            java.util.Arrays.sort(sorted);
            double sum = 0;
            for (long v : sorted) sum += v;
            return new Stats(sum / sorted.length, percentile(sorted, 0.5), percentile(sorted, 0.95),
                    sorted[0], sorted[sorted.length - 1]);
        }

        private static double percentile(long[] sorted, double p) {
            int index = (int) Math.ceil(p * sorted.length) - 1;
            return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
        }

        public List<String> topBreakdown(Object2IntLinkedOpenHashMap<String> counts, int limit) {
            var entries = new ArrayList<>(counts.object2IntEntrySet());
            entries.sort((a, b) -> Integer.compare(b.getIntValue(), a.getIntValue()));
            var lines = new ArrayList<String>();
            int frames = Math.max(1, frames());
            for (int i = 0; i < Math.min(limit, entries.size()); i++) {
                var e = entries.get(i);
                lines.add("%s=%.1f".formatted(e.getKey(), e.getIntValue() / (double) frames));
            }
            return lines;
        }
    }

    public record Stats(double mean, double p50, double p95, long min, long max) {
    }
}
