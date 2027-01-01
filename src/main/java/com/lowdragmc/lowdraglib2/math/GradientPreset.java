package com.lowdragmc.lowdraglib2.math;

import java.util.Locale;

/** Gradients to start from, of no more than eight keys. Those that only fade leave the colours as they are. */
public enum GradientPreset {
    FIRE(new float[]{0, 2.6f, 2.1f, 1.1f, 0.2f, 2f, 1.15f, 0.25f, 0.5f, 1.5f, 0.42f, 0.05f, 0.78f, 0.5f, 0.08f, 0.02f, 1, 0.08f, 0.03f, 0.03f},
            new float[]{0, 0, 0.08f, 1, 0.6f, 0.9f, 1, 0}),
    SMOKE(new float[]{0, 0.2f, 0.19f, 0.18f, 0.35f, 0.38f, 0.37f, 0.36f, 1, 0.62f, 0.62f, 0.63f},
            new float[]{0, 0, 0.15f, 0.7f, 0.5f, 0.45f, 1, 0}),
    MAGIC(new float[]{0, 1.6f, 1.5f, 2f, 0.25f, 1.1f, 0.45f, 2f, 0.65f, 0.35f, 0.3f, 1.8f, 1, 0.1f, 0.05f, 0.6f},
            new float[]{0, 0, 0.1f, 1, 0.7f, 0.8f, 1, 0}),
    WATER(new float[]{0, 0.92f, 0.98f, 1, 0.3f, 0.5f, 0.82f, 0.95f, 0.7f, 0.12f, 0.45f, 0.78f, 1, 0.03f, 0.18f, 0.42f},
            new float[]{0, 0.9f, 0.7f, 0.7f, 1, 0}),
    ELECTRIC(new float[]{0, 2.2f, 2.4f, 2.6f, 0.3f, 0.6f, 1.6f, 2.6f, 1, 0.05f, 0.25f, 1.4f},
            new float[]{0, 1, 0.6f, 1, 1, 0}),
    POISON(new float[]{0, 1.3f, 1.8f, 0.5f, 0.4f, 0.4f, 1.1f, 0.15f, 1, 0.05f, 0.25f, 0.08f},
            new float[]{0, 0, 0.12f, 0.9f, 0.6f, 0.6f, 1, 0}),
    RAINBOW(new float[]{0, 1, 0, 0, 1 / 6f, 1, 1, 0, 2 / 6f, 0, 1, 0, 3 / 6f, 0, 1, 1, 4 / 6f, 0, 0, 1, 5 / 6f, 1, 0, 1, 1, 1, 0, 0},
            new float[]{0, 1, 1, 1}),
    FADE_OUT(new float[0], new float[]{0, 1, 1, 0}),
    FADE_IN(new float[0], new float[]{0, 0, 1, 1}),
    FADE_IN_OUT(new float[0], new float[]{0, 0, 0.2f, 1, 0.7f, 1, 1, 0});

    private final float[] colors, alphas;

    GradientPreset(float[] colors, float[] alphas) {
        this.colors = colors;
        this.alphas = alphas;
    }

    /** What it looks like by itself. */
    public GradientColor create() {
        return GradientKeys.of(colors, alphas);
    }

    /** @param bright whether the gradient can be brighter than 1 */
    public void apply(GradientColor gradient, boolean bright) {
        var preset = create();
        if (!bright) GradientKeys.withoutBrightness(preset);
        GradientKeys.copy(preset, gradient, colors.length > 0, true);
    }

    public String langKey() {
        return "ldlib.gui.gradient.preset." + name().toLowerCase(Locale.ROOT);
    }
}
