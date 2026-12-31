package com.lowdragmc.lowdraglib2.client.window;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import org.lwjgl.glfw.GLFW;

/**
 * Opens the game window of a client that runs in the background, see {@link HarnessClient}: without the focus,
 * and not at all to the eye when it is hidden.
 *
 * <p>Only works in full with FML's early window turned off, which the harness's Gradle wiring does. That window
 * is shown and focused before any mod is loaded, so all that can be done about it is hiding it here, when the
 * game takes it over. The game asks for the same OpenGL as FML does, so nothing else changes without it.
 */
public final class BackgroundWindow {

    private BackgroundWindow() {
    }

    /** Prepares for the game window to be created. Call it once Minecraft has set its own window hints. */
    public static void applyHints() {
        if (!HarnessClient.isBackground()) return;
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        if (HarnessClient.isHidden()) GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
    }

    /** The game window is the one FML opened early. */
    public static void takeOver(long handle) {
        if (!HarnessClient.isBackground()) return;
        LDLib2.LOGGER.warn("[uitest] FML's early window is on, so this client was shown and focused while it "
                + "started. Set earlyWindowControl = false in config/fml.toml");
        if (HarnessClient.isHidden()) GLFW.glfwHideWindow(handle);
    }

    /**
     * Sizes the window to the monitor's work area, as maximising would, but without activating it.
     * Leaves the window alone if the platform cannot say how big that area is.
     */
    public static void fillWorkArea(long handle) {
        var monitor = GLFW.glfwGetPrimaryMonitor();
        if (monitor == 0L) return;
        int[] areaX = new int[1], areaY = new int[1], areaWidth = new int[1], areaHeight = new int[1];
        GLFW.glfwGetMonitorWorkarea(monitor, areaX, areaY, areaWidth, areaHeight);
        // The frame - title bar and borders - sits outside the content area the size below applies to.
        int[] left = new int[1], top = new int[1], right = new int[1], bottom = new int[1];
        GLFW.glfwGetWindowFrameSize(handle, left, top, right, bottom);
        var width = areaWidth[0] - left[0] - right[0];
        var height = areaHeight[0] - top[0] - bottom[0];
        if (width <= 0 || height <= 0) return;
        GLFW.glfwSetWindowPos(handle, areaX[0] + left[0], areaY[0] + top[0]);
        GLFW.glfwSetWindowSize(handle, width, height);
    }
}
