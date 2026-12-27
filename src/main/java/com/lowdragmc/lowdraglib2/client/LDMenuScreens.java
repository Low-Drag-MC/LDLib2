package com.lowdragmc.lowdraglib2.client;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.factory.LDMenuTypes;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

/**
 * The screens LDLib's menu types open with, registered under the same names as the menu types.
 */
public final class LDMenuScreens {
    private LDMenuScreens() {
    }

    public static final DependentDeferredRegister.MenuScreen SCREENS = DependentDeferredRegister.createMenuScreens(LDLib2.MOD_ID);

    static {
        SCREENS.registerScreen(LDMenuTypes.PLAYER_UI, ModularUIContainerScreen::create);
        SCREENS.registerScreen(LDMenuTypes.HELD_ITEM_UI, ModularUIContainerScreen::create);
        SCREENS.registerScreen(LDMenuTypes.BLOCK_UI, ModularUIContainerScreen::create);
    }

    public static void init(IEventBus eventBus) {
        SCREENS.register(eventBus);
    }
}
