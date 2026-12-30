package com.lowdragmc.lowdraglib2.uitest;

import com.lowdragmc.lowdraglib2.gui.ui.utils.CursorState;
import com.lowdragmc.lowdraglib2.uitest.mp.MPRunConfig;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

/**
 * Whether this client was launched by the UI test harness, and so shares its machine with somebody who is
 * using it. Read from the launch properties alone, so it answers from before the game window exists until the
 * process ends, not only while scenarios run.
 *
 * <p>A client launched that way never takes the keyboard focus or the mouse on its own. Once somebody clicks
 * into its window - to look around in one kept open with {@code -PldTestKeepOpen}, say - it behaves like any
 * other client until they leave it. {@link InputMode#REAL} is the exception: it needs both from the start.
 */
@OnlyIn(Dist.CLIENT)
public final class HarnessClient {

    private static final boolean BACKGROUND = isLaunchedByHarness()
            && !InputMode.REAL.name().equalsIgnoreCase(System.getProperty(RunConfig.PROP_INPUT_MODE, "").trim());
    private static final boolean HIDDEN = BACKGROUND && Boolean.getBoolean(RunConfig.PROP_HEADLESS);

    private HarnessClient() {
    }

    private static boolean isLaunchedByHarness() {
        return isSet(RunConfig.PROP_RUN) || isSet(RunConfig.PROP_RECORDINGS) || isSet(RunConfig.PROP_LIVE)
                || isSet(MPRunConfig.PROP_ROLE) && isSet(MPRunConfig.PROP_HUB);
    }

    private static boolean isSet(String property) {
        return !System.getProperty(property, "").isBlank();
    }

    /** Whether the harness launched this client to run in the background. */
    public static boolean isBackground() {
        return BACKGROUND;
    }

    /** Whether no window of this client may ever be shown ({@code -PldTestHeadless}). */
    public static boolean isHidden() {
        return HIDDEN;
    }

    /**
     * Whether this client may take the operating system's focus. Ask before calling {@code glfwFocusWindow}
     * yourself: GLFW is not something LDLib2 can intercept.
     */
    public static boolean mayTakeFocus() {
        return !isUnattended();
    }

    /**
     * Whether this client may capture, hide or move the physical mouse. {@code InputConstants.grabOrReleaseMouse}
     * and {@code MouseHandler#grabMouse} already do nothing while it may not; ask before calling GLFW directly.
     */
    public static boolean mayTakeMouse() {
        return CursorState.getSource() == null && !isUnattended();
    }

    private static boolean isUnattended() {
        return BACKGROUND && (HIDDEN || GLFW.glfwGetWindowAttrib(Minecraft.getInstance().getWindow().getWindow(),
                GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE);
    }
}
