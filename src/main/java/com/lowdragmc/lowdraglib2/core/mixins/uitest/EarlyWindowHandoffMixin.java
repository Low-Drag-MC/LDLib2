package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge shows the game window once it is ready, which a headless client's never is. Earlier versions have no such class. */
@Pseudo
@Mixin(targets = "net.neoforged.neoforge.client.loading.earlydisplay.EarlyWindowHandoff")
public class EarlyWindowHandoffMixin {

    @WrapOperation(method = "completeWindowHandoff", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_ShowWindow(J)Z"))
    private static boolean ldlib2$stayHidden(long handle, Operation<Boolean> original) {
        return HarnessClient.isHidden() || original.call(handle);
    }
}
