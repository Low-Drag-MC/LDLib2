package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game shows its window once it is set up, however that was created. A headless client's stays hidden. */
@Mixin(Minecraft.class)
public class MinecraftMixin {

    @WrapWithCondition(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwShowWindow(J)V"))
    private boolean ldlib2$stayHidden(long handle) {
        return !HarnessClient.isHidden();
    }
}
