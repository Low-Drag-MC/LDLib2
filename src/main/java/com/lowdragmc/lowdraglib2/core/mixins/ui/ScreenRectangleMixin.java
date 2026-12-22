package com.lowdragmc.lowdraglib2.core.mixins.ui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IPreciseScissor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.PreciseScissor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.PreciseScissor.ClipRect;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.ElementArea;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/// Lets a `ScreenRectangle` carry the unrounded clip it was rounded from, so the gui renderer can
/// quantise once against the physical pixel grid instead of inheriting a decision already made at a
/// third of the resolution. See {@link PreciseScissor}.
///
/// One nullable reference, not a flag plus four floats: `ScreenRectangle` is allocated per element
/// bound, per intersection and per transform, thousands of times a frame. It is 24 bytes today
/// (header, a `ScreenPosition` reference, two ints); one reference takes it to 32 after alignment,
/// where a flag plus four floats would take it to 48. Only scissor rectangles pushed by LDLib and the
/// bounds of its elements ever allocate a `ClipRect`.
///
/// Those are attached by `GUIContext#enableScissor` and {@link ElementArea}, so `intersection` is left
/// alone, which is what keeps the shared `ScreenRectangle.empty()` singleton clean. `equals` and
/// `hashCode` are untouched: they are a record's value equality, relied on well outside the gui
/// renderer, and `GuiRenderer#scissorChanged` is hooked instead.
@Mixin(ScreenRectangle.class)
public abstract class ScreenRectangleMixin implements IPreciseScissor {

    // No initialiser: that would make Mixin inject into the record's canonical constructor.
    @Unique
    private @Nullable ClipRect ldlib2$clip;

    @Override
    public @Nullable ClipRect ldlib2$preciseClip() {
        return this.ldlib2$clip;
    }

    @Override
    public void ldlib2$setPreciseClip(@Nullable ClipRect clip) {
        this.ldlib2$clip = clip;
    }

    /// Vanilla bounds an element under a pose by `floor(min)` and `ceil(max - min)`, which ends before
    /// `max` whenever `min` is not whole. An item or a vanilla string in a zoomed view then counts as
    /// clear of what its last fraction of a gui pixel covers, and is sorted under it.
    @WrapOperation(method = "transformMaxBounds",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I", ordinal = 0))
    private int ldlib2$roundRightOut(float width, Operation<Integer> original,
                                     @Local(ordinal = 0) float minX, @Local(ordinal = 1) float maxX) {
        return original.call(maxX) - Mth.floor(minX);
    }

    @WrapOperation(method = "transformMaxBounds",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I", ordinal = 1))
    private int ldlib2$roundBottomOut(float height, Operation<Integer> original,
                                      @Local(ordinal = 2) float minY, @Local(ordinal = 3) float maxY) {
        return original.call(maxY) - Mth.floor(minY);
    }
}
