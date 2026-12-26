package com.lowdragmc.lowdraglib2.gui.holder;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Creates the screen of a {@link ModularUIContainerMenu}, see
 * {@link com.lowdragmc.lowdraglib2.gui.factory.IContainerUIHolder#getUIScreenFactory}. Only ever called on the
 * client, but a dedicated server loads this type too, so it must not be {@code @OnlyIn}.
 */
@FunctionalInterface
public interface IMenuScreenFactory {
    AbstractContainerScreen<ModularUIContainerMenu> create(ModularUIContainerMenu menu, Inventory inventory, Component title);
}
