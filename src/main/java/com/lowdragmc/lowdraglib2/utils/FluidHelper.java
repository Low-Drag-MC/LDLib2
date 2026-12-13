package com.lowdragmc.lowdraglib2.utils;

import lombok.experimental.UtilityClass;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.datamaps.builtin.FluidTemperature;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;
import org.jetbrains.annotations.Nullable;

/**
 * @author KilaBash
 * @date 2023/2/10
 * @implNote FluidHelper
 */
@UtilityClass
public final class FluidHelper {

    public static int getBucket() {
        return FluidInstance.BUCKET_VOLUME;
    }

    public static Component getDisplayName(FluidStack fluidStack) {
        return fluidStack.getFluid().getDescription(fluidStack);
    }

    /**
     * @return the fluid's temperature in Kelvin, or null when the data map has no entry for it
     */
    @Nullable
    public static Integer getTemperature(FluidStack fluidStack) {
        FluidTemperature temperature = fluidStack.getData(NeoForgeDataMaps.FLUID_TEMPERATURES);
        return temperature == null ? null : temperature.kelvin();
    }

    public static boolean doesVaporize(FluidStack fluidStack, Level level, BlockPos pos) {
        return fluidStack.getFluid().isVaporizedOnPlacement(level, pos, fluidStack);
    }

    @Nullable
    public static SoundEvent getEmptySound(FluidStack fluidStack) {
        return fluidStack.getFluid().getSound(SoundActions.BUCKET_EMPTY);
    }

    /** The fluid's own pickup sound, as a bucket filling with it plays. */
    @Nullable
    public static SoundEvent getFillSound(FluidStack fluidStack) {
        return fluidStack.getFluid().getPickupSound().orElse(null);
    }

    public static Object toRealFluidStack(FluidStack fluidStack) {
        return fluidStack;
    }

    public static String getUnit() {
        return "mB";
    }
}
