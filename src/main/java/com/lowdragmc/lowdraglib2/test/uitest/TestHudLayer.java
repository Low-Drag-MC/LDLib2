package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.gui.hud.ModularHudLayer;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.jetbrains.annotations.Nullable;

/**
 * A HUD layer above all the others that draws the ModularUI a scenario puts on it, so a scenario can test the
 * real HUD path rather than a screen. Registered in a dev environment only; render thread only.
 */
@EventBusSubscriber(modid = LDLib2.MOD_ID, value = Dist.CLIENT)
public final class TestHudLayer {
    @Nullable
    private static ModularUI shown;

    private TestHudLayer() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        if (Platform.isDevEnv()) {
            event.registerAboveAll(LDLib2.id("uitest_hud"), (ModularHudLayer) () -> shown);
        }
    }

    /** Puts {@code ui} on the HUD, removing the one it replaces. */
    static void show(ModularUI ui) {
        hide();
        shown = ui;
    }

    /** Takes the UI off the HUD and removes it; does nothing when there is none. */
    static void hide() {
        var ui = shown;
        shown = null;
        if (ui != null) ui.onRemoved();
    }
}
