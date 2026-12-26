package com.lowdragmc.lowdraglib2.test.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * A menu UI shown in a screen class of its own, over vanilla's blurred background. Driven by
 * {@code ScreenBackgroundScenario} and {@code MPMenuScreenScenario}.
 */
@LDLRegister(name = "ui_menu_screen", registry = "ldlib2:menu_test")
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class TestMenuScreen implements IMenuTest {

    @Override
    public ModularUI createUI(Player player) {
        var root = new UIElement().setId("root").layout(layout -> layout.width(100).height(40)).addClass("panel_bg");
        return new ModularUI(UI.of(root, List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC))), player)
                .screenBackground(ScreenBackground.BLURRED)
                .menuScreen(() -> FramedScreen::new);
    }

    @OnlyIn(Dist.CLIENT)
    public static class FramedScreen extends ModularUIContainerScreen {
        public static final int FRAME_COLOR = 0xFFFFAA00;
        public static final int FRAME_GAP = 4;

        public FramedScreen(ModularUIContainerMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
        }

        @Override
        protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
            guiGraphics.renderOutline(leftPos - FRAME_GAP, topPos - FRAME_GAP,
                    imageWidth + 2 * FRAME_GAP, imageHeight + 2 * FRAME_GAP, FRAME_COLOR);
        }
    }
}
