package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.lowdragmc.lowdraglib2.uitest.HarnessCamera;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot, float roll);

    @Inject(method = "setup", at = @At("RETURN"))
    private void ldlib2$lookFromTheScenariosCamera(BlockGetter level, Entity entity, boolean detached, boolean reverse,
                                                   float partialTick, CallbackInfo ci) {
        var view = HarnessCamera.view();
        if (view == null || (Object) this != Minecraft.getInstance().gameRenderer.getMainCamera()) return;
        setRotation(view.yaw(), view.pitch(), 0);
        setPosition(view.position());
        // the player is only drawn for a camera that is not in their head
        this.detached = true;
    }
}
