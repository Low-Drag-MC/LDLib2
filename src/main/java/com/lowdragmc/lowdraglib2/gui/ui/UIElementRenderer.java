package com.lowdragmc.lowdraglib2.gui.ui;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;

public interface UIElementRenderer<T extends UIElement> {
    default void drawContents(T element, IGUIContext context) {
        var scissor = element.getStyle().clip().isScissor();
        var culled = element.isCulledInDraw();
        if (scissor) {
            if (culled) {
                return;
            }
            context.enableScissor(element.getContentX(), element.getContentY(), element.getContentWidth(), element.getContentHeight());
        }
        if (!culled) {
            drawBackgroundAdditional(element, context);
        }
        if (!element.getChildren().isEmpty() && element.shouldDrawChildren()) {
            var currentColor = context.getElementColor();
            var hasColor = currentColor != -1;
            if (hasColor) {
                context.resetElementColor();
            }

            element.drawChildren(context);

            if (hasColor) {
                context.setElementColor(currentColor);
            }
        }
        if (scissor) {
            context.disableScissor();
        }
    }

    default void drawBackgroundAdditional(T element, IGUIContext context) {
        element.drawBackgroundAdditional(context);
    }

    default void drawBackgroundOverlay(T element, IGUIContext context) {
        var overlay = element.getStyle().overlayTexture();
        if (overlay != null && overlay != IGuiTexture.EMPTY) {
            context.drawTexture(overlay, element.getPositionX(), element.getPositionY(), element.getSizeWidth(), element.getSizeHeight());
        }
    }
}
