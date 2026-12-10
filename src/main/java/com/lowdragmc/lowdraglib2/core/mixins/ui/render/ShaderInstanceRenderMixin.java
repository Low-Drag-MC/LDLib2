package com.lowdragmc.lowdraglib2.core.mixins.ui.render;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceRenderMixin {

    @Inject(method = "apply", at = @At("HEAD"))
    private void ldlib2$countApply(CallbackInfo ci) {
        UIDrawBatcher.barrierBeforeApply((ShaderInstance) (Object) this);
        UIRenderProfiler.onShaderApply();
    }
}
