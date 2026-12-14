package com.lowdragmc.lowdraglib2.core.mixins.ui;

import com.lowdragmc.lowdraglib2.gui.holder.IAbstractContainerScreenExt;
import com.lowdragmc.lowdraglib2.gui.holder.IItemSlotHolderMenu;
import com.lowdragmc.lowdraglib2.gui.holder.IModularUIHolder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIWidget;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A menu's {@link ItemSlot}s are drawn, hovered and given tooltips by the UI that holds them, wherever its layout puts
 * them, while the screen keeps clicking them through its own {@link SlotWidget}s. So the widgets of those slots are
 * hidden, which keeps the screen from drawing them, from finding them under the pointer and from focusing them, and the
 * slot under the pointer is the one the UI's hovered element shows.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin<T extends AbstractContainerMenu> extends Screen
        implements ContainerEventHandler, IAbstractContainerScreenExt {

    @Shadow
    public abstract T getMenu();

    @Shadow
    public abstract int getImageWidth();

    @Shadow
    public abstract int getLeftPos();

    @Shadow
    public abstract int getTopPos();

    @Shadow
    @Final
    private List<SlotGroup> slotGroups;

    @Shadow
    private boolean skipNextRelease;

    @Shadow
    private boolean doubleclick;

    @Shadow
    protected abstract @Nullable SlotWidget getHoveredSlot();

    /** Widgets for slots the menu gained after the screen laid its own out. */
    @Unique
    private final Map<Slot, SlotWidget> ldlib2$lateSlotWidgets = new HashMap<>();

    /** The widgets hidden because the UI draws their slots, so only those are ever shown again. */
    @Unique
    private final Set<SlotWidget> ldlib2$hiddenSlotWidgets = Collections.newSetFromMap(new IdentityHashMap<>());

    /** The widget of the UI slot hovered last frame: a hidden widget never notices the pointer leaving it. */
    @Unique
    private @Nullable SlotWidget ldlib2$lastUiHoveredSlot;

    @Unique
    private int ldlib2$mouseReleasedMark = 0;

    /** Set while dispatching a click or key that the UI took; see {@link IAbstractContainerScreenExt#ldlib2$markUiTookInput()}. */
    @Unique
    private boolean ldlib2$uiTookInput;

    protected AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Override
    public int getLdlib2$mouseReleasedMark() {
        return ldlib2$mouseReleasedMark;
    }

    @Override
    public SlotWidget ldlib2$getSlotWidget(Slot slot) {
        for (var group : slotGroups) {
            for (var widget : group.children()) {
                if (widget.slot() == slot) {
                    return widget;
                }
            }
        }
        return ldlib2$lateSlotWidgets.computeIfAbsent(slot, s ->
                new SlotWidget(s, minecraft, getImageWidth(), getLeftPos(), getTopPos(), SlotWidget.defaultTooltip(minecraft)));
    }

    @Override
    public void ldlib2$markUiTookInput() {
        ldlib2$uiTookInput = true;
    }

    @Override
    public boolean ldlib2$scrollHoveredSlot(double x, double y, double scrollX, double scrollY) {
        var widget = getHoveredSlot();
        return widget != null && widget.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Unique
    private boolean ldlib2$hasUi() {
        return getMenu() instanceof IModularUIHolder holder && holder.getModularUI() != null;
    }

    /** Whether the UI on this screen's menu draws {@code slot}. */
    @Unique
    private boolean ldlib2$isUiSlot(Slot slot) {
        return ldlib2$hasUi() && getMenu() instanceof IItemSlotHolderMenu menu && menu.isItemSlot(slot);
    }

    /** Hides the widgets of the slots the UI draws, as the UI may have bound or let go of slots since. */
    @Unique
    private void ldlib2$hideUiSlots() {
        if (!ldlib2$hasUi() && ldlib2$hiddenSlotWidgets.isEmpty()) return;
        for (var group : slotGroups) {
            for (var widget : group.children()) {
                if (ldlib2$isUiSlot(widget.slot())) {
                    ldlib2$hiddenSlotWidgets.add(widget);
                    widget.setVisible(false);
                } else if (ldlib2$hiddenSlotWidgets.remove(widget)) {
                    widget.setVisible(true);
                }
            }
        }
    }

    @Unique
    private @Nullable SlotWidget ldlib2$uiHoveredSlot() {
        if (!(getMenu() instanceof IModularUIHolder holder) || holder.getModularUI() == null) return null;
        if (holder.getModularUI().getLastHoveredElement() instanceof ItemSlot itemSlot
                && itemSlot.getSlot().isActive() && ldlib2$isUiSlot(itemSlot.getSlot())) {
            return ldlib2$getSlotWidget(itemSlot.getSlot());
        }
        return null;
    }

    /** The screen laid out new widgets: the ones it had before are gone, late slots included. */
    @Inject(method = "setSlotWidgets", at = @At("RETURN"))
    private void ldlib2$slotWidgetsSet(List<SlotWidget> widgets, CallbackInfo ci) {
        ldlib2$lateSlotWidgets.clear();
        ldlib2$hiddenSlotWidgets.clear();
        ldlib2$lastUiHoveredSlot = null;
        // before the screen picks its initial focus, which must not land on a hidden widget
        ldlib2$hideUiSlots();
    }

    @Inject(method = "mouseClicked", at = @At(value = "HEAD"))
    private void ldlib2$mouseClickedHead(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        ldlib2$uiTookInput = false;
    }

    /**
     * A click the UI took ends there, before the screen's slot handling. Its release is skipped too, or releasing
     * outside the container's bounds would throw the carried stack.
     */
    @Inject(method = "mouseClicked", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"),
            cancellable = true)
    private void ldlib2$stopAfterUiClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (ldlib2$uiTookInput) {
            ldlib2$uiTookInput = false;
            skipNextRelease = true;
            doubleclick = false;
            cir.setReturnValue(true);
        }
    }

    /** The UI counts as part of the container, as the recipe book does, wherever it reaches. */
    @Inject(method = "hasClickedOutside", at = @At(value = "HEAD"), cancellable = true)
    private void ldlib2$hasClickedOutside(double mx, double my, CallbackInfoReturnable<Boolean> cir) {
        for (var child : children()) {
            if (child instanceof IModularUIHolder holder) {
                var mui = holder.getModularUI();
                if (mui != null && mui.getLastHoveredElement() != null) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
    }

    @Inject(method = "keyPressed", at = @At(value = "HEAD"))
    private void ldlib2$keyPressedHead(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        ldlib2$uiTookInput = false;
    }

    /** A key the focused UI handled is the UI's: the dispatch to the children is the one not behind isInputCaptured. */
    @ModifyExpressionValue(method = "keyPressed", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean ldlib2$noteUiKey(boolean handled) {
        if (handled && getFocused() instanceof ModularUIWidget) {
            ldlib2$uiTookInput = true;
        }
        return handled;
    }

    /** ...and ends there, before the inventory key closes the screen and the hotbar, pick and drop keys act on slots. */
    @Inject(method = "keyPressed", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/KeyMapping;isActiveAndMatches(Lnet/minecraft/client/input/KeyEvent;)Z"),
            cancellable = true)
    private void ldlib2$stopAfterUiKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (ldlib2$uiTookInput) {
            ldlib2$uiTookInput = false;
            cir.setReturnValue(true);
        }
    }

    // cause forge call mouseReleased twice, ContainerEventHandlerMixin will also be called twice.
    // we should cache result and return
    @Inject(method = "mouseReleased", at = @At(value = "HEAD"))
    private void ldlib2$mouseReleased(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        ldlib2$mouseReleasedMark++;
    }

    @Inject(method = "removed", at = @At(value = "RETURN"))
    private void ldlib2$removed(CallbackInfo ci) {
        for (var child : children()) {
            if (child instanceof IModularUIHolder holder) {
                var mui = holder.getModularUI();
                if (mui != null) {
                    mui.onRemoved();
                }
            }
        }
    }

    @Inject(method = "mouseDragged", at = @At(value = "HEAD"), cancellable = true)
    private void ldlib2$mouseDragged(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (getMenu() instanceof IModularUIHolder holder) {
            var mui = holder.getModularUI();
            if (mui != null && ModularUIClientAccess.getWidget(mui).mouseDragged(event, dx, dy)) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "containerTick", at = @At(value = "RETURN"))
    private void ldlib2$containerTick(CallbackInfo ci) {
        if (getMenu() instanceof IModularUIHolder holder) {
            var mui = holder.getModularUI();
            if (mui == null) return;
            mui.syncManager.tick();
        }
    }

    @Inject(method = "extractSlots", at = @At(value = "HEAD"))
    private void ldlib2$extractSlots(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        ldlib2$hideUiSlots();
        var hovered = ldlib2$uiHoveredSlot();
        if (ldlib2$lastUiHoveredSlot != null && ldlib2$lastUiHoveredSlot != hovered) {
            ldlib2$lastUiHoveredSlot.onStopHovering();
        }
        ldlib2$lastUiHoveredSlot = hovered;
    }

    @Inject(method = "getHoveredSlot", at = @At(value = "HEAD"), cancellable = true)
    private void ldlib2$getHoveredSlot(CallbackInfoReturnable<@Nullable SlotWidget> cir) {
        if (!ldlib2$hasUi()) return;
        ldlib2$hideUiSlots();
        var hovered = ldlib2$uiHoveredSlot();
        if (hovered != null) {
            cir.setReturnValue(hovered);
        }
        // otherwise the screen's own search, which passes over the hidden widgets
    }
}
