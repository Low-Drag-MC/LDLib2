package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.shader.LDLibRenderTypes;
import com.lowdragmc.lowdraglib2.client.shader.LDLibShaders;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;

/**
 * {@code SpriteTexture} as it drew before UI batching covered tiled sprites: the tiled center an immediate draw of
 * the {@code sprite_blit} shader, with the UV bounds and wrap mode in uniforms. Kept only as the reference the
 * batched sprite is compared against, and as a third-party style draw with a shader of its own.
 */
final class LegacySpriteTexture extends SpriteTexture {
    static LegacySpriteTexture of(SpriteTexture texture) {
        var legacy = new LegacySpriteTexture();
        legacy.setImageLocation(texture.getImageLocation())
                .setSprite(texture.spritePosition.getX(), texture.spritePosition.getY(),
                        texture.spriteSize.getWidth(), texture.spriteSize.getHeight())
                .setBorder(texture.borderLT.getX(), texture.borderLT.getY(), texture.borderRB.getX(),
                        texture.borderRB.getY())
                .setColor(texture.color)
                .setWrapMode(texture.wrapMode);
        return legacy;
    }

    @Override
    public LegacySpriteTexture copy() {
        var copied = of(this);
        copied.copyTransform(this);
        return copied;
    }

    @Override
    protected void drawInternal(GuiGraphics graphics, float mouseX, float mouseY, float x, float y, float width,
                                float height, float partialTicks) {
        if (width <= 0 || height <= 0) {
            return;
        }
        var poseStack = graphics.pose();

        var imageSize = getImageSize();
        var spriteSize = this.spriteSize;
        if (spriteSize.getWidth() <= 0 || spriteSize.getHeight() <= 0) {
            spriteSize = imageSize;
        }
        float uStart = spritePosition.getX() * 1f / imageSize.getWidth();
        float vStart = spritePosition.getY() * 1f / imageSize.getHeight();
        float uEnd = (spritePosition.getX() * 1f + spriteSize.getWidth()) / imageSize.getWidth();
        float vEnd = (spritePosition.getY() * 1f + spriteSize.getHeight()) / imageSize.getHeight();

        float borderLeft = borderLT.getX();
        float borderRight = borderRB.getX();
        float borderTop = borderLT.getY();
        float borderBottom = borderRB.getY();
        float hSum = borderLeft + borderRight;
        if (hSum > spriteSize.getWidth() && hSum > 0) {
            float s = spriteSize.getWidth() / hSum;
            borderLeft *= s;
            borderRight *= s;
        }
        float vSum = borderTop + borderBottom;
        if (vSum > spriteSize.getHeight() && vSum > 0) {
            float s = spriteSize.getHeight() / vSum;
            borderTop *= s;
            borderBottom *= s;
        }

        float centerWidth = width - borderLeft - borderRight;
        float centerHeight = height - borderTop - borderBottom;

        float uCenterStart = uStart + borderLeft / imageSize.getWidth();
        float uCenterEnd = uEnd - borderRight / imageSize.getWidth();
        float vCenterStart = vStart + borderTop / imageSize.getHeight();
        float vCenterEnd = vEnd - borderBottom / imageSize.getHeight();

        var matrix = poseStack.last().pose();
        var buffer = graphics.bufferSource().getBuffer(LDLibRenderTypes.guiTexture(getImageLocation()));
        RenderSystem.disableDepthTest();

        if (borderLeft > 0 && borderTop > 0) {
            drawQuad(buffer, matrix, x, y, borderLeft, borderTop,
                    uStart, vStart, uCenterStart, vCenterStart, color);
        }
        if (borderRight > 0 && borderTop > 0) {
            drawQuad(buffer, matrix, x + width - borderRight, y, borderRight, borderTop,
                    uCenterEnd, vStart, uEnd, vCenterStart, color);
        }
        if (borderLeft > 0 && borderBottom > 0) {
            drawQuad(buffer, matrix, x, y + height - borderBottom, borderLeft, borderBottom,
                    uStart, vCenterEnd, uCenterStart, vEnd, color);
        }
        if (borderRight > 0 && borderBottom > 0) {
            drawQuad(buffer, matrix, x + width - borderRight, y + height - borderBottom, borderRight, borderBottom,
                    uCenterEnd, vCenterEnd, uEnd, vEnd, color);
        }

        if (centerWidth > 0) {
            if (borderTop > 0) {
                drawQuad(buffer, matrix, x + borderLeft, y, centerWidth, borderTop,
                        uCenterStart, vStart, uCenterEnd, vCenterStart, color);
            }
            if (borderBottom > 0) {
                drawQuad(buffer, matrix, x + borderLeft, y + height - borderBottom, centerWidth, borderBottom,
                        uCenterStart, vCenterEnd, uCenterEnd, vEnd, color);
            }
        }
        if (centerHeight > 0) {
            if (borderLeft > 0) {
                drawQuad(buffer, matrix, x, y + borderTop, borderLeft, centerHeight,
                        uStart, vCenterStart, uCenterStart, vCenterEnd, color);
            }
            if (borderRight > 0) {
                drawQuad(buffer, matrix, x + width - borderRight, y + borderTop, borderRight, centerHeight,
                        uCenterEnd, vCenterStart, uEnd, vCenterEnd, color);
            }
        }

        if (centerWidth > 0 && centerHeight > 0) {
            if (wrapMode == WrapMode.CLAMP) {
                drawQuad(buffer, matrix, x + borderLeft, y + borderTop, centerWidth, centerHeight,
                        uCenterStart, vCenterStart, uCenterEnd, vCenterEnd, color);
            } else {
                graphics.flush();

                var centerSpriteWidth = spriteSize.getWidth() - borderLeft - borderRight;
                var centerSpriteHeight = spriteSize.getHeight() - borderTop - borderBottom;
                if (centerSpriteHeight <= 0 || centerSpriteWidth <= 0) {
                    return;
                }

                RenderSystem.setShader(LDLibShaders::getSpriteBlitShader);
                RenderSystem.setShaderTexture(0, getImageLocation());
                var buffer2 = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                var shader = LDLibShaders.getSpriteBlitShader();
                shader.safeGetUniform("UVBounds").set(uCenterStart, vCenterStart, uCenterEnd, vCenterEnd);
                shader.safeGetUniform("WrapMode").set(wrapMode.ordinal());

                var u1 = centerWidth / centerSpriteWidth * (uCenterEnd - uCenterStart) + uCenterStart;
                var v1 = centerHeight / centerSpriteHeight * (vCenterEnd - vCenterStart) + vCenterStart;
                drawQuad(buffer2, matrix, x + borderLeft, y + borderTop, centerWidth, centerHeight,
                        uCenterStart, vCenterStart, u1, v1, color);

                var bufferData = buffer2.build();
                if (bufferData != null) {
                    BufferUploader.drawWithShader(bufferData);
                }
            }
        }
    }

    private static void drawQuad(VertexConsumer buffer, Matrix4f matrix, float x, float y, float w, float h,
                                 float u1, float v1, float u2, float v2, int color) {
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        float a = (color >> 24 & 255) / 255.0F;

        buffer.addVertex(matrix, x, y + h, 0).setUv(u1, v2).setColor(r, g, b, a);
        buffer.addVertex(matrix, x + w, y + h, 0).setUv(u2, v2).setColor(r, g, b, a);
        buffer.addVertex(matrix, x + w, y, 0).setUv(u2, v1).setColor(r, g, b, a);
        buffer.addVertex(matrix, x, y, 0).setUv(u1, v1).setColor(r, g, b, a);
    }
}
