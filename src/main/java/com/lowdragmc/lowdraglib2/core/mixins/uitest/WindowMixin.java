package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.lowdragmc.lowdraglib2.client.window.BackgroundWindow;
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
}
