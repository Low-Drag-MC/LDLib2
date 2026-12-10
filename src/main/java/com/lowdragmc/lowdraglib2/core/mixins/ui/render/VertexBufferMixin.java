package com.lowdragmc.lowdraglib2.core.mixins.ui.render;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexBuffer.class)
public abstract class VertexBufferMixin {

    @Inject(method = "upload", at = @At("HEAD"))
    private void ldlib2$countUpload(MeshData meshData, CallbackInfo ci) {
        UIRenderProfiler.onBufferUpload();
    }

    @Inject(method = "bind", at = @At("HEAD"))
    private void ldlib2$barrierBind(CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }
}
