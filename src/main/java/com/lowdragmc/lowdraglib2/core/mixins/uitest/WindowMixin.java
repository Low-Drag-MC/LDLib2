package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lowdragmc.lowdraglib2.client.window.BackgroundWindow;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** @see BackgroundWindow */
@Mixin(Window.class)
public class WindowMixin {

    @ModifyArg(method = "createWindow", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private long ldlib2$openInBackground(long flags) {
        return BackgroundWindow.prepare(flags);
    }

    @WrapOperation(method = "show", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_ShowWindow(J)Z"))
    private boolean ldlib2$stayHidden(long handle, Operation<Boolean> original) {
        return HarnessClient.isHidden() || original.call(handle);
    }
}
