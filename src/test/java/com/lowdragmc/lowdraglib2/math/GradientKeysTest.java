package com.lowdragmc.lowdraglib2.math;

import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class GradientKeysTest {
    private static void assertInOrder(GradientColor gradient) {
        for (var alpha : new boolean[]{true, false}) {
            for (int i = 1; i < GradientKeys.count(gradient, alpha); i++) {
                assertTrue(GradientKeys.position(gradient, alpha, i - 1) < GradientKeys.position(gradient, alpha, i));
            }
        }
    }

    @Test
    void aKeyAddedChangesNoColour() {
        var random = new Random(1);
        for (int n = 0; n < 500; n++) {
            var gradient = GradientPreset.values()[n % GradientPreset.values().length].create();
            var before = gradient.copy();
            boolean alpha = random.nextBoolean();
            float at = n % 5 == 0 ? 0 : random.nextFloat();
            int index = GradientKeys.insert(gradient, alpha, at);
            assertEquals(at, GradientKeys.position(gradient, alpha, index), 2e-4f);
            assertInOrder(gradient);
            for (int i = 0; i <= 50; i++) {
                assertEquals(before.getAlpha(i / 50f), gradient.getAlpha(i / 50f), 2e-3f);
                assertTrue(before.getRGB(i / 50f).equals(gradient.getRGB(i / 50f), 5e-3f));
            }
        }
    }

    @Test
    void aPlaceIsFoundBetweenKeysCloseTogether() {
        for (float at : new float[]{0, 0.4999f, 0.5f, 1}) {
            var gradient = new GradientColor();
            for (int i = 0; i < 20; i++) GradientKeys.insert(gradient, true, at);
            GradientKeys.insert(gradient, true, 0.5f);
            GradientKeys.insert(gradient, true, 0.4999f);
            GradientKeys.insert(gradient, true, 0.5f);
            assertInOrder(gradient);
        }
    }

    @Test
    void aKeyCanPassTheOthers() {
        var gradient = GradientPreset.RAINBOW.create();
        var key = gradient.getRgbP().get(1);
        assertEquals(4, GradientKeys.move(gradient, false, 1, 0.7f));
        assertEquals(new Vector4f(0.7f, key.y(), key.z(), key.w()), gradient.getRgbP().get(4));
        assertInOrder(gradient);
        // onto another one: next to it
        GradientKeys.move(gradient, false, 2, GradientKeys.position(gradient, false, 5));
        assertInOrder(gradient);
        assertFalse(Float.isNaN(gradient.getRGB(5 / 6f).x));
        // there is one at the end already
        assertEquals(5, GradientKeys.move(gradient, false, 0, 7));
        assertInOrder(gradient);
    }

    @Test
    void reversedTwiceIsTheSame() {
        for (var preset : GradientPreset.values()) {
            var gradient = preset.create();
            GradientKeys.reverse(gradient);
            assertInOrder(gradient);
            assertEquals(preset.create().getAlpha(0.3f), gradient.getAlpha(0.7f), 1e-3f);
            GradientKeys.reverse(gradient);
            assertTrue(preset.create().getRGB(0.37f).equals(gradient.getRGB(0.37f), 1e-3f));
        }
    }

    @Test
    void fadingKeepsTheColours() {
        var gradient = GradientPreset.FIRE.create();
        var colors = gradient.copy();
        GradientPreset.FADE_OUT.apply(gradient, false);
        assertEquals(colors.getRgbP(), gradient.getRgbP());
        assertEquals(0, gradient.getAlpha(1));
        assertEquals(1, gradient.getAlpha(0));
    }

    @Test
    void presetsFitWhatTheyAreFor() {
        for (var preset : GradientPreset.values()) {
            var gradient = new GradientColor();
            preset.apply(gradient, false);
            assertTrue(GradientKeys.count(gradient, true) <= 8 && GradientKeys.count(gradient, false) <= 8);
            for (var key : gradient.getRgbP()) assertTrue(Math.max(key.y(), Math.max(key.z(), key.w())) <= 1);
            assertInOrder(gradient);
        }
        var bright = new GradientColor();
        GradientPreset.FIRE.apply(bright, true);
        assertEquals(2.6f, GradientKeys.color(bright, 0).getIntensity());
    }

    @Test
    void spreadIsEven() {
        var gradient = GradientPreset.FIRE.create();
        GradientKeys.spread(gradient, false);
        assertEquals(0.25f, GradientKeys.position(gradient, false, 1));
        assertFalse(GradientKeys.remove(new GradientColor(-1), true, 0));
        assertTrue(GradientKeys.remove(gradient, true, 0));
    }
}
