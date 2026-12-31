package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lowdragmc.lowdraglib2.client.window.BackgroundWindow;
import com.mojang.blaze3d.platform.Window;
import net.neoforged.fml.loading.EarlyLoadingScreenController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** @see BackgroundWindow */
@Mixin(Window.class)
public class WindowMixin {

    @Inject(method = "createGlfwWindow", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
    private static void ldlib2$openInBackground(CallbackInfoReturnable<Long> cir) {
        BackgroundWindow.applyHints();
    }

    @WrapOperation(method = "createGlfwWindow", at = @At(value = "INVOKE", target = "Lnet/neoforged/fml/loading/EarlyLoadingScreenController;takeOverGlfwWindow()J"))
    private static long ldlib2$takeOverInBackground(EarlyLoadingScreenController screen, Operation<Long> original) {
        long handle = original.call(screen);
        BackgroundWindow.takeOver(handle);
        return handle;
    }
}
