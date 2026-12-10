package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.DrawBounds;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.DrawVertices;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIBatching;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.RenderType;

import java.util.ArrayList;
import java.util.List;

/**
 * Render types the way another mod would declare its own: built from vanilla shards, either left alone or marked
 * through the public {@link UIBatching} API, with and without bounds of their own; the lazy type's bounds claim to
 * know but write nothing. The padded type's bounds also check what {@link DrawVertices} hands them against its
 * contract.
 */
final class ThirdPartyRenderTypes extends RenderType {
    static final RenderType UNMARKED = guiLike("ldlib2_test_unmarked");
    static final RenderType MARKED = UIBatching.batchable(guiLike("ldlib2_test_marked"));
    static final RenderType UNBOUNDED = UIBatching.batchable(guiLike("ldlib2_test_unbounded"), (draw, out) -> false);
    static final RenderType PADDED = UIBatching.batchable(guiLike("ldlib2_test_padded"), padded(3));
    static final RenderType LAZY = UIBatching.batchable(guiLike("ldlib2_test_lazy"), (draw, out) -> true);

    static final List<String> PROBLEMS = new ArrayList<>();
    static int probes;
    static DrawVertices kept;

    private ThirdPartyRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                                  boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState,
                                  Runnable clearState) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
    }

    private static RenderType guiLike(String name) {
        return create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_GUI_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .createCompositeState(false));
    }

    private static DrawBounds padded(float pixels) {
        return (draw, out) -> {
            probe(draw);
            if (!draw.vertexBounds(out)) return false;
            out[0] -= pixels;
            out[1] -= pixels;
            out[2] += pixels;
            out[3] += pixels;
            return true;
        };
    }

    /** @return {@code true} if reading {@link #kept} outside the call that received it fails as documented */
    static boolean keptViewRefused() {
        try {
            kept.vertexCount();
            return false;
        } catch (IllegalStateException expected) {
            return true;
        }
    }

    private static void probe(DrawVertices draw) {
        probes++;
        kept = draw;
        int count = draw.vertexCount();
        expect(draw.format() == DefaultVertexFormat.POSITION_COLOR, "format " + draw.format());
        expect(draw.mode() == VertexFormat.Mode.QUADS, "mode " + draw.mode());
        expect(count > 0 && count % 4 == 0, "vertex count " + count);
        expect(draw.isAffine(), "a GUI draw is affine");

        var m = draw.toWindow();
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int v = 0; v < count; v++) {
            float x = draw.getFloat(v, VertexFormatElement.POSITION, 0);
            float y = draw.getFloat(v, VertexFormatElement.POSITION, 1);
            float z = draw.getFloat(v, VertexFormatElement.POSITION, 2);
            float wx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
            float wy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
            minX = Math.min(minX, wx);
            minY = Math.min(minY, wy);
            maxX = Math.max(maxX, wx);
            maxY = Math.max(maxY, wy);
        }
        float[] bounds = new float[4];
        expect(draw.vertexBounds(bounds), "vertexBounds of a GUI quad");
        expect(Math.abs(bounds[0] - minX) < 1e-3f && Math.abs(bounds[1] - minY) < 1e-3f
                        && Math.abs(bounds[2] - maxX) < 1e-3f && Math.abs(bounds[3] - maxY) < 1e-3f,
                "vertexBounds [%s, %s, %s, %s] vs positions [%s, %s, %s, %s]".formatted(bounds[0], bounds[1],
                        bounds[2], bounds[3], minX, minY, maxX, maxY));

        expectThrows(IllegalArgumentException.class, () -> draw.getFloat(0, VertexFormatElement.UV0, 0),
                "an element the format lacks");
        expectThrows(IllegalArgumentException.class, () -> draw.getFloat(0, VertexFormatElement.COLOR, 0),
                "an element made of bytes");
        expectThrows(IndexOutOfBoundsException.class, () -> draw.getFloat(count, VertexFormatElement.POSITION, 0),
                "a vertex past the end");
        expectThrows(IndexOutOfBoundsException.class, () -> draw.getFloat(0, VertexFormatElement.POSITION, 3),
                "a component past the element");
    }

    private static void expect(boolean condition, String what) {
        if (!condition) PROBLEMS.add(what);
    }

    private static void expectThrows(Class<? extends RuntimeException> type, Runnable read, String what) {
        try {
            read.run();
            PROBLEMS.add(what + ": no " + type.getSimpleName());
        } catch (RuntimeException e) {
            if (!type.isInstance(e)) PROBLEMS.add(what + ": " + e);
        }
    }
}
