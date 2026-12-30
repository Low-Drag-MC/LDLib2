package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lowdragmc.lowdraglib2.client.window.BackgroundWindow;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** @see BackgroundWindow */
@Mixin(Window.class)
public class WindowMixin {

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/neoforged/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"))
    private long ldlib2$openInBackground(IntSupplier width, IntSupplier height, Supplier<String> title, LongSupplier monitor,
                                         Operation<Long> original) {
        return BackgroundWindow.open(() -> original.call(width, height, title, monitor));
    }
}
