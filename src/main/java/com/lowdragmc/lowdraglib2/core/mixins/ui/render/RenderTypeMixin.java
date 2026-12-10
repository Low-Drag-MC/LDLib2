package com.lowdragmc.lowdraglib2.core.mixins.ui.render;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.BatchableRenderTypes;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.DrawBounds;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.RenderType;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderType.class)
public abstract class RenderTypeMixin implements BatchableRenderTypes.Holder {
    @Unique
    private byte ldlib2$batchClass;
    @Unique
    private @Nullable DrawBounds ldlib2$drawBounds;

    @Override
    public byte ldlib2$batchClass() {
        return ldlib2$batchClass;
    }

    @Override
    public void ldlib2$setBatchClass(byte value) {
        ldlib2$batchClass = value;
    }

    @Override
    public @Nullable DrawBounds ldlib2$drawBounds() {
        return ldlib2$drawBounds;
    }

    @Override
    public void ldlib2$setDrawBounds(@Nullable DrawBounds bounds) {
        ldlib2$drawBounds = bounds;
    }

    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private void ldlib2$enterDraw(MeshData meshData, CallbackInfo ci) {
        var type = (RenderType) (Object) this;
        if (UIDrawBatcher.tryRecord(type, meshData)) {
            UIRenderProfiler.onRenderTypeRecorded(type);
            ci.cancel();
            return;
        }
        UIRenderProfiler.onRenderTypeDraw(type);
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private void ldlib2$exitDraw(MeshData meshData, CallbackInfo ci) {
        UIRenderProfiler.onRenderTypeDrawEnd();
    }
}
