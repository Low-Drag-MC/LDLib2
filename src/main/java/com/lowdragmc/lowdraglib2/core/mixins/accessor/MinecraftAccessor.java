package com.lowdragmc.lowdraglib2.core.mixins.accessor;

import com.mojang.renderpearl.api.device.GpuSurface;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("clientTickCount")
    long ldlib2$getClientTickCount();

    @Accessor("windowSurface")
    GpuSurface ldlib2$getWindowSurface();
}
