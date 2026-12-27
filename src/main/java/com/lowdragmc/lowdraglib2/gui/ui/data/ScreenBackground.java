package com.lowdragmc.lowdraglib2.gui.ui.data;

/**
 * What a screen draws between the world and its UI, see
 * {@link com.lowdragmc.lowdraglib2.gui.ui.ModularUI#screenBackground}.
 */
public enum ScreenBackground {
    /** What the screen draws on its own: {@link #DIMMED} for a menu's screen, {@link #NONE} for a plain one. */
    DEFAULT,
    NONE,
    /** The dark, see-through gradient of vanilla's container screens. */
    DIMMED,
    /**
     * The blur and the dark texture of vanilla's other screens, such as the pause menu. How strong the blur is, or
     * whether there is one, is up to the player's "Menu Background Blur" option.
     */
    BLURRED
}
