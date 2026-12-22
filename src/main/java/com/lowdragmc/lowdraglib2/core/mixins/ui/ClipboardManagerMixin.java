package com.lowdragmc.lowdraglib2.core.mixins.ui;

import com.lowdragmc.lowdraglib2.gui.ui.utils.PrivateClipboard;
import com.mojang.blaze3d.platform.ClipboardManager;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFWErrorCallbackI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Where {@link PrivateClipboard} replaces the OS clipboard.
 */
@Mixin(ClipboardManager.class)
public class ClipboardManagerMixin {

    @Inject(method = "getClipboard", at = @At("HEAD"), cancellable = true)
    private void ldlib2$getPrivate(Window window, GLFWErrorCallbackI errorCallback, CallbackInfoReturnable<String> cir) {
        if (PrivateClipboard.isTaken()) {
            cir.setReturnValue(PrivateClipboard.get());
        }
    }

    @Inject(method = "setClipboard", at = @At("HEAD"), cancellable = true)
    private void ldlib2$setPrivate(Window window, String clipboardContent, CallbackInfo ci) {
        if (PrivateClipboard.isTaken()) {
            PrivateClipboard.set(clipboardContent);
            ci.cancel();
        }
    }
}
