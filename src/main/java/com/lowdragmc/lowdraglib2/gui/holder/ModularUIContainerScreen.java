package com.lowdragmc.lowdraglib2.gui.holder;

import com.lowdragmc.lowdraglib2.gui.factory.IContainerUIHolder;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

import javax.annotation.ParametersAreNonnullByDefault;
import java.nio.file.Path;
import java.util.List;

@OnlyIn(Dist.CLIENT)
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ModularUIContainerScreen extends AbstractContainerScreen<ModularUIContainerMenu> {

    public ModularUIContainerScreen(ModularUIContainerMenu container, Inventory inventory, Component title) {
        super(container, inventory, title);
    }

    /**
     * The screen that {@code menu}'s holder {@linkplain IContainerUIHolder#getUIScreenFactory chooses}. Register this
     * for a menu type instead of the constructor to let its holders choose.
     */
    public static AbstractContainerScreen<ModularUIContainerMenu> create(ModularUIContainerMenu menu, Inventory inventory, Component title) {
        return menu.uiHolder.getUIScreenFactory().create(menu, inventory, title);
    }

    @Override
    public void init() {
        // the modular widget has already added + init by events
        this.imageWidth = (int) getMenu().getModularUI().getWidth();
        this.imageHeight = (int) getMenu().getModularUI().getHeight();
        super.init();
        // initial focus
        setFocused(getMenu().modularUI.getWidget());
    }

    /**
     * Draws the UI's {@link ScreenBackground}. Done here rather than in {@link #renderBackground}, which other mods mix
     * into to draw theirs.
     */
    @Override
    public void renderTransparentBackground(GuiGraphics guiGraphics) {
        switch (getMenu().getModularUI().screenBackground()) {
            case DEFAULT, DIMMED -> super.renderTransparentBackground(guiGraphics);
            case NONE -> {}
            case BLURRED -> {
                renderBlurredBackground(minecraft.getTimer().getRealtimeDeltaTicks());
                renderMenuBackground(guiGraphics);
                NeoForge.EVENT_BUS.post(new ScreenEvent.BackgroundRendered(this, guiGraphics));
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {

    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {

    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (!getMenu().getModularUI().onFilesDrop(paths.stream().map(Path::toFile).toList())) {
            super.onFilesDrop(paths);
        }
    }
}
