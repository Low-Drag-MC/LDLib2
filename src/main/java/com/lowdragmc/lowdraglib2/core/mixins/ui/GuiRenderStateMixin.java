package com.lowdragmc.lowdraglib2.core.mixins.ui;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGuiRenderStateExt;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.FrameLayers;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIBatching;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/// Two things about the layers a GUI frame is recorded in: {@link UIBatching} picks the one an element goes on, and the
/// place the game's copy for {@code GameFrameCapture} is taken is remembered; see {@link GuiRendererMixin} for where
/// that is acted on.
@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin implements IGuiRenderStateExt {
    @Shadow @Final private List<GuiRenderState.Node> strata;
    @Shadow private GuiRenderState.Node current;
    @Shadow private int firstStratumAfterBlur;

    @Shadow private @Nullable ScreenRectangle lastElementBounds;

    @Shadow public abstract void nextStratum();

    @Shadow public abstract void up();

    @Shadow protected abstract void traverse(Consumer<GuiRenderState.Node> consumer, GuiRenderState.TraverseRange range);

    @Unique
    private int ldlib2$frameCaptureStratum = Integer.MAX_VALUE;
    /// The mode this frame is sorted by, once it has an element.
    @Unique
    private UIBatching.@Nullable Mode ldlib2$batching;
    @Unique
    private @Nullable FrameLayers ldlib2$frameLayers;
    /// Whether the renderer is filling the layers in, with nothing left to be placed.
    @Unique
    private boolean ldlib2$placed;
    /// The layers of the stratum elements are being added to, from the bottom.
    @Unique
    private final List<GuiRenderState.Node> ldlib2$layers = new ArrayList<>();

    @Override
    public void ldlib2$markFrameCaptureBoundary() {
        if (ldlib2$frameCaptureStratum != Integer.MAX_VALUE) return;
        // a stratum of its own, so nothing extracted from here on can land in a node the copy draws
        nextStratum();
        ldlib2$frameCaptureStratum = strata.size() - 1;
    }

    @Override
    public int ldlib2$getFrameCaptureStratum() {
        return ldlib2$frameCaptureStratum;
    }

    @Override
    public int ldlib2$getFirstStratumAfterBlur() {
        return firstStratumAfterBlur;
    }

    @Override
    public void ldlib2$setFirstStratumAfterBlur(int stratum) {
        firstStratumAfterBlur = stratum;
    }

    @Inject(method = "findAppropriateNode", at = @At("HEAD"), cancellable = true)
    private void ldlib2$findLayer(ScreenArea area, CallbackInfoReturnable<Boolean> cir) {
        var bounds = area.bounds();
        if (bounds == null) return;
        if (ldlib2$batching == null) ldlib2$batching = UIBatching.mode();
        switch (ldlib2$batching) {
            case OFF -> {
                return;
            }
            case IN_ORDER -> up();
            case ON, VERIFY -> {
                int layer = ldlib2$layersOfTopStratum().place(area, bounds);
                current = ldlib2$layer(layer);
                if (ldlib2$batching == UIBatching.Mode.VERIFY) {
                    UIBatching.verify(area, layer, ldlib2$layers);
                }
            }
        }
        lastElementBounds = bounds;
        cir.setReturnValue(true);
    }

    @Unique
    private FrameLayers ldlib2$layersOfTopStratum() {
        var frame = ldlib2$frameLayers;
        if (frame == null) frame = ldlib2$frameLayers = FrameLayers.acquire();
        var stratum = strata.getLast();
        if (ldlib2$layers.isEmpty() || ldlib2$layers.getFirst() != stratum) {
            var surface = UISurface.current();
            frame.beginStratum(surface.guiScaledWidth(), surface.guiScaledHeight());
            ldlib2$layers.clear();
            ldlib2$layers.add(stratum);
        }
        return frame;
    }

    @Unique
    private GuiRenderState.Node ldlib2$layer(int layer) {
        while (ldlib2$layers.size() <= layer) {
            current = ldlib2$layers.getLast();
            up();
            ldlib2$layers.add(current);
        }
        return ldlib2$layers.get(layer);
    }

    @Inject(method = {"forEachItem", "forEachText", "forEachPictureInPicture"}, at = @At("HEAD"))
    private void ldlib2$endPlacing(Consumer<?> consumer, CallbackInfo ci) {
        ldlib2$placed = true;
    }

    @Inject(method = "addBlitToCurrentLayer", at = @At("TAIL"))
    private void ldlib2$coverBlit(BlitRenderState blit, CallbackInfo ci) {
        ldlib2$coverOnCurrentLayer(blit.bounds());
    }

    @Inject(method = "addGlyphToCurrentLayer", at = @At("TAIL"))
    private void ldlib2$coverGlyph(GuiElementRenderState glyph, CallbackInfo ci) {
        ldlib2$coverOnCurrentLayer(glyph.bounds());
    }

    /// What is put on the current layer by hand is placed over nothing, but later elements still have to go above it.
    /// Without bounds it goes with the element before it.
    @Unique
    private void ldlib2$coverOnCurrentLayer(@Nullable ScreenRectangle bounds) {
        if (ldlib2$placed) return;
        if (bounds == null) bounds = lastElementBounds;
        if (ldlib2$batching == null) ldlib2$batching = UIBatching.mode();
        if (bounds == null || !ldlib2$batching.searchesLayers()) return;
        var frame = ldlib2$layersOfTopStratum();
        while (!ldlib2$layers.contains(current)) {
            var above = ldlib2$layers.getLast().up;
            if (above == null) return;
            ldlib2$layers.add(above);
        }
        frame.cover(bounds, ldlib2$layers.indexOf(current));
    }

    /// Vanilla compares elements with each other; numbered by how they are drawn they only have to be dealt out, and
    /// the end of one layer can be made to run on into the next.
    @Inject(method = "sortElements", at = @At("HEAD"), cancellable = true)
    private void ldlib2$sortLayers(Comparator<GuiElementRenderState> order, CallbackInfo ci) {
        if (ldlib2$frameLayers == null || SharedConstants.DEBUG_SHUFFLE_UI_RENDERING_ORDER) return;
        traverse(ldlib2$frameLayers::collect, GuiRenderState.TraverseRange.ALL);
        ldlib2$frameLayers.sort(order);
        ci.cancel();
    }

    @Inject(method = "reset", at = @At("TAIL"))
    private void ldlib2$resetFrame(CallbackInfo ci) {
        ldlib2$frameCaptureStratum = Integer.MAX_VALUE;
        ldlib2$batching = null;
        ldlib2$layers.clear();
        ldlib2$placed = false;
        if (ldlib2$frameLayers != null) {
            ldlib2$frameLayers.release();
            ldlib2$frameLayers = null;
        }
    }
}
