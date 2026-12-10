package com.lowdragmc.lowdraglib2.core.mixins.ui.render;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A replayed draw looks its texture up by name again, so a name must not change what it points to while draws that
 * use it are still recorded.
 */
@Mixin(TextureManager.class)
public abstract class TextureManagerMixin {

    @Inject(method = "register(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/renderer/texture/AbstractTexture;)V",
            at = @At("HEAD"))
    private void ldlib2$barrierRegister(ResourceLocation path, AbstractTexture texture, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }

    @Inject(method = "release", at = @At("HEAD"))
    private void ldlib2$barrierRelease(ResourceLocation path, CallbackInfo ci) {
        UIDrawBatcher.barrier();
    }
}
