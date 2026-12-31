package com.lowdragmc.lowdraglib2.client.window;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import net.neoforged.fml.loading.EarlyLoadingScreenController;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Rect;
import org.lwjgl.system.MemoryStack;

/**
 * Opens the game window of a client that runs in the background, see {@link HarnessClient}: without the focus,
 * and not at all to the eye when it is hidden.
 *
 * <p>Only works in full with FML's early window turned off, which the harness's Gradle wiring does. That window
 * is one of its own, shown and focused before any mod is loaded, so nothing here could stop it.
 */
public final class BackgroundWindow {

    private BackgroundWindow() {
    }

    /**
     * Prepares for the game window to be created.
     *
     * @param flags the SDL window flags Minecraft creates it with
     * @return those to create it with instead
     */
    public static long prepare(long flags) {
        if (!HarnessClient.isBackground()) return flags;
        if (EarlyLoadingScreenController.current() != null) {
            LDLib2.LOGGER.warn("[uitest] FML's early window is on, so this client was shown and focused while it "
                    + "started. Set earlyWindowControl = false in config/fml.toml");
        }
        // for good: a window created visible is shown by SDL itself, one created hidden by whoever gets to it first
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN, "0");
        return HarnessClient.isHidden() ? flags | SDLVideo.SDL_WINDOW_HIDDEN : flags;
    }

    /**
     * Sizes the window to the usable area of its display, as maximizing would, but without activating it.
     * Leaves the window alone if the platform cannot say how big that area is.
     */
    public static void fillWorkArea(long handle) {
        var display = SDLVideo.SDL_GetDisplayForWindow(handle);
        if (display == 0) display = SDLVideo.SDL_GetPrimaryDisplay();
        if (display == 0) return;
        try (var stack = MemoryStack.stackPush()) {
            var area = SDL_Rect.malloc(stack);
            if (!SDLVideo.SDL_GetDisplayUsableBounds(display, area)) return;
            // The frame - title bar and borders - sits outside the content area the size below applies to.
            var top = stack.callocInt(1);
            var left = stack.callocInt(1);
            var bottom = stack.callocInt(1);
            var right = stack.callocInt(1);
            SDLVideo.SDL_GetWindowBordersSize(handle, top, left, bottom, right);
            var width = area.w() - left.get(0) - right.get(0);
            var height = area.h() - top.get(0) - bottom.get(0);
            if (width <= 0 || height <= 0) return;
            SDLVideo.SDL_SetWindowPosition(handle, area.x() + left.get(0), area.y() + top.get(0));
            SDLVideo.SDL_SetWindowSize(handle, width, height);
        }
    }
}
