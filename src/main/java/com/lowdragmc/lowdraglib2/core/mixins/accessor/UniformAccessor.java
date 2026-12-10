package com.lowdragmc.lowdraglib2.core.mixins.accessor;

import com.mojang.blaze3d.shaders.Uniform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Uniform.class)
public interface UniformAccessor {
    @Invoker("markDirty")
    void ldlib2$markDirty();
}
