package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the physical mouse out of a run for every caller, not only {@code MouseHandler#grabMouse}: a mod that
 * captures the mouse for a view of its own comes straight here.
 *
 * <p>GLFW ignoring these calls for a window without focus does not cover it. On Windows it asks for the thread's
 * active window rather than the one in the foreground, and a window that was ever focused, even a hidden one, can
 * stay the former while somebody works in another program.
 */
@Mixin(InputConstants.class)
public class InputConstantsMixin {

    @Inject(method = "grabOrReleaseMouse(JIDD)V", at = @At("HEAD"), cancellable = true)
    private static void ldlib2$leaveTheMouseAlone(long window, int cursorValue, double xPos, double yPos, CallbackInfo ci) {
        if (HarnessClient.mayTakeMouse()) return;
        ci.cancel();
        // captured before the run began: let it go, but without moving it to the middle of the window
        if (cursorValue == GLFW.GLFW_CURSOR_NORMAL && GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) != cursorValue) {
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, cursorValue);
        }
    }
}
