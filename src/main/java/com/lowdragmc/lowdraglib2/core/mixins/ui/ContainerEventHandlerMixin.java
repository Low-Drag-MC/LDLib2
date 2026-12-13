package com.lowdragmc.lowdraglib2.core.mixins.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.lowdragmc.lowdraglib2.gui.holder.IAbstractContainerScreenExt;
import com.lowdragmc.lowdraglib2.gui.holder.IModularUIHolder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.MouseButtonEvent;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

@Mixin(ContainerEventHandler.class)
public interface ContainerEventHandlerMixin extends GuiEventListener {

    @Shadow
    List<? extends GuiEventListener> children();

    @Shadow
    void setFocused(final @Nullable GuiEventListener focused);

    @Shadow
    void setDragging(boolean dragging);

    @Shadow
    Optional<GuiEventListener> getChildAt(double x, double y);

    /**
     * The UI gets the click before the other children, whether or not it is the child under the pointer. A click on
     * the UI that nothing in it took goes to no other child.
     */
    @Inject(method = "mouseClicked", at = @At(value = "HEAD"), cancellable = true)
    private void ldlib2$mouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        for (var child : children()) {
            if (child instanceof IModularUIHolder holder) {
                var mui = holder.getModularUI();
                if (mui == null) continue;
                var widget = ModularUIClientAccess.getWidget(mui);
                if (widget.mouseClicked(event, doubleClick)) {
                    if (this instanceof IAbstractContainerScreenExt screen) {
                        screen.ldlib2$markUiTookInput();
                    }
                    if (child.shouldTakeFocusAfterInteraction()) {
                        setFocused(widget);
                        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                            setDragging(true);
                        }
                    }
                    cir.setReturnValue(true);
                    return;
                }
                // if mouse clicked on the widget itself, ignore the event
                var hovered = getChildAt(event.x(), event.y());
                if (hovered.isPresent() && hovered.get() == widget) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
    }

    @Inject(method = "mouseReleased", at = @At(value = "RETURN", ordinal = 1), cancellable = true)
    private void ldlib2$mouseReleased(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) return;
        if (getChildAt(event.x(), event.y()).orElse(null) instanceof ModularUIWidget widget) {
            cir.setReturnValue(widget.mouseReleased(event));
        }
    }

    /**
     * A container screen gives the scroll to its UI first, then to the slot under the pointer, such as a bundle in
     * it: the screen's own dispatch would not reach that slot, as the UI widget is the child under the pointer
     * wherever the UI is.
     */
    @Inject(method = "mouseScrolled", at = @At(value = "HEAD"), cancellable = true)
    private void ldlib2$mouseScrolled(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        if (!(this instanceof IAbstractContainerScreenExt screen)) return;
        boolean hasUi = false;
        for (var child : children()) {
            if (child instanceof IModularUIHolder holder) {
                var mui = holder.getModularUI();
                if (mui == null) continue;
                hasUi = true;
                if (ModularUIClientAccess.getWidget(mui).mouseScrolled(x, y, scrollX, scrollY)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
        if (hasUi && screen.ldlib2$scrollHoveredSlot(x, y, scrollX, scrollY)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseDragged", at = @At(value = "HEAD"), cancellable = true)
    private void ldlib2$mouseDragged(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        for (var child : children()) {
            if (child instanceof IModularUIHolder holder) {
                var mui = holder.getModularUI();
                if (mui != null && ModularUIClientAccess.getWidget(mui).mouseDragged(event, dx, dy)) {
                    cir.setReturnValue(true);
                }
            }
        }
    }

    @Override
    default void mouseMoved(double mouseX, double mouseY) {
        for (var child : children()) {
            if (child instanceof IModularUIHolder holder) {
                var mui = holder.getModularUI();
                if (mui == null) continue;
                ModularUIClientAccess.getWidget(mui).mouseMoved(mouseX, mouseY);
            }
        }
    }
}
