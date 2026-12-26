package com.lowdragmc.lowdraglib2.gui.holder;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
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
     * The screen for {@code menu}: the one its UI {@linkplain ModularUI#menuScreen asks for}, or this class. Register
     * it for a menu type to let its UIs choose their screen.
     */
    public static AbstractContainerScreen<ModularUIContainerMenu> create(ModularUIContainerMenu menu, Inventory inventory, Component title) {
        var custom = menu.getModularUI().menuScreen();
        return custom == null ? new ModularUIContainerScreen(menu, inventory, title) : custom.get().create(menu, inventory, title);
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

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        switch (getMenu().getModularUI().screenBackground()) {
            case DEFAULT, DIMMED -> super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
            case NONE -> renderBg(guiGraphics, partialTick, mouseX, mouseY);
            case BLURRED -> {
                // what Screen#renderBackground does, which AbstractContainerScreen hides
                renderBlurredBackground(partialTick);
                renderMenuBackground(guiGraphics);
                NeoForge.EVENT_BUS.post(new ScreenEvent.BackgroundRendered(this, guiGraphics));
                renderBg(guiGraphics, partialTick, mouseX, mouseY);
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
