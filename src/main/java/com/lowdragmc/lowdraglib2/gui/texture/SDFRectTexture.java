package com.lowdragmc.lowdraglib2.gui.texture;

import com.lowdragmc.lowdraglib2.client.shader.LDLibRenderTypes;
import com.lowdragmc.lowdraglib2.client.shader.LDLibShaders;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigColor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigNumber;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigSetter;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.BufferBuilderAccessor;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.utils.ColorUtils;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

@KJSBindings
@LDLRegisterClient(name = "sdf_rect_texture", registry = "ldlib2:gui_texture")
@Accessors(chain = true)
public class SDFRectTexture extends TransformTexture {
    private static final float AA_MARGIN = 1f;

    @Getter
    @Configurable
    @ConfigNumber(range = {0f, Float.MAX_VALUE}, wheel = 1)
    private Vector4f radius = new Vector4f(0, 0, 0, 0);
    @Getter @Setter
    @Configurable
    @ConfigNumber(range = {0f, Float.MAX_VALUE}, wheel = 1)
    private float stroke = 0;
    @Getter
    @Configurable
    @ConfigColor
    private int color = 0xFFFFFFFF;
    @Getter
    @Configurable
    @ConfigColor
    private int borderColor = 0xff000000;
    // runtime
    private Vector4f colorVec4 = ColorUtils.toVector4f(color);
    private Vector4f borderColorVec4 = ColorUtils.toVector4f(borderColor);

    public static SDFRectTexture of(int color) {
        return new SDFRectTexture().setColor(color);
    }

    @Override
    @ConfigSetter(field = "color")
    public SDFRectTexture setColor(int color) {
        this.color = color;
        this.colorVec4 = ColorUtils.toVector4f(color);
        return this;
    }

    @ConfigSetter(field = "borderColor")
    public SDFRectTexture setBorderColor(int borderColor) {
        this.borderColor = borderColor;
        this.borderColorVec4 = ColorUtils.toVector4f(borderColor);
        return this;
    }

    public SDFRectTexture setRadius(float radius) {
        return setRadius(new Vector4f(radius));
    }

    public SDFRectTexture setRadius(Vector4f radius) {
        this.radius = radius;
        return this;
    }

    @Override
    public SDFRectTexture copy() {
        var copied = new SDFRectTexture();
        copied.setRadius(new Vector4f(radius));
        copied.setStroke(stroke);
        copied.setColor(color);
        copied.setBorderColor(borderColor);
        copied.copyTransform(this);
        return copied;
    }

    @Override
    public IGuiTexture interpolate(IGuiTexture other, float lerp) {
        if (other.getRawTexture() instanceof SDFRectTexture sdfRect) {
            var blended = new SDFRectTexture();
            blended.setRadius(new Vector4f(radius).lerp(sdfRect.getRadius(), lerp));
            blended.setStroke((1 - lerp) * stroke + sdfRect.stroke * lerp);
            blended.setColor(ColorUtils.blendOklabColor(color, sdfRect.color, lerp));
            blended.setBorderColor(ColorUtils.blendOklabColor(borderColor, sdfRect.borderColor, lerp));
            blended.copyTransform(Transform2D.interpolate(getTransform2D(), sdfRect.getTransform2D(), lerp));
            return blended;
        }
        return super.interpolate(other, lerp);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void drawInternal(GuiGraphics graphics, float mouseX, float mouseY, float x, float y, float width, float height, float partialTicks) {
        drawInternalWithColorVecs(graphics, x, y, width, height, colorVec4, borderColorVec4);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void drawInternal(GUIContext context, float x, float y, float width, float height) {
        if (context.elementColor == -1) {
            drawInternalWithColorVecs(context.graphics, x, y, width, height, colorVec4, borderColorVec4);
        } else {
            var blendedFill   = ColorUtils.toVector4f(ColorUtils.mulColor(color,       context.elementColor));
            var blendedBorder = ColorUtils.toVector4f(ColorUtils.mulColor(borderColor, context.elementColor));
            drawInternalWithColorVecs(context.graphics, x, y, width, height, blendedFill, blendedBorder);
        }
    }

    @OnlyIn(Dist.CLIENT)
    private void drawInternalWithColorVecs(GuiGraphics graphics, float x, float y, float width, float height,
                                           Vector4f fillVec, Vector4f borderVec) {
        graphics.flush();
        // TODO calculate shape

        var halfWidth = width / 2f;
        var halfHeight = height / 2f;

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + halfWidth, y + halfHeight, 0);
        var mat = pose.last().pose();

        RenderSystem.disableDepthTest();

        // the shape and colors go per vertex rather than in uniforms, so consecutive rects can share a draw
        var type = LDLibRenderTypes.sdfRect();
        var bufferSource = graphics.bufferSource();
        var buffer = bufferSource.getBuffer(type);
        // a margin past the shape, so the anti-aliased edge has pixels to fade out on
        var quadHalfWidth = halfWidth + AA_MARGIN;
        var quadHalfHeight = halfHeight + AA_MARGIN;
        vertex(buffer, mat, -quadHalfWidth, quadHalfHeight, halfWidth, halfHeight, fillVec, borderVec);
        vertex(buffer, mat, quadHalfWidth, quadHalfHeight, halfWidth, halfHeight, fillVec, borderVec);
        vertex(buffer, mat, quadHalfWidth, -quadHalfHeight, halfWidth, halfHeight, fillVec, borderVec);
        vertex(buffer, mat, -quadHalfWidth, -quadHalfHeight, halfWidth, halfHeight, fillVec, borderVec);
        bufferSource.endBatch(type);

        // leave the state the way the immediate draw always has: blending on with the GUI's blend function,
        // so a blit after this one that sets no blend function of its own still blends
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(LDLibShaders::getSDFRect);
        pose.popPose();
    }

    @OnlyIn(Dist.CLIENT)
    private void vertex(VertexConsumer buffer, Matrix4f mat, float localX, float localY, float halfWidth,
                        float halfHeight, Vector4f fillVec, Vector4f borderVec) {
        buffer.addVertex(mat, localX, localY, 0).setUv(localX, localY);
        if (!(buffer instanceof BufferBuilderAccessor accessor)) return;
        long p = accessor.invokeBeginElement(LDLibShaders.SDF_FILL_COLOR);
        if (p != -1L) put(p, fillVec.x, fillVec.y, fillVec.z, fillVec.w);
        p = accessor.invokeBeginElement(LDLibShaders.SDF_BORDER_COLOR);
        if (p != -1L) put(p, borderVec.x, borderVec.y, borderVec.z, borderVec.w);
        p = accessor.invokeBeginElement(LDLibShaders.SDF_RADIUS);
        if (p != -1L) put(p, radius.x, radius.y, radius.z, radius.w);
        p = accessor.invokeBeginElement(LDLibShaders.SDF_SHAPE);
        if (p != -1L) {
            MemoryUtil.memPutFloat(p, halfWidth);
            MemoryUtil.memPutFloat(p + 4L, halfHeight);
            MemoryUtil.memPutFloat(p + 8L, stroke);
        }
    }

    private static void put(long p, float a, float b, float c, float d) {
        MemoryUtil.memPutFloat(p, a);
        MemoryUtil.memPutFloat(p + 4L, b);
        MemoryUtil.memPutFloat(p + 8L, c);
        MemoryUtil.memPutFloat(p + 12L, d);
    }
}
