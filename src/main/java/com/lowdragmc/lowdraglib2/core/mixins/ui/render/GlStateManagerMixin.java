package com.lowdragmc.lowdraglib2.core.mixins.ui.render;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.GlTracker;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.function.Consumer;

/**
 * Feeds {@link GlTracker} and turns every GL operation that reads or writes pixels, textures, or framebuffer
 * bindings into a batching barrier.
 */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerMixin {

    @Inject(method = "_drawElements", at = @At("HEAD"))
    private static void ldlib2$countDraw(int mode, int count, int type, long indices, CallbackInfo ci) {
        UIRenderProfiler.onDrawCall();
    }

    @Inject(method = "_blendEquation", at = @At("TAIL"))
    private static void ldlib2$trackBlendEquation(int mode, CallbackInfo ci) {
        GlTracker.onBlendEquation(mode);
    }

    @Inject(method = "_polygonMode", at = @At("TAIL"))
    private static void ldlib2$trackPolygonMode(int face, int mode, CallbackInfo ci) {
        GlTracker.onPolygonMode(mode);
    }

    @Inject(method = "_scissorBox", at = @At("TAIL"))
    private static void ldlib2$trackScissorBox(int x, int y, int width, int height, CallbackInfo ci) {
        GlTracker.onScissorBox(x, y, width, height);
    }

    @Inject(method = "_glBindVertexArray", at = @At("TAIL"))
    private static void ldlib2$trackVertexArray(int array, CallbackInfo ci) {
        GlTracker.onBindVertexArray(array);
    }

    @Inject(method = "_glBindBuffer", at = @At("TAIL"))
    private static void ldlib2$trackBuffer(int target, int buffer, CallbackInfo ci) {
        GlTracker.onBindBuffer(target, buffer);
    }

    @Inject(method = "_bindTexture", at = @At("TAIL"))
    private static void ldlib2$trackTexture(int texture, CallbackInfo ci) {
        GlTracker.onBindTexture(texture);
    }

    @Inject(method = "_deleteTexture", at = @At("HEAD"))
    private static void ldlib2$barrierDeleteTexture(int texture, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_deleteTexture", at = @At("TAIL"))
    private static void ldlib2$trackDeleteTexture(int texture, CallbackInfo ci) {
        GlTracker.onDeleteTexture(texture);
    }

    @Inject(method = "_deleteTextures", at = @At("HEAD"))
    private static void ldlib2$barrierDeleteTextures(int[] textures, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_deleteTextures", at = @At("TAIL"))
    private static void ldlib2$trackDeleteTextures(int[] textures, CallbackInfo ci) {
        for (int texture : textures) GlTracker.onDeleteTexture(texture);
    }

    @Inject(method = "_viewport", at = @At("HEAD"))
    private static void ldlib2$barrierViewport(int x, int y, int width, int height, CallbackInfo ci) {
        if (x != GlStateManager.Viewport.x() || y != GlStateManager.Viewport.y()
                || width != GlStateManager.Viewport.width() || height != GlStateManager.Viewport.height()) {
            UIDrawBatcher.barrier();
        }
    }

    @Inject(method = "_glBindFramebuffer", at = @At("HEAD"))
    private static void ldlib2$barrierBindFramebuffer(int target, int framebuffer, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_clear", at = @At("HEAD"))
    private static void ldlib2$barrierClear(int mask, boolean checkError, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_glBlitFrameBuffer", at = @At("HEAD"))
    private static void ldlib2$barrierBlit(int srcX0, int srcY0, int srcX1, int srcY1, int dstX0, int dstY0,
                                           int dstX1, int dstY1, int mask, int filter, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_readPixels(IIIIIILjava/nio/ByteBuffer;)V", at = @At("HEAD"))
    private static void ldlib2$barrierReadPixels(int x, int y, int width, int height, int format, int type,
                                                 ByteBuffer pixels, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_readPixels(IIIIIIJ)V", at = @At("HEAD"))
    private static void ldlib2$barrierReadPixelsAddress(int x, int y, int width, int height, int format, int type,
                                                        long pixels, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_getTexImage", at = @At("HEAD"))
    private static void ldlib2$barrierGetTexImage(int tex, int level, int format, int type, long pixels, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_texImage2D", at = @At("HEAD"))
    private static void ldlib2$barrierTexImage(int target, int level, int internalFormat, int width, int height,
                                               int border, int format, int type, @Nullable IntBuffer pixels,
                                               CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_texSubImage2D", at = @At("HEAD"))
    private static void ldlib2$barrierTexSubImage(int target, int level, int xOffset, int yOffset, int width,
                                                  int height, int format, int type, long pixels, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_upload", at = @At("HEAD"))
    private static void ldlib2$barrierUpload(int level, int xOffset, int yOffset, int width, int height,
                                             NativeImage.Format format, IntBuffer pixels, Consumer<IntBuffer> output,
                                             CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_glCopyTexSubImage2D", at = @At("HEAD"))
    private static void ldlib2$barrierCopyTexSubImage(int target, int level, int xOffset, int yOffset, int x, int y,
                                                      int width, int height, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_texParameter(IIF)V", at = @At("HEAD"))
    private static void ldlib2$barrierTexParameterF(int target, int parameterName, float parameter, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_texParameter(III)V", at = @At("HEAD"))
    private static void ldlib2$barrierTexParameterI(int target, int parameterName, int parameter, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_glFramebufferTexture2D", at = @At("HEAD"))
    private static void ldlib2$barrierFramebufferTexture(int target, int attachment, int texTarget, int texture,
                                                         int level, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_glFramebufferRenderbuffer", at = @At("HEAD"))
    private static void ldlib2$barrierFramebufferRenderbuffer(int target, int attachment, int renderBufferTarget,
                                                              int renderBuffer, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_glDeleteFramebuffers", at = @At("HEAD"))
    private static void ldlib2$barrierDeleteFramebuffers(int frameBuffer, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_stencilFunc", at = @At("HEAD"))
    private static void ldlib2$barrierStencilFunc(int func, int ref, int mask, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_stencilMask", at = @At("HEAD"))
    private static void ldlib2$barrierStencilMask(int mask, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "_stencilOp", at = @At("HEAD"))
    private static void ldlib2$barrierStencilOp(int sfail, int dpfail, int dppass, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }
}
