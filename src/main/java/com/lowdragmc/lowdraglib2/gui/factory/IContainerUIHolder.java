package com.lowdragmc.lowdraglib2.gui.factory;


import com.lowdragmc.lowdraglib2.gui.sync.UISyncManager;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.mojang.logging.annotations.MethodsReturnNonnullByDefault;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

import com.lowdragmc.lowdraglib2.gui.holder.IMenuScreenFactory;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * It is used to create ui with {@link  ModularUIContainerMenu} and {@link  ModularUIContainerScreen}.
 * Which means UI used for remote and server.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public interface IContainerUIHolder {
    /**
     * Creates a {@link ModularUI} instance tied to the specified {@link Player}
     * and managed through a {@link UISyncManager}.
     * This method is typically used to create a user interface for remote
     *
     * @param player      the {@link Player} for whom the UI is being created; represents
     *                    the user interacting with the interface.
     * @return the created {@link ModularUI} instance that handles the interface logic.
     */
    ModularUI createUI(Player player);

    /**
     * Determines if the UI is still valid for the specified player.
     */
    boolean isStillValid(Player player);

    /**
     * Creates the menu of this UI. Override it to use a subclass of {@link ModularUIContainerMenu}, for example to
     * change where shift-clicked items go. Called on the server and on the client, which must agree on the slots.
     */
    default ModularUIContainerMenu createUIMenu(MenuType<ModularUIContainerMenu> menuType, int windowId, Inventory inventory) {
        return new ModularUIContainerMenu(menuType, windowId, inventory, this);
    }

    /**
     * What creates the screen of this UI. Override it to use a screen class of your own, usually a subclass of
     * {@link ModularUIContainerScreen}:
     * <pre>{@code
     * return MyScreen::new;
     * }</pre>
     * Only called on the client. Return a constructor reference as above and a dedicated server never loads the
     * screen class; a lambda would put it in a method signature of your class.
     */
    default IMenuScreenFactory getUIScreenFactory() {
        return ModularUIContainerScreen::new;
    }
}
