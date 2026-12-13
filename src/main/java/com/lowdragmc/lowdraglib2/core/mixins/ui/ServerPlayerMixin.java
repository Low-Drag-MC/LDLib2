package com.lowdragmc.lowdraglib2.core.mixins.ui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.lowdragmc.lowdraglib2.gui.event.ContainerMenuEvent;
import com.lowdragmc.lowdraglib2.gui.holder.IModularUIHolder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    /**
     * Appends a modular UI holder's initial sync data after whatever the menu provider writes, so the
     * client reads it back in {@code MenuTypeMixin} once the menu supplier has consumed its own part.
     */
    @ModifyArg(
            method = "openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;",
            at = @At(value = "INVOKE",
                    target = "Lnet/neoforged/neoforge/common/util/FriendlyByteBufUtil;writeCustomData(Ljava/util/function/Consumer;Lnet/minecraft/core/RegistryAccess;)[B"),
            index = 0
    )
    private Consumer<RegistryFriendlyByteBuf> ldlib2$writeInitialData(Consumer<RegistryFriendlyByteBuf> providerWriter,
                                                                      @Local AbstractContainerMenu menu) {
        if (!(menu instanceof IModularUIHolder holder)) return providerWriter;
        return providerWriter.andThen(holder::writeInitialData);
    }

    @ModifyExpressionValue(
            method = "openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/MenuProvider;createMenu(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu;"
            )
    )
    private AbstractContainerMenu ldlib2$openMenu(AbstractContainerMenu original) {
        if (original != null) {
            NeoForge.EVENT_BUS.post(new ContainerMenuEvent.Create((ServerPlayer)(Object)this, original));
        }
        return original;
    }
}
