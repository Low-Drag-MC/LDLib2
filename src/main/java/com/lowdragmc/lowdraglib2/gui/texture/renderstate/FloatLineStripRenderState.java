package com.lowdragmc.lowdraglib2.gui.texture.renderstate;

import com.lowdragmc.lowdraglib2.client.utils.RenderBufferUtils;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.ElementArea;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A line through any number of points, as quads or as one triangle strip, whichever the pipeline takes. Strips cost a
 * draw each, quads share one.
 */
public record FloatLineStripRenderState(
        RenderPipeline pipeline,
        TextureSetup textureSetup,
        Matrix3x2fc pose,
        List<Vector2f> points,
        int colorStart,
        int colorEnd,
        float halfWidth,
        boolean textured,
        @Nullable ScreenRectangle scissorArea,
        @Nullable ScreenRectangle bounds
) implements GuiElementRenderState {
    public FloatLineStripRenderState(
            RenderPipeline pipeline,
            TextureSetup textureSetup,
            Matrix3x2fc pose,
            List<Vector2f> points,
            int colorStart,
            int colorEnd,
            float halfWidth,
            boolean textured,
            @Nullable ScreenRectangle scissorArea
    ) {
        var area = area(points, halfWidth, pose, scissorArea);
        this(
                pipeline,
                textureSetup,
                pose,
                copyPoints(points),
                colorStart,
                colorEnd,
                halfWidth,
                textured,
                area == null ? scissorArea : area.scissor(),
                area == null ? null : area.bounds()
        );
    }

    public FloatLineStripRenderState {
        points = copyPoints(points);
    }

    @Override
    public void buildVertices(@NotNull VertexConsumer vertexConsumer) {
        if (pipeline.getPrimitiveTopology() == PrimitiveTopology.QUADS) {
            if (textured) {
                RenderBufferUtils.drawColorTexLineQuads(pose, vertexConsumer, points, colorStart, colorEnd, halfWidth);
            } else {
                RenderBufferUtils.drawColorLineQuads(pose, vertexConsumer, points, colorStart, colorEnd, halfWidth);
            }
        } else if (textured) {
            RenderBufferUtils.drawColorTexLines(pose, vertexConsumer, points, colorStart, colorEnd, halfWidth, true);
        } else {
            RenderBufferUtils.drawColorLines(pose, vertexConsumer, points, colorStart, colorEnd, halfWidth, true);
        }
    }

    private static List<Vector2f> copyPoints(List<Vector2f> points) {
        var copied = new ArrayList<Vector2f>(points.size());
        for (var point : points) {
            copied.add(new Vector2f(point));
        }
        return List.copyOf(copied);
    }

    private static @Nullable ElementArea area(
            List<Vector2f> points,
            float halfWidth,
            Matrix3x2fc pose,
            @Nullable ScreenRectangle scissorArea
    ) {
        if (points.size() < 2) {
            return null;
        }
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (var point : points) {
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            maxX = Math.max(maxX, point.x);
            maxY = Math.max(maxY, point.y);
        }
        return ElementArea.of(minX - halfWidth, minY - halfWidth, maxX + halfWidth, maxY + halfWidth, pose, scissorArea);
    }
}
