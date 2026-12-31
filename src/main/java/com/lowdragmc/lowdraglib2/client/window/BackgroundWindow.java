package com.lowdragmc.lowdraglib2.client.window;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.loading.FMLConfig;
import org.lwjgl.glfw.GLFW;

import java.util.function.LongSupplier;

/**
 * Opens the game window of a client that runs in the background, see {@link HarnessClient}: without the focus,
 * and not at all to the eye when it is hidden.
 *
 * <p>Only works in full with FML's early window turned off, which the harness's Gradle wiring does. That window
 * is shown and focused before any mod is loaded, so all that can be done about it is hiding it here, when the
 * game takes it over. Turning it off has a cost of its own that this makes up for: FML asks for the newest OpenGL
 * the driver has, Minecraft only for 3.2, and anything that uses instancing or compute would miss its functions.
 */
@OnlyIn(Dist.CLIENT)
public final class BackgroundWindow {

    /** Newest first, the order FML's early window asks in. */
    private static final int[][] GL_VERSIONS = {{4, 6}, {4, 5}, {4, 4}, {4, 3}, {4, 2}, {4, 1}, {4, 0}, {3, 3}};

    private BackgroundWindow() {
    }

    /**
     * Creates the game window, or takes over FML's.
     *
     * @param create does it the ordinary way, with the window hints Minecraft has already set
     */
    public static long open(LongSupplier create) {
        if (!HarnessClient.isBackground()) return create.getAsLong();
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        if (HarnessClient.isHidden()) GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);

        var early = FMLConfig.getBoolConfigValue(FMLConfig.ConfigValue.EARLY_WINDOW_CONTROL);
        long handle = early ? create.getAsLong() : openNewest(create);
        if (early) {
            LDLib2.LOGGER.warn("[uitest] FML's early window is on, so this client was shown and focused while it "
                    + "started. Set earlyWindowControl = false in config/fml.toml; the OpenGL version stays the same");
        }
        if (HarnessClient.isHidden()) GLFW.glfwHideWindow(handle);
        return handle;
    }

    private static long openNewest(LongSupplier create) {
        // Minecraft's callback turns every GLFW error into a crash, and a refused version is one
        var crashOnError = GLFW.glfwSetErrorCallback(null);
        try {
            for (var version : GL_VERSIONS) {
                GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, version[0]);
                GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, version[1]);
                long handle = create.getAsLong();
                if (handle != 0) {
                    LDLib2.LOGGER.info("[uitest] opened the game window in the background, OpenGL {}.{}", version[0], version[1]);
                    return handle;
                }
            }
        } finally {
            GLFW.glfwSetErrorCallback(crashOnError);
        }
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        return create.getAsLong();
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
