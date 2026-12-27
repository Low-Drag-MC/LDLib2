package com.lowdragmc.lowdraglib2.gui.holder;

import com.lowdragmc.lowdraglib2.gui.factory.IContainerUIHolder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGuiRenderStateExt;
import com.mojang.logging.annotations.MethodsReturnNonnullByDefault;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import javax.annotation.ParametersAreNonnullByDefault;
import java.nio.file.Path;
import java.util.List;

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
        setFocused(ModularUIClientAccess.getWidget(getMenu().modularUI));
    }

    /**
     * Draws the UI's {@link ScreenBackground}. Done here rather than in {@link #extractBackground}, which other mods
     * mix into to draw theirs.
     */
    @Override
    public void extractTransparentBackground(GuiGraphicsExtractor guiGraphics) {
        switch (getMenu().getModularUI().screenBackground()) {
            case DEFAULT, DIMMED -> super.extractTransparentBackground(guiGraphics);
            case NONE -> {}
            case BLURRED -> {
                extractBlurredBackground(guiGraphics);
                extractMenuBackground(guiGraphics);
            }
        }
    }

    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor guiGraphics) {
        // vanilla throws when a frame is blurred twice, and a screen under this one may have blurred it
        var state = (IGuiRenderStateExt) guiGraphics.guiRenderState;
        if (state.ldlib2$getFirstStratumAfterBlur() == Integer.MAX_VALUE) {
            super.extractBlurredBackground(guiGraphics);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int xm, int ym) {
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (!ModularUIClientAccess.onFilesDrop(getMenu().getModularUI(), paths.stream().map(Path::toFile).toList())) {
            super.onFilesDrop(paths);
        }
    }
}
