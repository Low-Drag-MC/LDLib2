package com.lowdragmc.lowdraglib2.gui.ui;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Lets drawing, hit testing and ticking pass over a whole subtree without visiting it, when the boxes of every
 * element in it lie outside the scissor box, or away from the cursor, or when nothing in it does anything on a tick.
 * When those boxes all lie strictly inside the scissor box instead, the elements in it draw without each testing
 * itself against it.
 *
 * <p>Each element keeps the union of its own box and its descendants' boxes, refreshed when the layout, the
 * children, a transform in the subtree, or the registered renderers change. A culled element already draws nothing
 * of its own, so when that union is culled too, nothing in the subtree would draw and the walk can stop there. A
 * subtree never skips while anything in it has a transform, belongs to a class that overrides how it culls or sorts
 * its children, or is drawn by a {@link UIElementRenderer} that replaces {@link UIElementRenderer#drawContents}; hit
 * testing likewise never skips above an element that overrides {@link UIElement#isIntersectWithPoint}.
 *
 * <p>Each element also keeps whether anything in its subtree listens for {@link UIEvents#TICK} or belongs to a
 * class that overrides {@link UIElement#screenTick}, refreshed when the children or the tick listeners change.
 * {@link UIElement#screenTick} passes over a child for which neither holds.
 *
 * <p>Turn it off with the system property {@value #PROPERTY}{@code =off}. {@code verify} walks every subtree
 * and tests every element as before, and logs each element that drew, was hit, or had something to do on
 * a tick inside a subtree that would have been skipped, and each that culled itself inside a subtree taken to lie
 * inside the scissor box.
 */
@ApiStatus.Internal
public final class UISubtreeCulling {
    public static final String PROPERTY = "ldlib2.ui.subtreeCulling";

    public enum Mode { ON, OFF, VERIFY }

    static final int DRAWS_OUTSIDE_BOX = 1;
    static final int HITS_OUTSIDE_BOX = 2;
    static final int TICKS = 4;
    private static final ClassValue<Integer> OVERRIDES = new ClassValue<>() {
        @Override
        protected Integer computeValue(Class<?> type) {
            var flags = 0;
            if (overrides(type, "isInsideTheScissorView", IGUIContext.class)
                    || overrides(type, "getSafeSortedChildren")) {
                flags |= DRAWS_OUTSIDE_BOX;
            }
            if (overrides(type, "isIntersectWithPoint", double.class, double.class)
                    || overrides(type, "getSafeSortedChildren")) {
                flags |= HITS_OUTSIDE_BOX;
            }
            if (overrides(type, "screenTick") || overrides(type, "getSafeChildren")) {
                flags |= TICKS;
            }
            return flags;
        }
    };
    private static final int MAX_LOGGED = 20;

    private static final Mode DEFAULT = parse(System.getProperty(PROPERTY));
    static Mode mode = DEFAULT;
    private static int expectingNothing;
    private static int violations;

    private UISubtreeCulling() {}

    /** Overrides the mode until called again; {@code null} goes back to the system property. */
    public static void setOverride(@Nullable Mode override) {
        mode = override == null ? DEFAULT : override;
    }

    public static Mode mode() {
        return mode;
    }

    /**
     * How many elements drew, or were hit, inside a subtree that {@link Mode#ON} would have skipped, or were culled
     * inside a subtree it took to lie inside the scissor box.
     */
    public static int violations() {
        return violations;
    }

    static int overrides(Class<? extends UIElement> type) {
        var flags = OVERRIDES.get(type);
        return UIElementRendererRegistry.drawsOwnContents(type) ? flags | DRAWS_OUTSIDE_BOX : flags;
    }

    static void beginExpectingNothing() {
        expectingNothing++;
    }

    static void endExpectingNothing() {
        expectingNothing--;
    }

    static boolean expectingNothing() {
        return expectingNothing > 0;
    }

    static void violated(String what, UIElement element) {
        if (violations++ < MAX_LOGGED) {
            LDLib2.LOGGER.error("[subtree culling] {} inside a subtree that would have been skipped: {}",
                    what, element.getStructurePath());
        }
    }

    static void misplaced(UIElement element) {
        if (violations++ < MAX_LOGGED) {
            LDLib2.LOGGER.error("[subtree culling] culled inside a subtree taken to lie inside the scissor box: {}",
                    element.getStructurePath());
        }
    }

    private static boolean overrides(Class<?> type, String name, Class<?>... parameters) {
        for (var current = type; current != null && current != UIElement.class; current = current.getSuperclass()) {
            try {
                current.getDeclaredMethod(name, parameters);
                return true;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return false;
    }

    private static Mode parse(@Nullable String value) {
        if (value == null) return Mode.ON;
        return switch (value.trim().toLowerCase()) {
            case "off", "false" -> Mode.OFF;
            case "verify" -> Mode.VERIFY;
            default -> Mode.ON;
        };
    }
}
