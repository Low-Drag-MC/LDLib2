package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.shader.LDLibShaders;
import com.lowdragmc.lowdraglib2.gui.texture.TransformTexture;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.utils.ColorUtils;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector4f;

/**
 * {@code SDFRectTexture} as it drew before UI batching: one immediate draw per rect, the shape in uniforms of the
 * {@code sdf_rect} shader. Kept only as the reference the batched rect is compared against.
 */
final class LegacySdfRectTexture extends TransformTexture {
    private static final float AA_MARGIN = 1f;

    private final Vector4f radius;
    private final float stroke;
    private final int color;
    private final int borderColor;

    LegacySdfRectTexture(int color, int borderColor, float stroke, Vector4f radius) {
        this.color = color;
        this.borderColor = borderColor;
        this.stroke = stroke;
        this.radius = radius;
    }

    @Override
    protected void drawInternal(GuiGraphics graphics, float mouseX, float mouseY, float x, float y, float width,
                                float height, float partialTicks) {
        draw(graphics, x, y, width, height, ColorUtils.toVector4f(color), ColorUtils.toVector4f(borderColor));
    }

    @Override
    protected void drawInternal(GUIContext context, float x, float y, float width, float height) {
        if (context.elementColor == -1) {
            draw(context.graphics, x, y, width, height, ColorUtils.toVector4f(color), ColorUtils.toVector4f(borderColor));
        } else {
            draw(context.graphics, x, y, width, height,
                    ColorUtils.toVector4f(ColorUtils.mulColor(color, context.elementColor)),
                    ColorUtils.toVector4f(ColorUtils.mulColor(borderColor, context.elementColor)));
        }
    }

    private void draw(GuiGraphics graphics, float x, float y, float width, float height, Vector4f fillVec,
                      Vector4f borderVec) {
        graphics.flush();
        var halfWidth = width / 2f;
        var halfHeight = height / 2f;

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + halfWidth, y + halfHeight, 0);
        var mat = pose.last().pose();

        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(mat);
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
        );
        RenderSystem.disableDepthTest();

        RenderSystem.setShader(LDLibShaders::getSDFRect);
        var shader = LDLibShaders.getSDFRect();
        shader.safeGetUniform("Radius").set(radius);
        shader.safeGetUniform("HalfSize").set(halfWidth, halfHeight);
        shader.safeGetUniform("FillColor").set(fillVec);
        shader.safeGetUniform("Border").set(stroke);
        if (stroke > 0) {
            shader.safeGetUniform("BorderColor").set(borderVec);
        }

        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        var quadHalfWidth = halfWidth + AA_MARGIN;
        var quadHalfHeight = halfHeight + AA_MARGIN;
        buffer.addVertex(-quadHalfWidth, quadHalfHeight, 0);
        buffer.addVertex(quadHalfWidth, quadHalfHeight, 0);
        buffer.addVertex(quadHalfWidth, -quadHalfHeight, 0);
        buffer.addVertex(-quadHalfWidth, -quadHalfHeight, 0);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.defaultBlendFunc();

        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        pose.popPose();
    }
}
