package com.lowdragmc.lowdraglib2.math;

import com.lowdragmc.lowdraglib2.utils.ColorUtils;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GradientColorTest {
    @Test
    void samplingWithoutAllocatingKeepsEveryBit() {
        var random = new Random(5);
        float[] edges = {Float.NaN, Float.NEGATIVE_INFINITY, -0.5f, 0f, 0.25f, 0.5f, 1f, 1.5f};
        var dest = new Vector3f();
        for (int g = 0; g < 5000; g++) {
            var gradient = new GradientColor();
            gradient.getAP().clear();
            gradient.getRgbP().clear();
            int keys = 1 + random.nextInt(5);
            float time = random.nextFloat() * 0.3f - 0.1f;
            for (int k = 0; k < keys; k++) {
                gradient.getAP().add(new Vector2f(time, random.nextFloat()));
                gradient.getRgbP().add(new Vector4f(time, random.nextFloat() * 2, random.nextFloat(), random.nextFloat()));
                // a repeated key time divides by zero, which must stay the NaN it always was
                if (g % 9 != 0 || k != 0) time += random.nextFloat() * 0.5f;
            }
            for (int i = 0; i < 30; i++) {
                float t = i < edges.length ? edges[i] : random.nextFloat() * 1.4f - 0.2f;
                var expected = previousRGB(gradient, t);
                var actual = gradient.getRGB(t);
                assertBits(expected, actual, t);
                assertBits(expected, gradient.getRGB(t, dest), t);
                assertEquals(ColorUtils.color(gradient.getAlpha(t), expected.x, expected.y, expected.z), gradient.getColor(t));
                assertEquals(ColorUtils.color(1, expected.x, expected.y, expected.z), gradient.getRGBColor(t));
            }
        }
    }

    private static void assertBits(Vector3f expected, Vector3f actual, float t) {
        assertEquals(Float.floatToRawIntBits(expected.x), Float.floatToRawIntBits(actual.x), "r at " + t);
        assertEquals(Float.floatToRawIntBits(expected.y), Float.floatToRawIntBits(actual.y), "g at " + t);
        assertEquals(Float.floatToRawIntBits(expected.z), Float.floatToRawIntBits(actual.z), "b at " + t);
    }

    @Test
    void twoKeysAtOneTimeAreAStep() {
        var gradient = new GradientColor();
        gradient.getRgbP().clear();
        gradient.getAP().clear();
        for (var key : new float[][]{{0, 1}, {0, 0.5f}, {1, 0}}) {
            gradient.getRgbP().add(new Vector4f(key[0], key[1], key[1], key[1]));
            gradient.getAP().add(new Vector2f(key[0], key[1]));
        }
        assertEquals(0.5f, gradient.getRGB(0).x);
        assertEquals(0.5f, gradient.getAlpha(0));
        assertEquals(0.25f, gradient.getRGB(0.5f).x);
    }

    /** getRGB as 2.2.48.3 computed it. */
    private static Vector3f previousRGB(GradientColor gradient, float t) {
        var rgbP = gradient.getRgbP();
        var value = new Vector3f(rgbP.getFirst().y(), rgbP.getFirst().z(), rgbP.getFirst().w());
        var found = t < rgbP.getFirst().x();
        if (!found) {
            for (int i = 0; i < rgbP.size() - 1; i++) {
                var s = rgbP.get(i);
                var e = rgbP.get(i + 1);
                if (t >= s.x() && t <= e.x()) {
                    value = new Vector3f(
                            s.y() * (e.x() - t) / (e.x() - s.x()) + e.y() * (t - s.x()) / (e.x() - s.x()),
                            s.z() * (e.x() - t) / (e.x() - s.x()) + e.z() * (t - s.x()) / (e.x() - s.x()),
                            s.w() * (e.x() - t) / (e.x() - s.x()) + e.w() * (t - s.x()) / (e.x() - s.x())
                    );
                    found = true;
                    break;
                }
            }
        }
        if (!found) {
            value = new Vector3f(rgbP.getLast().y(), rgbP.getLast().z(), rgbP.getLast().w());
        }
        return value;
    }
}
