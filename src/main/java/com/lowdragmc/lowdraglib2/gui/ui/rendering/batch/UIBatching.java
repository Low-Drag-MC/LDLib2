package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.client.LDLibClientConfig;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IPreciseScissor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.PreciseScissor;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * How GUI elements are sorted into the layers Minecraft's GUI renderer draws one after another.
 *
 * <p>The renderer reorders the elements of one layer by clip, pipeline and texture, and draws neighbours that agree
 * on all three together, so elements that overlap must not share a layer unless they agree on them. The fewer layers a
 * frame takes, and the fewer clips its elements carry, the fewer draws it costs.
 */
@ApiStatus.Internal
public final class UIBatching {
    public enum Mode {
        ON,
        /** Minecraft's own search for a layer. */
        OFF,
        /** Every element in a layer of its own, on top of the last: the reference the others have to look like. */
        IN_ORDER,
        /** {@link #ON}, checked against every element of the frame; mistakes are logged and counted. */
        VERIFY;

        public boolean searchesLayers() {
            return this == ON || this == VERIFY;
        }
    }

    private static final int MAX_LOGGED = 20;
    @Nullable
    private static final Mode PROPERTY_MODE = parse(System.getProperty("ldlib2.ui.batching"));
    @Nullable
    private static Mode override;
    private static int violations;

    private UIBatching() {
    }

    /** Overrides the mode until called again; {@code null} goes back to the system property and the config. */
    public static void setOverride(@Nullable Mode mode) {
        override = mode;
    }

    public static Mode mode() {
        if (override != null) return override;
        if (PROPERTY_MODE != null) return PROPERTY_MODE;
        return LDLibClientConfig.uiBatching() ? Mode.ON : Mode.OFF;
    }

    /** What {@link LayerIndex} should know {@code area} by. */
    static int key(ScreenArea area, BatchKeys keys) {
        if (area instanceof GuiTextRenderState) return LayerIndex.LAST;
        return area instanceof GuiElementRenderState element && !SharedConstants.DEBUG_SHUFFLE_UI_RENDERING_ORDER
                ? keys.of(element) : LayerIndex.ALONE;
    }

    /**
     * Whether {@code above}, drawn on the layer of {@code below}, still ends up on top of it. Elements keep their order
     * when nothing they are sorted by tells them apart, and vanilla's text is drawn after everything else on its layer.
     */
    private static boolean canShareLayer(ScreenArea below, ScreenArea above) {
        if (above instanceof GuiTextRenderState) return true;
        return below instanceof GuiElementRenderState a && above instanceof GuiElementRenderState b
                && a.pipeline().pipeline() == b.pipeline().pipeline()
                && BatchKeys.sameClip(a.scissorArea(), b.scissorArea())
                && a.textureSetup().equals(b.textureSetup())
                && !SharedConstants.DEBUG_SHUFFLE_UI_RENDERING_ORDER;
    }

    /** Checks an element about to go on {@code layer} against everything already on the layers of its stratum. */
    public static void verify(ScreenArea area, int layer, List<GuiRenderState.Node> layers) {
        for (int i = layer; i < layers.size(); i++) {
            var node = layers.get(i);
            verify(area, layer, i, node.elementStates);
            verify(area, layer, i, node.itemStates);
            verify(area, layer, i, node.textStates);
            verify(area, layer, i, node.picturesInPictureStates);
        }
    }

    private static void verify(ScreenArea area, int layer, int otherLayer, @Nullable List<? extends ScreenArea> others) {
        if (others == null) return;
        var box = IPreciseScissor.clipOf(area.bounds());
        for (var other : others) {
            var covered = IPreciseScissor.clipOf(other.bounds());
            if (covered == null || PreciseScissor.intersect(box, covered) == null
                    || otherLayer == layer && canShareLayer(other, area)) {
                continue;
            }
            if (violations++ < MAX_LOGGED) {
                LDLib2.LOGGER.error("[ui batching] on layer {}, over one on layer {}: {} over {}",
                        layer, otherLayer, area, other);
            }
        }
    }

    /** How many elements {@link Mode#VERIFY} found in the wrong layer. */
    public static int violations() {
        return violations;
    }

    @Nullable
    private static Mode parse(@Nullable String value) {
        if (value == null) return null;
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "off", "false" -> Mode.OFF;
            case "in_order" -> Mode.IN_ORDER;
            case "verify" -> Mode.VERIFY;
            default -> Mode.ON;
        };
    }
}
