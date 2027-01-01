package com.lowdragmc.lowdraglib2.gui.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * What everything that opens on top of the rest has in common: it is open while the focus is in it, the topmost one
 * closes by Esc, a click beside it closes it, and whoever had the focus before gets it back.
 *
 * <p>A popup opened from inside another one counts as a part of that wherever it is in the element tree — a dropdown is
 * a child of the root — so the outer one stays open as long as the inner one has the focus.
 */
public final class Popup {
    public final UIElement element;
    private final Consumer<UIEvent> lost;
    private final boolean closesOnBlur;
    @Nullable
    private final BooleanSupplier escape;
    private final List<UIElement> parts = new ArrayList<>();
    private final UIEventListener toggleGone = this::onToggleGone;
    @Nullable
    private UIElement toggle;
    @Nullable
    private UIElement opener;
    @Nullable
    private Popup outer;
    @Nullable
    private ModularUI open;
    private boolean closing;

    private Popup(UIElement element, Consumer<UIEvent> lost, boolean closesOnBlur, @Nullable BooleanSupplier escape) {
        this.element = element;
        this.lost = lost;
        this.closesOnBlur = closesOnBlur;
        this.escape = escape;
        element.setFocusable(true);
        // captured, so that the outer one is open first
        element.addEventListener(UIEvents.FOCUS_IN, this::onFocusIn, true);
        element.addEventListener(UIEvents.REMOVED, event -> closed());
        if (escape != null) element.addEventListener(UIEvents.KEY_DOWN, this::onKeyDown);
    }

    /**
     * Makes a popup of an element that is about to be shown and given the focus.
     *
     * @param close takes it away again. The value being edited is to be kept: Esc and a click beside it only close.
     */
    public static Popup of(UIElement element, Runnable close) {
        return new Popup(element, event -> close.run(), true, () -> true);
    }

    /**
     * Like {@link #of}, for an element that decides itself what losing the focus means.
     *
     * @param escape whether Esc closes it right now
     */
    public static Popup tracked(UIElement element, Runnable close, BooleanSupplier escape) {
        return new Popup(element, event -> close.run(), false, escape);
    }

    /** Only keeps the focus together, see {@link UIElement#setEnforceFocus}. */
    static Popup scope(UIElement element, Consumer<UIEvent> lost) {
        return new Popup(element, lost, true, null);
    }

    /**
     * What opens it and closes it again when pressed: a press on that is no click beside the popup. Without it there is
     * nothing left the popup is for, so it closes as well.
     */
    public Popup toggledBy(UIElement toggle) {
        if (this.toggle != null) this.toggle.removeEventListener(UIEvents.REMOVED, toggleGone);
        this.toggle = toggle;
        toggle.addEventListener(UIEvents.REMOVED, toggleGone);
        return this;
    }

    /** Adds what is shown elsewhere but belongs to it, such as the list below a text field. */
    public Popup with(UIElement part) {
        parts.add(part);
        return this;
    }

    /**
     * Puts a list below what it drops down from, or above it where there is more room, and keeps it on the screen.
     * To be called again whenever the size of the list changes.
     */
    public static void dropDown(UIElement list, UIElement anchor, float minWidth) {
        var mui = anchor.getModularUI();
        if (mui == null) return;
        var root = mui.ui.rootElement;
        var start = root.worldToLocalLayoutOffset(anchor.localToWorld(new Vector2f(anchor.getPositionX(), anchor.getPositionY())));
        var end = root.worldToLocalLayoutOffset(anchor.localToWorld(new Vector2f(
                anchor.getPositionX() + anchor.getSizeWidth(), anchor.getPositionY() + anchor.getSizeHeight())));
        float minX = -root.getPositionX(), minY = -root.getPositionY();
        float maxX = minX + mui.getScreenWidth(), maxY = minY + mui.getScreenHeight();
        float height = list.getSizeHeight();
        float top = end.y + height > maxY && start.y - minY > maxY - end.y ? start.y - height : end.y;
        float left = Math.max(minX, Math.min(start.x, maxX - list.getSizeWidth()));
        float inside = Math.max(minY, Math.min(top, maxY - height));
        list.layout(layout -> layout.left(left).top(inside).width(Math.max(Math.min(end.x - start.x, maxX - minX), minWidth)));
    }

