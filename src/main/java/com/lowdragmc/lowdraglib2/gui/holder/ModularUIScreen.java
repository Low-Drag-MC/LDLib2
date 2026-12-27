package com.lowdragmc.lowdraglib2.gui.holder;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGuiRenderStateExt;
import lombok.Getter;
import com.mojang.logging.annotations.MethodsReturnNonnullByDefault;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import javax.annotation.ParametersAreNonnullByDefault;
import java.nio.file.Path;
import java.util.List;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ModularUIScreen extends Screen {
    @Getter
    public final ModularUI modularUI;
    /**
     * Starting X position for the Gui. Inconsistent use for Gui backgrounds.
     */
    @Getter
    protected int leftPos;
    /**
     * Starting Y position for the Gui. Inconsistent use for Gui backgrounds.
     */
    @Getter
    protected int topPos;

    public ModularUIScreen(ModularUI modularUI, Component title) {
        super(title);
        this.modularUI = modularUI;
    }

    @Override
    public void init() {
        ModularUIClientAccess.setScreenAndInit(this.modularUI, this);
        this.addRenderableWidget(ModularUIClientAccess.getWidget(modularUI));
        this.leftPos = (int) ((this.width - modularUI.getWidth()) / 2);
        this.topPos = (int) ((this.height - modularUI.getHeight()) / 2);
        super.init();
        // initial focus
        setFocused(ModularUIClientAccess.getWidget(modularUI));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (!ModularUIClientAccess.onFilesDrop(modularUI, paths.stream().map(Path::toFile).toList())) {
            super.onFilesDrop(paths);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        switch (modularUI.screenBackground()) {
            case DEFAULT, NONE -> {}
            case DIMMED -> extractTransparentBackground(guiGraphics);
            case BLURRED -> super.extractBackground(guiGraphics, mouseX, mouseY, partialTick);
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
}
