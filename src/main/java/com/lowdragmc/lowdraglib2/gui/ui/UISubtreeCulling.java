package com.lowdragmc.lowdraglib2.gui.ui;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Lets drawing and hit testing pass over a whole subtree without visiting it, when the boxes of every element
 * in it lie outside the scissor box, or away from the cursor.
 *
 * <p>Each element keeps the union of its own box and its descendants' boxes, refreshed when the layout, the
 * children, or a transform or tint in the subtree change. A culled element already draws nothing of its own, so
 * when that union is culled too, nothing in the subtree would draw and the walk can stop there. A subtree never
 * skips while anything in it has a transform or a tint, or belongs to a class that overrides how it draws or culls
 * its children; hit testing likewise never skips above an element that overrides
 * {@link UIElement#isIntersectWithPoint}.
 *
 * <p>Turn it off with the system property {@value #PROPERTY}{@code =off}. {@code verify} walks every subtree
 * as before and logs each element that drew, or was hit, inside a subtree that would have been skipped.
 */
@ApiStatus.Internal
public final class UISubtreeCulling {
    public static final String PROPERTY = "ldlib2.ui.subtreeCulling";

    public enum Mode { ON, OFF, VERIFY }

    static final int DRAWS_OUTSIDE_BOX = 1;
    static final int HITS_OUTSIDE_BOX = 2;
    private static final ClassValue<Integer> OVERRIDES = new ClassValue<>() {
        @Override
        protected Integer computeValue(Class<?> type) {
            var flags = 0;
            if (overrides(type, "drawContents", GUIContext.class)
                    || overrides(type, "drawChildren", GUIContext.class)
                    || overrides(type, "isInsideTheScissorView", GUIContext.class)
                    || overrides(type, "getSafeSortedChildren")) {
                flags |= DRAWS_OUTSIDE_BOX;
            }
            if (overrides(type, "isIntersectWithPoint", double.class, double.class)
                    || overrides(type, "getSafeSortedChildren")) {
                flags |= HITS_OUTSIDE_BOX;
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

    /** How many elements drew, or were hit, inside a subtree that {@link Mode#ON} would have skipped. */
    public static int violations() {
        return violations;
    }

    static int overrides(Class<?> type) {
        return OVERRIDES.get(type);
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
