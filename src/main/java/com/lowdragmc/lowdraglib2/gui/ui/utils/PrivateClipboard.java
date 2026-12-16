package com.lowdragmc.lowdraglib2.gui.ui.utils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

/**
 * A clipboard the game keeps to itself while a scripted run drives it. The OS clipboard is shared by
 * every process on the desktop, so parallel runs would read each other's copies, and a run would
 * overwrite whatever its user had copied.
 */
@OnlyIn(Dist.CLIENT)
public final class PrivateClipboard {

    @Nullable
    private static Object owner;
    private static String text = "";

    private PrivateClipboard() {
    }

    /** Starts keeping the clipboard in the game, empty. Must be paired with {@link #release(Object)}. */
    public static void take(Object owner) {
        if (PrivateClipboard.owner == owner) return;
        PrivateClipboard.owner = owner;
        text = "";
    }

    /** Goes back to the OS clipboard, if {@code owner} is the one that took it. */
    public static void release(Object owner) {
        if (PrivateClipboard.owner == owner) {
            PrivateClipboard.owner = null;
            text = "";
        }
    }

    public static boolean isTaken() {
        return owner != null;
    }

    public static String get() {
        return text;
    }

    public static void set(String text) {
        PrivateClipboard.text = text;
    }
}
