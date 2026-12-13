package com.lowdragmc.lowdraglib2.gui.holder;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;

public interface IAbstractContainerScreenExt {
    int getLdlib2$mouseReleasedMark();

    /**
     * The widget the screen knows {@code slot} by, the same one each time: its quick-craft drag collects these.
     * A slot the menu gained after the screen laid its widgets out gets one of its own.
     */
    SlotWidget ldlib2$getSlotWidget(Slot slot);

    /**
     * Tells the screen that the UI took the click or key it is dispatching. The screen goes on to handle input its
     * children took as its own as well, and what the UI took must not also pick up, place, throw or swap an item, or
     * close the screen.
     */
    void ldlib2$markUiTookInput();

    /** Scrolls the slot under the pointer, as a bundle in it takes the wheel. */
    boolean ldlib2$scrollHoveredSlot(double x, double y, double scrollX, double scrollY);
}
