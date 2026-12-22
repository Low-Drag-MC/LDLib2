package com.lowdragmc.lowdraglib2.gui.texture.renderstate;

import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture.WrapMode;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.ElementArea;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * A nine-slice sprite with a stretched or tiled centre, corners, edges and tiles all in one element. As elements of
 * their own each would cost the render state a search for its layer, among every element already there, and touching
 * pieces, whose bounds round out to overlap, would stack layers.
 *
 * @param u0         the sprite's outer texture coordinates, with {@code v0}, {@code u1} and {@code v1}
 * @param centerU0   those of its centre, with {@code centerV0}, {@code centerU1} and {@code centerV1}
 * @param tileWidth  a tile's size, with {@code tileHeight}; unused by {@link WrapMode#CLAMP}, and no centre is drawn
 *                   in the other modes when either is not positive
 */
public record FloatSpriteRenderState(
    RenderPipeline pipeline,
    TextureSetup textureSetup,
    Matrix3x2f pose,
    float x, float y, float width, float height,
    float borderLeft, float borderTop, float borderRight, float borderBottom,
    float u0, float v0, float u1, float v1,
    float centerU0, float centerV0, float centerU1, float centerV1,
    WrapMode wrapMode,
    float tileWidth, float tileHeight,
    int color,
    @Nullable ScreenRectangle scissorArea,
    @Nullable ScreenRectangle bounds
) implements GuiElementRenderState {

    public FloatSpriteRenderState(
        RenderPipeline pipeline,
        TextureSetup textureSetup,
        Matrix3x2f pose,
        float x, float y, float width, float height,
        float borderLeft, float borderTop, float borderRight, float borderBottom,
        float u0, float v0, float u1, float v1,
        float centerU0, float centerV0, float centerU1, float centerV1,
        WrapMode wrapMode,
        float tileWidth, float tileHeight,
        int color,
        @Nullable ScreenRectangle scissorArea
    ) {
        // corners reach past a sprite drawn smaller than its borders
        var area = ElementArea.of(Math.min(x, x + width - borderRight), Math.min(y, y + height - borderBottom),
                Math.max(x + width, x + borderLeft), Math.max(y + height, y + borderTop), pose, scissorArea);
        this(pipeline, textureSetup, pose, x, y, width, height, borderLeft, borderTop, borderRight, borderBottom,
                u0, v0, u1, v1, centerU0, centerV0, centerU1, centerV1, wrapMode, tileWidth, tileHeight, color,
                area.scissor(), area.bounds());
    }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        float right = x + width - borderRight, bottom = y + height - borderBottom;
        float centerX = x + borderLeft, centerY = y + borderTop;
        float centerWidth = width - borderLeft - borderRight, centerHeight = height - borderTop - borderBottom;

        quad(consumer, x, y, borderLeft, borderTop, u0, v0, centerU0, centerV0);
        quad(consumer, right, y, borderRight, borderTop, centerU1, v0, u1, centerV0);
        quad(consumer, x, bottom, borderLeft, borderBottom, u0, centerV1, centerU0, v1);
        quad(consumer, right, bottom, borderRight, borderBottom, centerU1, centerV1, u1, v1);

        quad(consumer, centerX, y, centerWidth, borderTop, centerU0, v0, centerU1, centerV0);
        quad(consumer, centerX, bottom, centerWidth, borderBottom, centerU0, centerV1, centerU1, v1);
        quad(consumer, x, centerY, borderLeft, centerHeight, u0, centerV0, centerU0, centerV1);
        quad(consumer, right, centerY, borderRight, centerHeight, centerU1, centerV0, u1, centerV1);

        if (wrapMode == WrapMode.CLAMP) {
            quad(consumer, centerX, centerY, centerWidth, centerHeight, centerU0, centerV0, centerU1, centerV1);
        } else if (tileWidth > 0 && tileHeight > 0) {
            tiles(consumer, centerX, centerY, centerWidth, centerHeight);
        }
    }

    private void tiles(VertexConsumer consumer, float centerX, float centerY, float centerWidth, float centerHeight) {
        boolean mirrored = wrapMode == WrapMode.MIRRORED_REPEAT;
        float du = centerU1 - centerU0, dv = centerV1 - centerV0;
        boolean flipY = false;
        for (float remainY = centerHeight; remainY > 0; remainY -= tileHeight, flipY = mirrored && !flipY) {
            float h = Math.min(tileHeight, remainY);
            float tileV0 = flipY ? centerV1 : centerV0;
            float tileV1 = flipY ? centerV1 - h / tileHeight * dv : centerV0 + h / tileHeight * dv;
            boolean flipX = false;
            for (float remainX = centerWidth; remainX > 0; remainX -= tileWidth, flipX = mirrored && !flipX) {
                float w = Math.min(tileWidth, remainX);
                float tileU0 = flipX ? centerU1 : centerU0;
                float tileU1 = flipX ? centerU1 - w / tileWidth * du : centerU0 + w / tileWidth * du;
                quad(consumer, centerX + centerWidth - remainX, centerY + centerHeight - remainY, w, h,
                        tileU0, tileV0, tileU1, tileV1);
            }
        }
    }

    private void quad(VertexConsumer consumer, float x, float y, float width, float height,
                      float u0, float v0, float u1, float v1) {
        if (width <= 0 || height <= 0) return;
        consumer.addVertexWith2DPose(pose, x, y).setUv(u0, v0).setColor(color);
        consumer.addVertexWith2DPose(pose, x, y + height).setUv(u0, v1).setColor(color);
        consumer.addVertexWith2DPose(pose, x + width, y + height).setUv(u1, v1).setColor(color);
        consumer.addVertexWith2DPose(pose, x + width, y).setUv(u1, v0).setColor(color);
    }
}