    /** How high a list may be that {@link #dropDown} puts beside the anchor without covering it. */
    public static float roomBeside(UIElement anchor) {
        var mui = anchor.getModularUI();
        if (mui == null) return 0;
        float above = anchor.localToWorld(new Vector2f(anchor.getPositionX(), anchor.getPositionY())).y;
        float below = mui.getScreenHeight() - anchor.localToWorld(new Vector2f(anchor.getPositionX(), anchor.getPositionY() + anchor.getSizeHeight())).y;
        return Math.max(above, below) - 2;
    }

    public boolean isOpen() {
        return open != null;
    }

    /** Whether an element is in this popup, or in one that was opened from inside of it. */
    public boolean contains(@Nullable UIElement target) {
        if (target == null) return false;
        if (owns(target)) return true;
        for (var popup = open == null ? null : open.popupOf(target); popup != null; popup = popup.outer) {
            if (popup == this) return true;
        }
        return false;
    }

    @Nullable
    Popup outer() {
        return outer;
    }

    boolean owns(UIElement target) {
        if (element.isAncestorOf(target)) return true;
        for (var part : parts) {
            if (part.isAncestorOf(target)) return true;
        }
        return false;
    }

    private boolean isToggled(ModularUI mui) {
        return toggle != null && mui.getLastMouseDownButton() != -1 && toggle.isAncestorOf(mui.getLastMouseDownElement());
    }

    private boolean isHovered(ModularUI mui) {
        if (element.isSelfOrChildHover()) return true;
        for (var part : parts) {
            if (part.getModularUI() == mui && part.isSelfOrChildHover()) return true;
        }
        for (var popup : mui.openPopups()) {
            if (popup.outer == this && popup.isHovered(mui)) return true;
        }
        return false;
    }

    boolean takesEscape() {
        return escape != null && escape.getAsBoolean();
    }

    private void onFocusIn(UIEvent event) {
        var mui = element.getModularUI();
        if (open == mui || mui == null) return;
        // its elements were moved into another window
        if (open != null) open.openPopups().remove(this);
        opener = event.relatedTarget;
        outer = opener == null ? null : mui.popupOf(opener);
        open = mui;
        mui.openPopups().add(this);
    }

    private void onKeyDown(UIEvent event) {
        if (event.keyCode != InputConstants.KEY_ESCAPE || !takesEscape()) return;
        event.stopPropagation();
        var mui = element.getModularUI();
        close(event);
        // closed by something that dropped the focus first
        if (mui != null && open == null && mui.getFocusedElement() == null) giveBack(mui);
    }

    private void onToggleGone(UIEvent event) {
        if (open != null) close(event);
    }

    private void close(UIEvent event) {
        if (closing) return;
        closing = true;
        try {
            lost.accept(event);
        } finally {
            closing = false;
        }
    }

    /** To be called by one that is hidden rather than removed; does nothing for one that is closed already. */
    public void closed() {
        var mui = open;
        if (mui == null) return;
        var focused = mui.getFocusedElement();
        boolean had = focused != null && owns(focused);
        open = null;
        mui.openPopups().remove(this);
        // a dialog a menu was left for stays, and no longer belongs to the menu
        for (var popup : mui.openPopups()) {
            if (popup.outer != this) continue;
            popup.outer = outer;
            if (popup.opener != null && owns(popup.opener)) popup.opener = opener;
        }
        if (had && escape != null && !mui.isRemoved()) giveBack(mui);
    }

    private void giveBack(ModularUI mui) {
        var to = opener != null && opener.getModularUI() == mui && isShown(opener) ? opener
                : outer != null && outer.open != null ? outer.element : null;
        mui.requestFocus(to);
    }

    private static boolean isShown(UIElement element) {
        for (var at = element; at != null; at = at.getParent()) {
            if (!at.isDisplayed()) return false;
        }
        return element.isActiveInHierarchy();
    }

    void focusMoved(@Nullable UIElement from, @Nullable UIElement to) {
        var mui = open;
        if (mui == null || closing || !closesOnBlur || contains(to)) return;
        if (to == null && isHovered(mui) || isToggled(mui)) {
            element.focus();
            return;
        }
        var event = UIEvent.create(UIEvents.BLUR);
        event.target = from == null ? element : from;
        event.relatedTarget = to;
        event.currentElement = element;
        event.phase = UIEvent.EventPhase.AT_TARGET;
        close(event);
        // a scope stays where it is and is open again as soon as it has the focus
        if (escape == null && open != null && !contains(mui.getFocusedElement())) {
            open = null;
            mui.openPopups().remove(this);
        }
    }
}
