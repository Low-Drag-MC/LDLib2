package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.client.LDLibClientConfig;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.ShaderInstanceAccessor;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.UniformAccessor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.GlStateBackup;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Defers the GUI draws of a {@code ModularUI} frame and replays them as few merged draw calls.
 *
 * <p>While a frame records, {@link RenderType#draw} of a {@linkplain BatchableRenderTypes batchable} type
 * stores its vertices, the state it would have drawn with, and its pixel bounds, then runs the type's
 * setup and clear without drawing so the GL and {@link RenderSystem} state afterwards is exactly what the
 * immediate draw would have left. Anything else that touches the framebuffer, textures, or shaders is a
 * barrier: the recorded draws are replayed first, so everything still happens in the original order
 * wherever order can be observed. Replay reorders only draws whose pixel bounds do not intersect.
 *
 * <p>Barriers only see GL calls that go through {@link com.mojang.blaze3d.platform.GlStateManager} and the
 * vanilla upload paths. 3D content therefore never records: scenes {@linkplain #suspend() suspend} recording
 * while they draw, and a draw under a perspective projection goes straight through.
 */
@ApiStatus.Internal
@OnlyIn(Dist.CLIENT)
public final class UIDrawBatcher {
    public static final String PROPERTY = "ldlib2.ui.batching";

    private static Boolean override;
    private static int depth;
    private static int suspended;
    private static boolean recording;
    private static boolean busy;
    private static Consumer<String> planSink;

    private static int count;
    private static RenderType[] cmdType = new RenderType[256];
    private static BatchState[] cmdState = new BatchState[256];
    private static FormatBuffer[] cmdBuffer = new FormatBuffer[256];
    private static VertexFormat.Mode[] cmdMode = new VertexFormat.Mode[256];
    private static int[] cmdOffset = new int[256];
    private static int[] cmdVertices = new int[256];

    private static final UIBatchPlanner PLANNER = new UIBatchPlanner();
    private static final Map<Key, Integer> KEY_IDS = new HashMap<>();
    private static final Map<VertexFormat, FormatBuffer> BUFFERS = new HashMap<>();
    private static final Saved SAVED = new Saved();
    private static final int[] BOUNDS = new int[4];
    private static final float[] WINDOW_BOUNDS = new float[4];
    private static final View VIEW = new View();

    private record Key(RenderType type, int state) {
    }

    private UIDrawBatcher() {
    }

    /**
     * Whether frames that begin from now on batch. {@code null} falls back to the {@value #PROPERTY} system
     * property and then the client config.
     */
    public static void setOverride(Boolean enabled) {
        override = enabled;
    }

    public static boolean isEnabled() {
        if (override != null) return override;
        var property = System.getProperty(PROPERTY);
        if (property != null) return Boolean.parseBoolean(property);
        return LDLibClientConfig.uiBatching();
    }

    public static boolean isRecording() {
        return recording;
    }

    public static void beginFrame() {
        RenderSystem.assertOnRenderThread();
        if (depth++ == 0) {
            recording = suspended == 0 && isEnabled();
            BatchState.forgetLast();
        }
    }

    public static void endFrame() {
        if (depth == 0) return;
        if (--depth == 0) {
            try {
                flush(false);
            } finally {
                recording = false;
            }
        }
    }

    /**
     * Replays what has been recorded and stops recording until the matching {@link #resume()}; for code that
     * drives GL directly and must not be reordered against anything. Outside LDLib, use
     * {@link UIBatching#drawImmediately(Runnable)}.
     */
    public static void suspend() {
        barrier();
        suspended++;
        recording = false;
    }

    public static void resume() {
        if (suspended == 0) return;
        if (--suspended == 0 && depth > 0) recording = isEnabled();
    }

    /**
     * Replays everything recorded so far. Called before any GL operation the recorded draws must not be
     * moved across.
     */
    public static void barrier() {
        if (count > 0 && !busy) flush(true);
    }

    public static void barrierBeforeApply(ShaderInstance shader) {
        if (count == 0 || busy) return;
        var snapshot = ShaderSnapshot.of(shader);
        try {
            flush(true);
        } finally {
            snapshot.restore();
        }
    }

    public static boolean isBusy() {
        return busy;
    }

    /**
     * Diagnostics: the next replay hands {@code sink} a listing of its draws, their bounds, layers and batches.
     */
    public static void capturePlan(Consumer<String> sink) {
        planSink = sink;
    }

    /**
     * Frees the vertex arrays, buffers and memory replay keeps between frames; the next replay makes them again.
     * Call it on the render thread between frames, never while draws are recorded.
     */
    @ApiStatus.Internal
    public static void releaseBuffers() {
        RenderSystem.assertOnRenderThread();
        if (busy || count > 0) throw new IllegalStateException("UI draws are recorded and not replayed yet");
        BUFFERS.values().forEach(FormatBuffer::free);
        BUFFERS.clear();
    }

    private static String describePlan() {
        var text = new StringBuilder();
        text.append("draws=").append(count).append(" batches=").append(PLANNER.batchCount()).append('\n');
        var states = new LinkedHashMap<Integer, BatchState>();
        for (int i = 0; i < count; i++) {
            states.putIfAbsent(cmdState[i].id, cmdState[i]);
            text.append("%4d %-28s state=%-4d key=%-4d layer=%-4d x=[%d,%d) y=[%d,%d) vertices=%d\n".formatted(i,
                    UIRenderProfiler.renderTypeName(cmdType[i]), cmdState[i].id, PLANNER.key(i), PLANNER.layer(i),
                    PLANNER.minX(i), PLANNER.maxX(i), PLANNER.minY(i), PLANNER.maxY(i), cmdVertices[i]));
        }
        text.append("batches:");
        for (int b = 0; b < PLANNER.batchCount(); b++) {
            text.append(' ').append(PLANNER.batchKey(b)).append('x').append(PLANNER.batchEnd(b) - PLANNER.batchStart(b));
        }
        text.append('\n');
        states.forEach((id, state) -> text.append("state ").append(id).append(": ").append(state.describe()).append('\n'));
        return text.toString();
    }

    /**
     * Records {@code type.draw(mesh)} instead of drawing it. Returns {@code false} when the draw has to happen
     * now, in which case everything recorded before it has already been replayed.
     */
    public static boolean tryRecord(RenderType type, MeshData mesh) {
        if (!recording || busy) return false;
        var drawState = mesh.drawState();
        var format = drawState.format();
        var mode = drawState.mode();
        int vertexCount = drawState.vertexCount();
        if (!BatchableRenderTypes.isBatchable(type) || format != type.format() || mode != type.mode()
                || !format.contains(VertexFormatElement.POSITION) || !supported(mode, vertexCount)
                || !orthographic(RenderSystem.getProjectionMatrix())) {
            barrier();
            return false;
        }

        // the setup runs exactly as the real draw would, so the state after it is what the draw uses; whatever
        // it overrode from the surroundings cannot tell two draws apart
        busy = true;
        try {
            type.setupRenderState();
            try {
                if (vertexCount > 0) record(type, mesh, format, mode, vertexCount);
            } finally {
                type.clearRenderState();
            }
        } finally {
            busy = false;
            mesh.close();
        }
        return true;
    }

    private static void record(RenderType type, MeshData mesh, VertexFormat format, VertexFormat.Mode mode,
                               int vertexCount) {
        long src = MemoryUtil.memAddress(mesh.vertexBuffer());
        int stride = format.getVertexSize();
        var state = place(type, BatchState.capture(), src, format, mode, vertexCount);
        if (state == null) return;
        var buffer = BUFFERS.computeIfAbsent(format, FormatBuffer::new);
        ensureCapacity();
        int keyId = KEY_IDS.computeIfAbsent(new Key(type, state.id), k -> KEY_IDS.size());
        if (count == 0) PLANNER.reset(64);
        int offset = buffer.arenaUsed;
        VertexFormat.Mode recordedMode = copyVertices(buffer, mode, mesh, src, stride, vertexCount);
        cmdType[count] = type;
        cmdState[count] = state;
        cmdBuffer[count] = buffer;
        cmdMode[count] = recordedMode;
        cmdOffset[count] = offset;
        cmdVertices[count] = (buffer.arenaUsed - offset) / stride;
        PLANNER.add(keyId, BOUNDS[0], BOUNDS[1], BOUNDS[2], BOUNDS[3]);
        count++;
    }

    /**
     * GUI drawing is orthographic. A perspective projection means 3D content inside the frame, which may rely on
     * GL state the batcher cannot see, so it draws in order.
     */
    private static boolean orthographic(Matrix4f projection) {
        return projection.m03() == 0 && projection.m13() == 0 && projection.m23() == 0 && projection.m33() == 1;
    }

    private static boolean supported(VertexFormat.Mode mode, int vertexCount) {
        return switch (mode) {
            case QUADS -> vertexCount % 4 == 0;
            case TRIANGLES -> vertexCount % 3 == 0;
            case TRIANGLE_STRIP, TRIANGLE_FAN -> true;
            default -> false;
        };
    }

    /**
     * Computes the window-space pixel bounds of the draw into {@link #BOUNDS}, clipped to the viewport and scissor,
     * and returns the state to record it with: a draw that lies entirely inside the scissor box cannot be clipped
     * by it, so it is recorded without the scissor and can share a batch with draws from other clip regions.
     * Returns {@code null} if nothing can be drawn.
     */
    private static BatchState place(RenderType type, BatchState state, long src, VertexFormat format,
                                    VertexFormat.Mode mode, int vertexCount) {
        int x0 = state.viewportX, y0 = state.viewportY;
        int x1 = x0 + state.viewportW, y1 = y0 + state.viewportH;
        var window = WINDOW_BOUNDS;
        var bounds = BatchableRenderTypes.bounds(type);
        boolean known;
        if (bounds == null) {
            known = vertexBounds(state, src, format, vertexCount, window);
        } else {
            Arrays.fill(window, Float.NaN);
            VIEW.set(state, src, format, mode, vertexCount);
            try {
                known = bounds.compute(VIEW, window) && store(window, window[0], window[1], window[2], window[3]);
            } finally {
                VIEW.clear();
            }
        }
        if (known) {
            x0 = Math.max(x0, (int) Math.floor(window[0]));
            y0 = Math.max(y0, (int) Math.floor(window[1]));
            x1 = Math.min(x1, (int) Math.ceil(window[2]));
            y1 = Math.min(y1, (int) Math.ceil(window[3]));
        }
        if (x0 >= x1 || y0 >= y1) return null;
        if (state.gl.scissorEnabled) {
            int sx0 = state.scissorX, sy0 = state.scissorY;
            int sx1 = sx0 + state.scissorW, sy1 = sy0 + state.scissorH;
            if (x0 >= sx0 && y0 >= sy0 && x1 <= sx1 && y1 <= sy1) {
                state = state.withoutScissor();
            } else {
                x0 = Math.max(x0, sx0);
                y0 = Math.max(y0, sy0);
                x1 = Math.min(x1, sx1);
                y1 = Math.min(y1, sy1);
                if (x0 >= x1 || y0 >= y1) return null;
            }
        }
        BOUNDS[0] = x0;
        BOUNDS[1] = y0;
        BOUNDS[2] = x1;
        BOUNDS[3] = y1;
        return state;
    }

    /** Window bounds of all vertices; {@code false} if they cannot be computed. */
    private static boolean vertexBounds(BatchState state, long src, VertexFormat format, int vertexCount,
                                        float[] out) {
        int stride = format.getVertexSize();
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        long p = src + format.getOffset(VertexFormatElement.POSITION);
        for (int i = 0; i < vertexCount; i++, p += stride) {
            float x = MemoryUtil.memGetFloat(p), y = MemoryUtil.memGetFloat(p + 4), z = MemoryUtil.memGetFloat(p + 8);
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
            if (z < minZ) minZ = z;
            if (z > maxZ) maxZ = z;
        }
        if (!(minX <= maxX && minY <= maxY && minZ <= maxZ)) return false;
        var m = state.toWindow;
        float wx0 = Float.POSITIVE_INFINITY, wy0 = Float.POSITIVE_INFINITY;
        float wx1 = Float.NEGATIVE_INFINITY, wy1 = Float.NEGATIVE_INFINITY;
        for (int c = 0; c < 8; c++) {
            float x = (c & 1) == 0 ? minX : maxX, y = (c & 2) == 0 ? minY : maxY, z = (c & 4) == 0 ? minZ : maxZ;
            float tx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
            float ty = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
            if (!state.affine) {
                float w = m.m03() * x + m.m13() * y + m.m23() * z + m.m33();
                if (!(w > 1e-6f)) return false;
                tx /= w;
                ty /= w;
            }
            wx0 = Math.min(wx0, tx);
            wy0 = Math.min(wy0, ty);
            wx1 = Math.max(wx1, tx);
            wy1 = Math.max(wy1, ty);
        }
        return store(out, wx0, wy0, wx1, wy1);
    }

    private static boolean store(float[] out, float x0, float y0, float x1, float y1) {
        if (!(Math.abs(x0) < 1e8f && Math.abs(y0) < 1e8f && Math.abs(x1) < 1e8f && Math.abs(y1) < 1e8f)
                || !(x0 <= x1 && y0 <= y1)) {
            return false;
        }
        out[0] = x0;
        out[1] = y0;
        out[2] = x1;
        out[3] = y1;
        return true;
    }

    /**
     * Copies the mesh into the format's arena as plain {@code QUADS} or {@code TRIANGLES}: sorted quads are
     * written in their sorted order, strips and fans are unrolled into the triangles GL would have drawn,
     * with the same winding and provoking vertex.
     */
    private static VertexFormat.Mode copyVertices(FormatBuffer buffer, VertexFormat.Mode mode, MeshData mesh,
                                                  long src, int stride, int vertexCount) {
        switch (mode) {
            case QUADS -> {
                var indices = mesh.indexBuffer();
                if (indices == null) {
                    MemoryUtil.memCopy(src, buffer.reserve(vertexCount * stride), (long) vertexCount * stride);
                } else {
                    int quads = vertexCount / 4;
                    int quadBytes = stride * 4;
                    long dst = buffer.reserve(quads * quadBytes);
                    long idx = MemoryUtil.memAddress(indices);
                    boolean shorts = mesh.drawState().indexType() == VertexFormat.IndexType.SHORT;
                    for (int q = 0; q < quads; q++) {
                        int first = shorts ? Short.toUnsignedInt(MemoryUtil.memGetShort(idx + q * 12L))
                                : MemoryUtil.memGetInt(idx + q * 24L);
                        MemoryUtil.memCopy(src + (long) (first / 4) * quadBytes, dst + (long) q * quadBytes, quadBytes);
                    }
                }
                return VertexFormat.Mode.QUADS;
            }
            case TRIANGLES -> {
                MemoryUtil.memCopy(src, buffer.reserve(vertexCount * stride), (long) vertexCount * stride);
                return VertexFormat.Mode.TRIANGLES;
            }
            default -> {
                int triangles = Math.max(0, vertexCount - 2);
                long dst = buffer.reserve(triangles * 3 * stride);
                for (int t = 0; t < triangles; t++) {
                    int a, b, c;
                    if (mode == VertexFormat.Mode.TRIANGLE_FAN) {
                        a = 0;
                        b = t + 1;
                        c = t + 2;
                    } else if ((t & 1) == 0) {
                        a = t;
                        b = t + 1;
                        c = t + 2;
                    } else {
                        a = t + 1;
                        b = t;
                        c = t + 2;
                    }
                    long out = dst + (long) t * 3 * stride;
                    MemoryUtil.memCopy(src + (long) a * stride, out, stride);
                    MemoryUtil.memCopy(src + (long) b * stride, out + stride, stride);
                    MemoryUtil.memCopy(src + (long) c * stride, out + 2L * stride, stride);
                }
                return VertexFormat.Mode.TRIANGLES;
            }
        }
    }

    private static void ensureCapacity() {
        if (count < cmdType.length) return;
        int c = cmdType.length * 2;
        cmdType = Arrays.copyOf(cmdType, c);
        cmdState = Arrays.copyOf(cmdState, c);
        cmdBuffer = Arrays.copyOf(cmdBuffer, c);
        cmdMode = Arrays.copyOf(cmdMode, c);
        cmdOffset = Arrays.copyOf(cmdOffset, c);
        cmdVertices = Arrays.copyOf(cmdVertices, c);
    }

    private static void flush(boolean barrier) {
        if (count == 0) return;
        if (barrier) UIRenderProfiler.onBarrierFlush();
        busy = true;
        SAVED.capture();
        var lastApplied = ShaderInstanceAccessor.ldlib2$getLastAppliedShader();
        var lastAppliedSnapshot = lastApplied == null ? null : ShaderSnapshot.of(lastApplied);
        try {
            if (PLANNER.size() != count) {
                throw new IllegalStateException("UI batch planner holds " + PLANNER.size() + " draws, recorded " + count);
            }
            PLANNER.plan();
            int batches = PLANNER.batchCount();
            UIRenderProfiler.onBatchFlush(count, batches);
            if (planSink != null) {
                var sink = planSink;
                planSink = null;
                sink.accept(describePlan());
            }
            int[] batchBase = new int[batches];
            int[] batchVertices = new int[batches];
            for (var buffer : BUFFERS.values()) buffer.stagingUsed = 0;
            for (int b = 0; b < batches; b++) {
                var buffer = cmdBuffer[PLANNER.order(PLANNER.batchStart(b))];
                int stride = buffer.stride;
                batchBase[b] = buffer.stagingUsed / stride;
                int vertices = 0;
                for (int p = PLANNER.batchStart(b); p < PLANNER.batchEnd(b); p++) {
                    int i = PLANNER.order(p);
                    if (cmdBuffer[i] != buffer) throw new IllegalStateException("UI batch mixes vertex formats");
                    int bytes = cmdVertices[i] * stride;
                    MemoryUtil.memCopy(buffer.arena + cmdOffset[i], buffer.stage(bytes), bytes);
                    vertices += cmdVertices[i];
                }
                batchVertices[b] = vertices;
            }
            for (var buffer : BUFFERS.values()) {
                if (buffer.stagingUsed > 0) buffer.upload();
            }
            var window = Minecraft.getInstance().getWindow();
            for (int b = 0; b < batches; b++) {
                int first = PLANNER.order(PLANNER.batchStart(b));
                draw(cmdType[first], cmdState[first], cmdMode[first], cmdBuffer[first], batchBase[b], batchVertices[b], window);
            }
        } finally {
            try {
                SAVED.restore();
                if (lastApplied != null) {
                    lastAppliedSnapshot.restore();
                    lastApplied.apply();
                }
                SAVED.restoreTextures();
            } finally {
                for (int i = 0; i < count; i++) {
                    cmdType[i] = null;
                    cmdState[i] = null;
                    cmdBuffer[i] = null;
                }
                count = 0;
                KEY_IDS.clear();
                for (var buffer : BUFFERS.values()) buffer.arenaUsed = 0;
                PLANNER.reset(0);
                BatchState.forgetLast();
                busy = false;
            }
        }
    }

    private static void draw(RenderType type, BatchState state, VertexFormat.Mode mode, FormatBuffer buffer,
                             int baseVertex, int vertices, com.mojang.blaze3d.platform.Window window) {
        state.apply();
        type.setupRenderState();
        var shader = RenderSystem.getShader();
        if (shader != null) {
            shader.setDefaultUniforms(mode, state.modelView, state.projection, window);
            shader.apply();
            if (GlTracker.vertexArray != buffer.vao) GlStateManager._glBindVertexArray(buffer.vao);
            var indices = RenderSystem.getSequentialBuffer(mode);
            int indexCount = mode.indexCount(vertices);
            indices.bind(indexCount);
            GL32C.glDrawElementsBaseVertex(mode.asGLMode, indexCount, indices.type().asGLType, 0L, baseVertex);
            UIRenderProfiler.onDrawCall();
            shader.clear();
        }
        type.clearRenderState();
    }

    /**
     * The mesh being recorded, as {@link DrawBounds} sees it; points into the mesh's own buffer for the length of
     * one {@link DrawBounds#compute} call.
     */
    private static final class View implements DrawVertices {
        private BatchState state;
        private long src;
        private VertexFormat format;
        private VertexFormat.Mode mode;
        private int vertexCount;

        void set(BatchState state, long src, VertexFormat format, VertexFormat.Mode mode, int vertexCount) {
            this.state = state;
            this.src = src;
            this.format = format;
            this.mode = mode;
            this.vertexCount = vertexCount;
        }

        void clear() {
            state = null;
            src = 0;
            format = null;
            mode = null;
            vertexCount = 0;
        }

        private void checkValid() {
            if (format == null) throw new IllegalStateException("DrawVertices used outside DrawBounds#compute");
        }

        @Override
        public VertexFormat format() {
            checkValid();
            return format;
        }

        @Override
        public VertexFormat.Mode mode() {
            checkValid();
            return mode;
        }

        @Override
        public int vertexCount() {
            checkValid();
            return vertexCount;
        }

        @Override
        public float getFloat(int vertex, VertexFormatElement element, int component) {
            checkValid();
            if (!format.contains(element)) throw new IllegalArgumentException(element + " is not in " + format);
            if (element.type() != VertexFormatElement.Type.FLOAT) {
                throw new IllegalArgumentException(element + " is not made of floats");
            }
            Objects.checkIndex(vertex, vertexCount);
            Objects.checkIndex(component, element.count());
            return MemoryUtil.memGetFloat(src + (long) vertex * format.getVertexSize() + format.getOffset(element)
                    + 4L * component);
        }

        @Override
        public Matrix4fc toWindow() {
            checkValid();
            return state.toWindow;
        }

        @Override
        public boolean isAffine() {
            checkValid();
            return state.affine;
        }

        @Override
        public boolean vertexBounds(float[] out) {
            checkValid();
            return UIDrawBatcher.vertexBounds(state, src, format, vertexCount, out);
        }
    }

    /**
     * Vertex storage for one format: an arena that collects recorded vertices in recording order, a staging
     * area they are copied into in draw order, and the GL buffer and vertex array they are drawn from.
     */
    private static final class FormatBuffer {
        final VertexFormat format;
        final int stride;
        long arena;
        int arenaCapacity;
        int arenaUsed;
        long staging;
        int stagingCapacity;
        int stagingUsed;
        int vao = -1;
        int vbo = -1;

        FormatBuffer(VertexFormat format) {
            this.format = format;
            this.stride = format.getVertexSize();
        }

        long reserve(int bytes) {
            int need = arenaUsed + bytes;
            if (need > arenaCapacity) {
                int capacity = Math.max(need, Math.max(64 * 1024, arenaCapacity * 2));
                arena = MemoryUtil.nmemRealloc(arena, capacity);
                if (arena == 0) throw new OutOfMemoryError("UI batch vertex arena");
                arenaCapacity = capacity;
            }
            long address = arena + arenaUsed;
            arenaUsed = need;
            return address;
        }

        long stage(int bytes) {
            int need = stagingUsed + bytes;
            if (need > stagingCapacity) {
                int capacity = Math.max(need, Math.max(64 * 1024, stagingCapacity * 2));
                staging = MemoryUtil.nmemRealloc(staging, capacity);
                if (staging == 0) throw new OutOfMemoryError("UI batch staging buffer");
                stagingCapacity = capacity;
            }
            long address = staging + stagingUsed;
            stagingUsed = need;
            return address;
        }

        void upload() {
            if (vao < 0) {
                vao = GlStateManager._glGenVertexArrays();
                vbo = GlStateManager._glGenBuffers();
                GlStateManager._glBindVertexArray(vao);
                GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
                // not format.setupBufferState(): while a shader pack is on, Iris points that at wider layouts of
                // its own for some vanilla formats, except inside a buffer source flush, and replay is outside one
                var elements = format.getElements();
                for (int i = 0; i < elements.size(); i++) {
                    var element = elements.get(i);
                    GlStateManager._enableVertexAttribArray(i);
                    element.setupBufferState(i, format.getOffset(element), stride);
                }
            } else {
                GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            }
            GL15C.nglBufferData(GL15C.GL_ARRAY_BUFFER, stagingUsed, staging, GL15C.GL_STREAM_DRAW);
            UIRenderProfiler.onBufferUpload();
        }

        // replay puts back the bindings it found, so neither object is bound here
        void free() {
            if (vao >= 0) {
                GlStateManager._glDeleteVertexArrays(vao);
                GlStateManager._glDeleteBuffers(vbo);
                vao = vbo = -1;
            }
            MemoryUtil.nmemFree(arena);
            MemoryUtil.nmemFree(staging);
            arena = staging = 0;
            arenaCapacity = stagingCapacity = arenaUsed = stagingUsed = 0;
        }
    }

    /**
     * Everything a replay may change, captured before and put back after, so the code that hit the barrier
     * continues in the state it left.
     */
    private static final class Saved {
        final GlStateBackup gl = new GlStateBackup();
        int blendEquation;
        int polygonMode;
        int scissorX, scissorY, scissorW, scissorH;
        final float[] color = new float[4];
        float fogStart, fogEnd;
        final float[] fog = new float[4];
        FogShape fogShape;
        final Matrix4f textureMatrix = new Matrix4f();
        ShaderInstance shader;
        final int[] shaderTextures = new int[12];
        int activeTexture;
        final int[] textures = new int[12];
        int vertexArray;
        int arrayBuffer;

        void capture() {
            GlStateManager._backupGlState(gl);
            blendEquation = GlTracker.blendEquation;
            polygonMode = GlTracker.polygonMode;
            GlTracker.ensureScissorBox();
            scissorX = GlTracker.scissorX;
            scissorY = GlTracker.scissorY;
            scissorW = GlTracker.scissorW;
            scissorH = GlTracker.scissorH;
            System.arraycopy(RenderSystem.getShaderColor(), 0, color, 0, 4);
            fogStart = RenderSystem.getShaderFogStart();
            fogEnd = RenderSystem.getShaderFogEnd();
            System.arraycopy(RenderSystem.getShaderFogColor(), 0, fog, 0, 4);
            fogShape = RenderSystem.getShaderFogShape();
            textureMatrix.set(RenderSystem.getTextureMatrix());
            shader = RenderSystem.getShader();
            for (int i = 0; i < 12; i++) shaderTextures[i] = RenderSystem.getShaderTexture(i);
            activeTexture = GlStateManager._getActiveTexture();
            System.arraycopy(GlTracker.textures, 0, textures, 0, 12);
            vertexArray = GlTracker.vertexArray();
            arrayBuffer = GlTracker.arrayBuffer();
        }

        void restore() {
            GlStateManager._restoreGlState(gl);
            if (GlTracker.blendEquation != blendEquation) GlStateManager._blendEquation(blendEquation);
            if (GlTracker.polygonMode != polygonMode) GlStateManager._polygonMode(1032, polygonMode);
            GlTracker.scissorBox(scissorX, scissorY, scissorW, scissorH);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
            RenderSystem.setShaderFogShape(fogShape);
            if (!RenderSystem.getTextureMatrix().equals(textureMatrix)) RenderSystem.setTextureMatrix(textureMatrix);
            var previous = shader;
            if (RenderSystem.getShader() != previous) RenderSystem.setShader(() -> previous);
            shader = null;
            for (int i = 0; i < 12; i++) {
                if (RenderSystem.getShaderTexture(i) != shaderTextures[i]) RenderSystem.setShaderTexture(i, shaderTextures[i]);
            }
            GlStateManager._glBindVertexArray(vertexArray);
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, arrayBuffer);
            BufferUploader.invalidate();
        }

        void restoreTextures() {
            for (int i = 0; i < 12; i++) {
                int texture = Math.max(0, textures[i]);
                if (GlTracker.textures[i] != textures[i] && GlTracker.textures[i] != texture) {
                    GlStateManager._activeTexture(33984 + i);
                    GlStateManager._bindTexture(texture);
                }
            }
            GlStateManager._activeTexture(activeTexture);
        }
    }

    /**
     * The uniform values and samplers of one shader, for code that set them up and then hit a barrier before
     * drawing with them.
     */
    private record ShaderSnapshot(ShaderInstance shader, Uniform[] uniforms, int[][] ints, float[][] floats,
                                  Map<String, Object> samplers) {
        static ShaderSnapshot of(ShaderInstance shader) {
            var map = ((ShaderInstanceAccessor) shader).getUniformMap();
            var uniforms = map.values().toArray(Uniform[]::new);
            int[][] ints = new int[uniforms.length][];
            float[][] floats = new float[uniforms.length][];
            for (int i = 0; i < uniforms.length; i++) {
                IntBuffer ib = uniforms[i].getIntBuffer();
                if (ib != null) {
                    ints[i] = new int[ib.capacity()];
                    ib.get(0, ints[i]);
                }
                FloatBuffer fb = uniforms[i].getFloatBuffer();
                if (fb != null) {
                    floats[i] = new float[fb.capacity()];
                    fb.get(0, floats[i]);
                }
            }
            return new ShaderSnapshot(shader, uniforms, ints, floats,
                    new HashMap<>(((ShaderInstanceAccessor) shader).getSamplerMap()));
        }

        void restore() {
            for (int i = 0; i < uniforms.length; i++) {
                if (ints[i] != null) uniforms[i].getIntBuffer().put(0, ints[i]);
                if (floats[i] != null) uniforms[i].getFloatBuffer().put(0, floats[i]);
                ((UniformAccessor) uniforms[i]).ldlib2$markDirty();
            }
            var map = ((ShaderInstanceAccessor) shader).getSamplerMap();
            map.clear();
            map.putAll(samplers);
        }
    }
}
