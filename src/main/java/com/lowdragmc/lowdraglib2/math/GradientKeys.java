package com.lowdragmc.lowdraglib2.math;

import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Edits the keys of a {@link GradientColor}: those of the colour and those of the alpha, each ordered by their position
 * and never fewer than one. A colour key may be brighter than 1, see {@link HDRColor}.
 */
public final class GradientKeys {
    private GradientKeys() {
    }

    public static int count(GradientColor gradient, boolean alpha) {
        return alpha ? gradient.getAP().size() : gradient.getRgbP().size();
    }

    public static float position(GradientColor gradient, boolean alpha, int index) {
        return alpha ? gradient.getAP().get(index).x() : gradient.getRgbP().get(index).x();
    }

    /** @return where the key is now among the others */
    public static int move(GradientColor gradient, boolean alpha, int index, float position) {
        float to = free(gradient, alpha, index, Math.clamp(position, 0, 1));
        if (alpha) {
            var key = at(gradient.getAP().get(index), to);
            gradient.getAP().set(index, key);
            gradient.getAP().sort(Comparator.comparingDouble(Vector2fc::x));
            return indexOf(gradient.getAP(), key);
        }
        var key = at(gradient.getRgbP().get(index), to);
        gradient.getRgbP().set(index, key);
        gradient.getRgbP().sort(Comparator.comparingDouble(Vector4fc::x));
        return indexOf(gradient.getRgbP(), key);
    }

    private static Vector2fc at(Vector2fc key, float position) {
        return new Vector2f(position, key.y());
    }

    private static Vector4fc at(Vector4fc key, float position) {
        return new Vector4f(position, key.y(), key.z(), key.w());
    }

    /** A colour between two keys at the very same place is no number: keeps a little distance. */
    private static float free(GradientColor gradient, boolean alpha, int index, float position) {
        float step = position < 0.5f ? 1e-4f : -1e-4f;
        float free = position;
        for (int i = 1; isTaken(gradient, alpha, index, free); i++) free = position + i * step;
        return free;
    }

    private static boolean isTaken(GradientColor gradient, boolean alpha, int index, float position) {
        for (int i = 0; i < count(gradient, alpha); i++) {
            if (i != index && position(gradient, alpha, i) == position) return true;
        }
        return false;
    }

    /** Adds a key that changes nothing as long as the colours between the keys are mixed. */
    public static int insert(GradientColor gradient, boolean alpha, float position) {
        float at = free(gradient, alpha, -1, Math.clamp(position, 0, 1));
        if (alpha) return gradient.addAlpha(at, gradient.getAlpha(at));
        var rgb = gradient.getRGB(at);
        return gradient.addRGB(at, rgb.x, rgb.y, rgb.z);
    }

    private static int indexOf(List<?> keys, Object key) {
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) == key) return i;
        }
        return -1;
    }

    public static boolean remove(GradientColor gradient, boolean alpha, int index) {
        var keys = alpha ? gradient.getAP() : gradient.getRgbP();
        if (index < 0 || index >= keys.size() || keys.size() < 2) return false;
        keys.remove(index);
        return true;
    }

    /** Spreads the keys evenly from the start to the end. */
    public static void spread(GradientColor gradient, boolean alpha) {
        int count = count(gradient, alpha);
        for (int i = 0; i < count; i++) {
            float at = count == 1 ? 0.5f : i / (count - 1f);
            if (alpha) gradient.getAP().set(i, at(gradient.getAP().get(i), at));
            else gradient.getRgbP().set(i, at(gradient.getRgbP().get(i), at));
        }
    }

    public static void reverse(GradientColor gradient) {
        gradient.getAP().replaceAll(key -> at(key, 1 - key.x()));
        gradient.getRgbP().replaceAll(key -> at(key, 1 - key.x()));
        Collections.reverse(gradient.getAP());
        Collections.reverse(gradient.getRgbP());
    }

    /** The colour of a key as a base colour of at most 1 and how bright it is. */
    public static HDRColor color(GradientColor gradient, int index) {
        var key = gradient.getRgbP().get(index);
        return HDRColor.fromPremultiplied(key.y(), key.z(), key.w(), 1);
    }

    public static void setColor(GradientColor gradient, int index, float r, float g, float b, float brightness) {
        float position = gradient.getRgbP().get(index).x();
        gradient.getRgbP().set(index, new Vector4f(position, r * brightness, g * brightness, b * brightness));
    }

    public static void setAlpha(GradientColor gradient, int index, float alpha) {
        gradient.getAP().set(index, new Vector2f(gradient.getAP().get(index).x(), alpha));
    }

    /** Takes over the keys of another one, without the instance becoming another. */
    public static void copy(GradientColor from, GradientColor to, boolean colors, boolean alphas) {
        var source = from == to ? from.copy() : from;
        if (alphas) {
            to.getAP().clear();
            for (var key : source.getAP()) to.getAP().add(new Vector2f(key));
        }
        if (colors) {
            to.getRgbP().clear();
            for (var key : source.getRgbP()) to.getRgbP().add(new Vector4f(key));
        }
    }

    static GradientColor of(float[] colors, float[] alphas) {
        var gradient = new GradientColor();
        if (colors.length > 0) {
            gradient.getRgbP().clear();
            for (int i = 0; i < colors.length; i += 4) gradient.getRgbP().add(new Vector4f(colors[i], colors[i + 1], colors[i + 2], colors[i + 3]));
        }
        if (alphas.length > 0) {
            gradient.getAP().clear();
            for (int i = 0; i < alphas.length; i += 2) gradient.getAP().add(new Vector2f(alphas[i], alphas[i + 1]));
        }
        return gradient;
    }

    /** Brings all colours down to at most 1, keeping their hue. */
    public static void withoutBrightness(GradientColor gradient) {
        gradient.getRgbP().replaceAll(key -> {
            float most = Math.max(key.y(), Math.max(key.z(), key.w()));
            return most > 1 ? new Vector4f(key.x(), key.y() / most, key.z() / most, key.w() / most) : key;
        });
    }
}
