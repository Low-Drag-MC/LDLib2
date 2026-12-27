package com.lowdragmc.lowdraglib2.test.ui;

import com.lowdragmc.lowdraglib2.gui.factory.IContainerUIHolder;
import com.lowdragmc.lowdraglib2.gui.holder.IMenuScreenFactory;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * A UI with a menu and a screen class of its own, over vanilla's blurred background. Driven by
 * {@code CustomMenuScreenScenario}, {@code ScreenBackgroundScenario} and {@code MPMenuScreenScenario}.
 */
@LDLRegister(name = "ui_menu_screen", registry = "ldlib2:menu_test")
@ParametersAreNonnullByDefault
public class TestMenuScreen implements IMenuTest {

    @Override
    public ModularUI createUI(Player player) {
        var root = new UIElement().setId("root").layout(layout -> layout.width(100).height(40)).addClass("panel_bg");
        return new ModularUI(UI.of(root, List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC))), player)
                .screenBackground(ScreenBackground.BLURRED);
    }

    @Override
    public ModularUIContainerMenu createUIMenu(MenuType<ModularUIContainerMenu> menuType, int windowId, Inventory inventory) {
        return new CustomMenu(menuType, windowId, inventory, this);
    }

    @Override
    public IMenuScreenFactory getUIScreenFactory() {
        return FramedScreen::new;
    }

    public static class CustomMenu extends ModularUIContainerMenu {
        public CustomMenu(MenuType<ModularUIContainerMenu> menuType, int windowId, Inventory inventory, IContainerUIHolder holder) {
            super(menuType, windowId, inventory, holder);
        }
    }

    public static class FramedScreen extends ModularUIContainerScreen {
        public static final int FRAME_COLOR = 0xFFFFAA00;
        private static final int FRAME_GAP = 4;

        /**
         * Whether the background was last asked for by vanilla's {@code extractBackground}, which other mods mix into.
         */
        public boolean calledByVanilla;

        public FramedScreen(ModularUIContainerMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
        }

        public int frameLeft() {
            return leftPos - FRAME_GAP;
        }

        public int frameTop() {
            return topPos - FRAME_GAP;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
            super.extractBackground(guiGraphics, mouseX, mouseY, partialTick);
            guiGraphics.outline(frameLeft(), frameTop(),
                    imageWidth + 2 * FRAME_GAP, imageHeight + 2 * FRAME_GAP, FRAME_COLOR);
        }

        @Override
        public void extractTransparentBackground(GuiGraphicsExtractor guiGraphics) {
            calledByVanilla = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass() == Screen.class;
            super.extractTransparentBackground(guiGraphics);
        }
    }
}
