package com.lowdragmc.lowdraglib2.gui.texture.renderstate;

import com.lowdragmc.lowdraglib2.client.shader.LDLibShaders;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.BufferBuilderAccessor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.ElementArea;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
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
        // the shader's shape is a whole number of eighths
        float overX = Math.max(0, encode(width / 2) / FIXED_POINT - width / 2);
        float overY = Math.max(0, encode(height / 2) / FIXED_POINT - height / 2);
        return ElementArea.of(x - overX, y - overY, x + width + overX, y + height + overY, FADE, pose, scissorArea);
    }

    private static short encode(float value) {
        return (short) Math.round(value * FIXED_POINT);
    }

    @Override
    public void buildVertices(VertexConsumer vertexConsumer) {
        float halfW = width / 2f;
        float halfH = height / 2f;
        // the quad, which the shape sits inside of with a margin all round (see AA_MARGIN), in shape-local space
        float qx = halfW + AA_MARGIN, qy = halfH + AA_MARGIN;
        float cx = x + halfW, cy = y + halfH;

        short hws = encode(halfW), hhs = encode(halfH), bs = encode(border);
        short rTL = encode(radiusTL), rTR = encode(radiusTR), rBR = encode(radiusBR), rBL = encode(radiusBL);

        // Emit 4 vertices: TL, BL, BR, TR (standard quad winding)
        emitVertex(vertexConsumer, cx, cy, -qx, -qy, hws, hhs, bs, rTL, rTR, rBR, rBL);
        emitVertex(vertexConsumer, cx, cy, -qx,  qy, hws, hhs, bs, rTL, rTR, rBR, rBL);
        emitVertex(vertexConsumer, cx, cy,  qx,  qy, hws, hhs, bs, rTL, rTR, rBR, rBL);
        emitVertex(vertexConsumer, cx, cy,  qx, -qy, hws, hhs, bs, rTL, rTR, rBR, rBL);
    }

    /**
     * @param lx the vertex's position relative to the shape's centre, carried to the shader in UV0. The shader can't
     *           work it out from {@code gl_VertexID}: the 26.2 GUI packs every draw into one shared buffer and draws
     *           each with a per-frame baseVertex, so the vertex index isn't the corner index.
     */
    private void emitVertex(VertexConsumer vc, float cx, float cy, float lx, float ly,
                            short hws, short hhs, short bs,
                            short rTL, short rTR, short rBR, short rBL) {
        vc.addVertexWith2DPose(this.pose, cx + lx, cy + ly).setColor(this.color).setUv(lx, ly);
        if (vc instanceof BufferBuilderAccessor accessor) {
            // 26.2: BufferBuilder only knows the 7 standard element names, so custom attributes are
            // written directly at vertexPointer + element.offset() (offsets resolved by name).
            long base = accessor.getVertexPointer();
            if (base != -1L) {
                long i = base + LDLibShaders.RECT_PARAMS_OFFSET;
                MemoryUtil.memPutShort(i, hws);
                MemoryUtil.memPutShort(i + 2L, hhs);
                MemoryUtil.memPutShort(i + 4L, bs);
                MemoryUtil.memPutShort(i + 6L, (short) 0);
                long j = base + LDLibShaders.RECT_RADIUS_OFFSET;
                MemoryUtil.memPutShort(j, rTL);
                MemoryUtil.memPutShort(j + 2L, rTR);
                MemoryUtil.memPutShort(j + 4L, rBR);
                MemoryUtil.memPutShort(j + 6L, rBL);
            }
        }
    }
}
