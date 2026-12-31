package com.lowdragmc.lowdraglib2.core.mixins.uitest;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lowdragmc.lowdraglib2.uitest.record.VideoClock;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.util.Util;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Advances partial ticks by the exact time between two video frames while a take records. Vanilla counts whole
 * milliseconds, which at a tenth of the speed makes consecutive frames advance by 1 ms and 2 ms in turn: motion
 * visibly stutters.
 */
@Mixin(DeltaTracker.Timer.class)
public class DeltaTrackerTimerMixin {

    @Shadow
    @Final
    private float msPerTick;
    @Shadow
    @Final
    private FloatUnaryOperator targetMsptProvider;

    @Unique
    private long ldlib2$lastGameNanos;
    @Unique
    private long ldlib2$lastRealtimeNanos;

    @WrapOperation(method = "advanceGameTime(J)I", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/DeltaTracker$Timer;deltaTicks:F"))
    private void ldlib2$exactGameTime(DeltaTracker.Timer timer, float ticks, Operation<Void> original) {
        long now = Util.getNanos();
        original.call(timer, VideoClock.isStepping() && ldlib2$lastGameNanos != 0
                ? (now - ldlib2$lastGameNanos) / 1e6f / targetMsptProvider.apply(msPerTick) : ticks);
        ldlib2$lastGameNanos = now;
    }

    @WrapOperation(method = "advanceRealTime(J)V", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/DeltaTracker$Timer;realtimeDeltaTicks:F"))
    private void ldlib2$exactRealTime(DeltaTracker.Timer timer, float ticks, Operation<Void> original) {
        long now = Util.getNanos();
        original.call(timer, VideoClock.isStepping() && ldlib2$lastRealtimeNanos != 0
                ? (now - ldlib2$lastRealtimeNanos) / 1e6f / msPerTick : ticks);
        ldlib2$lastRealtimeNanos = now;
    }
}
