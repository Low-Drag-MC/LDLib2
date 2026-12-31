package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.sdl.SDLMouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the physical mouse out of a run for every caller, not only {@code MouseHandler#grabMouse}: a mod that
 * captures the mouse for a view of its own comes straight here, and both methods move the pointer whether the
 * window has the focus or not.
 */
@Mixin(InputConstants.class)
public class InputConstantsMixin {

    @Inject(method = "grabMouse(Lcom/mojang/blaze3d/platform/Window;DD)V", at = @At("HEAD"), cancellable = true)
    private static void ldlib2$leaveTheMouseAlone(Window window, double x, double y, CallbackInfo ci) {
        if (!HarnessClient.mayTakeMouse()) ci.cancel();
    }

    @Inject(method = "releaseMouse(Lcom/mojang/blaze3d/platform/Window;DD)V", at = @At("HEAD"), cancellable = true)
    private static void ldlib2$letGoWhereItIs(Window window, double x, double y, CallbackInfo ci) {
        if (HarnessClient.mayTakeMouse()) return;
        ci.cancel();
        // captured before the run began: let it go, but without moving it to the middle of the window
        if (SDLMouse.SDL_GetWindowRelativeMouseMode(window.handle())) {
            SDLMouse.SDL_SetWindowRelativeMouseMode(window.handle(), false);
        }
    }
}
