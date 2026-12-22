package com.lowdragmc.lowdraglib2.gui.texture.renderstate;

import com.lowdragmc.lowdraglib2.client.shader.LDLibShaders;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.BufferBuilderAccessor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.ElementArea;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public record FloatRoundedRectRenderState(
    RenderPipeline pipeline,
    TextureSetup textureSetup,
    Matrix3x2f pose,
    float x, float y, float width, float height,
    float radiusTL, float radiusTR, float radiusBR, float radiusBL,
    int color,
    float border,
    @Nullable ScreenRectangle scissorArea,
    @Nullable ScreenRectangle bounds
) implements GuiElementRenderState {
    /**
     * How far the quad reaches past the shape, in the same units as the rect: the anti-aliased edge fades out across
     * the outline, so without it the outer half of that fade has no pixels to land on and the edge comes out hard.
     */
    private static final float AA_MARGIN = 1f;
    /**
     * How many pixels past the outline the edge is still visible: {@code rounded_rect.fsh} fades it over 0.75 times the
     * change of the distance from pixel to pixel, which along both axes adds up to sqrt(2) around a sharp corner.
     */
    private static final float FADE = 1.07f;
    private static final float FIXED_POINT = 8;

    public FloatRoundedRectRenderState(
        RenderPipeline pipeline,
        TextureSetup textureSetup,
        Matrix3x2f pose,
        float x, float y, float width, float height,
        float radiusTL, float radiusTR, float radiusBR, float radiusBL,
        int color,
        float border,
        @Nullable ScreenRectangle scissorArea
    ) {
        var area = area(x, y, width, height, pose, scissorArea);
        this(pipeline, textureSetup, pose, x, y, width, height,
                radiusTL, radiusTR, radiusBR, radiusBL, color, border, area.scissor(), area.bounds());
    }

    /** What of the quad is visible: the shape and the outer half of its edge's fade, not the whole margin. */
    private static ElementArea area(float x, float y, float width, float height, Matrix3x2fc pose,
                                    @Nullable ScreenRectangle scissorArea) {
        // the shader's shape is a whole number of eighths, stretched over the quad with its margin
        float halfWidth = width / 2, halfHeight = height / 2;
        float shapeX = encode(halfWidth) / FIXED_POINT, shapeY = encode(halfHeight) / FIXED_POINT;
        float overX = Math.max(0, shapeX * (halfWidth + AA_MARGIN) / (shapeX + AA_MARGIN) - halfWidth);
        float overY = Math.max(0, shapeY * (halfHeight + AA_MARGIN) / (shapeY + AA_MARGIN) - halfHeight);
        return ElementArea.of(x - overX, y - overY, x + width + overX, y + height + overY, FADE, pose, scissorArea);
    }

    private static short encode(float value) {
        return (short) Math.round(value * FIXED_POINT);
    }

    @Override
    public void buildVertices(VertexConsumer vertexConsumer) {
        // the quad, which the shape sits inside of with a margin all round (see AA_MARGIN)
        float x0 = x - AA_MARGIN, y0 = y - AA_MARGIN, x1 = x + width + AA_MARGIN, y1 = y + height + AA_MARGIN;
        float halfW = width / 2f;
        float halfH = height / 2f;

        short hws = encode(halfW), hhs = encode(halfH), bs = encode(border), ms = encode(AA_MARGIN);
        short rTL = encode(radiusTL), rTR = encode(radiusTR), rBR = encode(radiusBR), rBL = encode(radiusBL);

        // Emit 4 vertices: TL, BL, BR, TR (standard quad winding)
        emitVertex(vertexConsumer, x0, y0, hws, hhs, bs, ms, rTL, rTR, rBR, rBL);
        emitVertex(vertexConsumer, x0, y1, hws, hhs, bs, ms, rTL, rTR, rBR, rBL);
        emitVertex(vertexConsumer, x1, y1, hws, hhs, bs, ms, rTL, rTR, rBR, rBL);
        emitVertex(vertexConsumer, x1, y0, hws, hhs, bs, ms, rTL, rTR, rBR, rBL);
    }

    private void emitVertex(VertexConsumer vc, float px, float py,
                            short hws, short hhs, short bs, short ms,
                            short rTL, short rTR, short rBR, short rBL) {
        vc.addVertexWith2DPose(this.pose, px, py).setColor(this.color);
        if (vc instanceof BufferBuilderAccessor accessor) {
            long i = accessor.invokeBeginElement(LDLibShaders.RECT_PARAMS);
            if (i != -1L) {
                MemoryUtil.memPutShort(i, hws);
                MemoryUtil.memPutShort(i + 2L, hhs);
                MemoryUtil.memPutShort(i + 4L, bs);
                MemoryUtil.memPutShort(i + 6L, ms);
            }
            long j = accessor.invokeBeginElement(LDLibShaders.RECT_RADIUS);
            if (j != -1L) {
                MemoryUtil.memPutShort(j, rTL);
                MemoryUtil.memPutShort(j + 2L, rTR);
                MemoryUtil.memPutShort(j + 4L, rBR);
                MemoryUtil.memPutShort(j + 6L, rBL);
            }
        }
    }
}
