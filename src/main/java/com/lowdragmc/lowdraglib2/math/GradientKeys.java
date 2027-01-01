package com.lowdragmc.lowdraglib2.math;

import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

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
        return alpha ? gradient.getAP().get(index).x : gradient.getRgbP().get(index).x;
    }

    /** @return where the key is now among the others */
    public static int move(GradientColor gradient, boolean alpha, int index, float position) {
        float to = free(gradient, alpha, index, Math.clamp(position, 0, 1));
        if (alpha) {
            var key = gradient.getAP().get(index);
            key.x = to;
            gradient.getAP().sort(Comparator.comparingDouble(k -> k.x));
            return indexOf(gradient.getAP(), key);
        }
        var key = gradient.getRgbP().get(index);
        key.x = to;
        gradient.getRgbP().sort(Comparator.comparingDouble(k -> k.x));
        return indexOf(gradient.getRgbP(), key);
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
            if (alpha) gradient.getAP().get(i).x = at;
            else gradient.getRgbP().get(i).x = at;
        }
    }

    public static void reverse(GradientColor gradient) {
        for (var key : gradient.getAP()) key.x = 1 - key.x;
        for (var key : gradient.getRgbP()) key.x = 1 - key.x;
        Collections.reverse(gradient.getAP());
        Collections.reverse(gradient.getRgbP());
    }

    /** The colour of a key as a base colour of at most 1 and how bright it is. */
    public static HDRColor color(GradientColor gradient, int index) {
        var key = gradient.getRgbP().get(index);
        return HDRColor.fromPremultiplied(key.y, key.z, key.w, 1);
    }

    public static void setColor(GradientColor gradient, int index, float r, float g, float b, float brightness) {
        var key = gradient.getRgbP().get(index);
        key.set(key.x, r * brightness, g * brightness, b * brightness);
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
        var color = new Vector3f();
        for (var key : gradient.getRgbP()) {
            color.set(key.y, key.z, key.w);
            float most = Math.max(color.x, Math.max(color.y, color.z));
            if (most > 1) key.set(key.x, color.x / most, color.y / most, color.z / most);
        }
    }
}
