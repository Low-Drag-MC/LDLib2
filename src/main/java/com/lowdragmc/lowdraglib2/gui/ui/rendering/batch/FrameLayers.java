package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.IPreciseScissor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The layers of one {@link GuiRenderState}: which one an element goes on, and in what order each is drawn. */
@ApiStatus.Internal
public final class FrameLayers {
    private static final List<FrameLayers> FREE = new ArrayList<>();

    private final BatchKeys keys = new BatchKeys();
    private final LayerIndex index = new LayerIndex();
    private final LayerSorter<GuiElementRenderState> sorter = new LayerSorter<>(keys::of);
    private final List<List<GuiElementRenderState>> sorting = new ArrayList<>();

    private FrameLayers() {
    }

    /** Layers to use until {@link #release}. Shared because visual layers and windows start a render state each frame. */
    public static FrameLayers acquire() {
        return FREE.isEmpty() ? new FrameLayers() : FREE.removeLast();
    }

    public void release() {
        index.clear(1, 1);
        keys.clear();
        sorting.clear();
        FREE.add(this);
    }

    /** Forgets the elements, for a new stratum: nothing on it is ever drawn below the last one's. */
    public void beginStratum(float screenWidth, float screenHeight) {
        index.clear(screenWidth, screenHeight);
    }

    /** The layer of the stratum, from the bottom, that {@code area} belongs on; it counts as being there from now on. */
    public int place(ScreenArea area, ScreenRectangle bounds) {
        var box = IPreciseScissor.clipOf(bounds);
        return index.place(UIBatching.key(area, keys), box.left(), box.top(), box.right(), box.bottom());
    }

    /** Keeps whatever is placed over {@code bounds} from now on above {@code layer}, where something was put by hand. */
    public void cover(ScreenRectangle bounds, int layer) {
        var box = IPreciseScissor.clipOf(bounds);
        index.add(LayerIndex.ALONE, box.left(), box.top(), box.right(), box.bottom(), layer);
    }

    /** Takes the next layer {@link #sort} is about, bottom to top. */
    public void collect(GuiRenderState.Node layer) {
        if (layer.elementStates != null) sorting.add(layer.elementStates);
        // drawn after the layer's elements, so none of those runs on into the next layer
        if (layer.glyphStates != null) sorting.add(List.of());
    }

    public void sort(Comparator<GuiElementRenderState> order) {
        sorter.sort(sorting, order);
        sorting.clear();
    }
}
