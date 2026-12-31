package com.lowdragmc.lowdraglib2.uitest.input;

import com.lowdragmc.lowdraglib2.core.mixins.accessor.MouseHandlerAccessor;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.utils.CursorOverlay;
import com.lowdragmc.lowdraglib2.gui.ui.utils.CursorState;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.lowdragmc.lowdraglib2.gui.ui.utils.PrivateClipboard;
import com.lowdragmc.lowdraglib2.gui.ui.utils.RawInputGate;
import com.lowdragmc.lowdraglib2.uitest.InputMode;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.sdl.SDLMouse;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Delivers one primitive input event. Gestures (click, drag, type) are built out of these by the
 * scenario builder, one primitive per step so that each gets its own rendered frame.
 *
 * <p>All coordinates are GUI-scaled screen space — the same space
 * {@link Screen#mouseClicked(double, double, int)} takes, and the space {@code ElementBounds}
 * produces.
 */
public abstract class InputDriver {

    /**
     * Where the cursor starts, and where it parks between runs: far enough outside the window that
     * nothing is hovered. Not {@code 0, 0}, which is the top-left corner of a maximised editor — a
     * tab or a menu bar, silently hovered from the first frame and visible in every screenshot.
     */
    private static final float PARKED = -10_000f;

    /** The logical cursor position, kept so relative moves and drag deltas have something to work from. */
    protected float cursorX;
    protected float cursorY;
    /** The position the last {@code mouseMoved}/{@code mouseDragged} was dispatched at. */
    protected float dispatchedX;
    protected float dispatchedY;
    /**
     * Keys the harness considers held. Backs the {@link KeyState} override so that
     * {@code UIElement.isShiftDown()} and friends see synthetic modifiers — {@code SDL_GetKeyboardState}
     * reads the physical keyboard, which nothing inside the process can move.
     */
    private final IntOpenHashSet heldKeys = new IntOpenHashSet();
    /** Kept so {@link #uninstall()} can prove the installed override is this driver's. */
    @Nullable
    private KeyState.Source keyStateSource;
    /** Kept for the same reason as {@link #keyStateSource}. Never installed by {@link RealInputDriver}. */
    @Nullable
    private CursorState.Source cursorSource;
    @Nullable
    protected InputListener listener;

    public static InputDriver of(InputMode mode) {
        return mode == InputMode.REAL ? new RealInputDriver() : new SyntheticInputDriver();
    }

    /**
     * Whether this driver owns the logical pointer rather than moving the physical one. False only
     * in {@link InputMode#REAL}, whose whole point is to go through Minecraft's own cursor pipeline
     * — which is also why that mode still needs the window focused and still moves the user's mouse.
     */
    protected boolean usesVirtualCursor() {
        return true;
    }

    /**
     * Routes {@link KeyState} and {@link PrivateClipboard}, and for every mode but {@link InputMode#REAL}
     * also {@link CursorState} and {@link RawInputGate}, through this driver. Must be paired with
     * {@link #uninstall()}; a leaked override makes the real keyboard and mouse stop working.
     */
    public void install() {
        if (keyStateSource == null) {
            keyStateSource = heldKeys::contains;
        }
        KeyState.setSource(keyStateSource);
        PrivateClipboard.take(this);
        if (!usesVirtualCursor()) return;

        cursorX = dispatchedX = PARKED;
        cursorY = dispatchedY = PARKED;
        if (cursorSource == null) {
            cursorSource = new CursorState.Source() {
                @Override
                public float cursorX() {
                    return cursorX;
                }

                @Override
                public float cursorY() {
                    return cursorY;
                }
            };
        }
        CursorState.setSource(cursorSource);
        // A run that died mid-capture leaves it hidden, and the flag outlives the run.
        CursorOverlay.setHidden(false);
        RawInputGate.block(this);
        dropMouseGrabWithoutWarping();
    }

    public void uninstall() {
        heldKeys.clear();
        if (keyStateSource != null) {
            // Only ours, so an overlapping owner's override survives our teardown.
            KeyState.clearSource(keyStateSource);
        }
        if (cursorSource != null) {
            CursorState.clearSource(cursorSource);
        }
        PrivateClipboard.release(this);
        RawInputGate.unblock(this);
    }

    /**
     * An interactive run started with no screen open begins with the pointer already captured, and
     * the first screen a scenario opens would then have {@code MouseHandler#releaseMouse} warp it to
     * the window centre. Drop the grab here instead, leaving the pointer where its owner left it.
     */
    private static void dropMouseGrabWithoutWarping() {
        var minecraft = Minecraft.getInstance();
        if (!minecraft.mouseHandler.isMouseGrabbed()) return;
        // Relative mode off without the warp vanilla's own releaseMouse performs.
        SDLMouse.SDL_SetWindowRelativeMouseMode(minecraft.getWindow().handle(), false);
        if (minecraft.mouseHandler instanceof MouseHandlerAccessor accessor) {
            accessor.setMouseGrabbed(false);
        }
    }

    /** Observes every primitive this driver delivers from now on; {@code null} stops observing. */
    public void setListener(@Nullable InputListener listener) {
        this.listener = listener;
    }

    /** Where the logical cursor is, in GUI-scaled screen space. Negative while parked off screen. */
    public float cursorX() {
        return cursorX;
    }

    public float cursorY() {
        return cursorY;
    }

    protected void markHeld(int keyCode, boolean held) {
        if (held) {
            heldKeys.add(keyCode);
        } else {
            heldKeys.remove(keyCode);
        }
    }

    /** The modifier bitmask implied by the currently held keys, for events that carry one. */
    public int heldModifiers() {
        int modifiers = 0;
        if (heldKeys.contains(InputConstants.KEY_LSHIFT) || heldKeys.contains(InputConstants.KEY_RSHIFT)) {
            modifiers |= InputConstants.MOD_SHIFT;
        }
        if (heldKeys.contains(InputConstants.KEY_LCONTROL) || heldKeys.contains(InputConstants.KEY_RCONTROL)) {
            modifiers |= InputConstants.MOD_CONTROL;
        }
        if (heldKeys.contains(InputConstants.KEY_LALT) || heldKeys.contains(InputConstants.KEY_RALT)) {
            modifiers |= InputConstants.MOD_ALT;
        }
        return modifiers;
    }

    /**
     * Moves the cursor without telling the UI about it. Used as the first half of a two-step gesture,
     * where the hover has to settle before the event is dispatched.
     */
    public abstract void placeCursor(float x, float y);

    /** Moves the cursor and dispatches {@code mouseMoved}, so hover enter/leave fire. */
    public abstract void moveTo(float x, float y);

    /** Dispatches {@code mouseMoved} + {@code mouseDragged} with the delta since the last dispatch. */
    public abstract void dragTo(float x, float y, int button);

    public abstract void mouseDown(float x, float y, int button);

    public abstract void mouseUp(float x, float y, int button);

    public abstract void scroll(float x, float y, double amount);

    public abstract void keyDown(int keyCode, int modifiers);

    public abstract void keyUp(int keyCode, int modifiers);

    public abstract void charTyped(char codePoint, int modifiers);

    /**
     * Makes the UI's cached hover match the given position.
     *
     * <p>Nothing on {@code ModularUIWidget} hit-tests: every mouse method routes to
     * {@code getLastHoveredElement()}, which is only recomputed while rendering. Without this call an
     * event dispatched right after a cursor move resolves against the <em>previous</em> hover, and
     * the click silently does nothing — the single most confusing failure mode in UI automation.
     */
    protected void syncHover(float x, float y) {
        var modularUI = currentModularUI();
        if (modularUI != null) {
            modularUI.refreshHoveredElementAtScreen(x, y);
        }
    }

    @Nullable
    protected static Screen screen() {
        return Minecraft.getInstance().gui.screen();
    }

    @Nullable
    protected static ModularUI currentModularUI() {
        return ModularUIClientAccess.of(screen());
    }

    /**
     * Moves the physical pointer to the logical position. Load-bearing in {@link InputMode#REAL},
     * which has no other way to reach Minecraft's own cursor pipeline, and used <em>nowhere else</em>:
     * it moves the pointer of whoever is at the machine. Every other mode publishes the position through {@link CursorState}.
     */
    protected static void warpOsCursor(float guiX, float guiY) {
        var window = Minecraft.getInstance().getWindow();
        double physicalX = guiX * window.getScreenWidth() / (double) Math.max(1, window.getGuiScaledWidth());
        double physicalY = guiY * window.getScreenHeight() / (double) Math.max(1, window.getGuiScaledHeight());
        SDLMouse.SDL_WarpMouseInWindow(window.handle(), (float) physicalX, (float) physicalY);
    }

    /**
     * Turns the player's view at once, the way moving the mouse does: the view jumps with this frame instead of
     * being interpolated over the tick. To turn smoothly, call it every frame with a small angle, or use
     * {@code ScenarioBuilder#turnTo}. Setting {@code yRot} from a tick handler instead moves the view 20 times
     * a second, which shows as stutter in a 60 fps video.
     *
     * @param yawDegrees   to the right
     * @param pitchDegrees down; the view stops at straight up and down
     */
    public void turnPlayer(double yawDegrees, double pitchDegrees) {
        var player = Minecraft.getInstance().player;
        if (player == null) throw new IllegalStateException("there is no player to turn");
        player.turn(yawDegrees / DEGREES_PER_TURN, pitchDegrees / DEGREES_PER_TURN);
    }

    /** What {@code Entity#turn} scales its arguments by. */
    private static final double DEGREES_PER_TURN = 0.15;
}
