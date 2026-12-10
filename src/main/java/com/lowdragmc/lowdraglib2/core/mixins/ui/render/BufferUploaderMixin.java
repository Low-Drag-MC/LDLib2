package com.lowdragmc.lowdraglib2.core.mixins.ui.render;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BufferUploader.class)
public abstract class BufferUploaderMixin {

    @Inject(method = "drawWithShader", at = @At("HEAD"))
    private static void ldlib2$countImmediate(MeshData meshData, CallbackInfo ci) {
        UIDrawBatcher.barrier();
        UIRenderProfiler.onImmediateDraw();
    }

    @Inject(method = "draw", at = @At("HEAD"))
    private static void ldlib2$barrierDraw(MeshData meshData, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }
}
