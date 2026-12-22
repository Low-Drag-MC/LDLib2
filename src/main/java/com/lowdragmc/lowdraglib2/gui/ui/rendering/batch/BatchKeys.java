package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.IPreciseScissor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import java.util.Arrays;
import java.util.Objects;

/**
 * Numbers the ways the elements of a frame are drawn: with which pipeline, textures and clip. Elements with the same
 * number are drawn together when nothing comes between them.
 */
final class BatchKeys {
    private int size;
    private Object[] pipelines = new Object[16];
    private Object[] textures = new Object[16];
    private ScreenRectangle[] clips = new ScreenRectangle[16];
    private int[] hashes = new int[16];
    private int[] table = new int[32];
    private int last = -1;

    BatchKeys() {
        Arrays.fill(table, -1);
    }

    void clear() {
        Arrays.fill(pipelines, 0, size, null);
        Arrays.fill(textures, 0, size, null);
        Arrays.fill(clips, 0, size, null);
        Arrays.fill(table, -1);
        size = 0;
        last = -1;
    }

    int of(GuiElementRenderState element) {
        var pipeline = element.pipeline().pipeline();
        var texture = element.textureSetup();
        var clip = element.scissorArea();
        if (last >= 0 && matches(last, pipeline, texture, clip)) return last;
        int hash = (System.identityHashCode(pipeline) * 31 + texture.hashCode()) * 31 + Objects.hashCode(clip);
        hash ^= hash >>> 16;
        int mask = table.length - 1;
        int slot = hash & mask;
        for (int key; (key = table[slot]) >= 0; slot = slot + 1 & mask) {
            if (hashes[key] == hash && matches(key, pipeline, texture, clip)) return last = key;
        }
        int key = size++;
        if (key == pipelines.length) {
            pipelines = Arrays.copyOf(pipelines, key * 2);
            textures = Arrays.copyOf(textures, key * 2);
            clips = Arrays.copyOf(clips, key * 2);
            hashes = Arrays.copyOf(hashes, key * 2);
        }
        pipelines[key] = pipeline;
        textures[key] = texture;
        clips[key] = clip;
        hashes[key] = hash;
        table[slot] = key;
        if (size * 2 > table.length) grow();
        return last = key;
    }

    private void grow() {
        table = new int[table.length * 2];
        Arrays.fill(table, -1);
        int mask = table.length - 1;
        for (int key = 0; key < size; key++) {
            int slot = hashes[key] & mask;
            while (table[slot] >= 0) slot = slot + 1 & mask;
            table[slot] = key;
        }
    }

    private boolean matches(int key, Object pipeline, Object texture, ScreenRectangle clip) {
        return pipelines[key] == pipeline && sameClip(clips[key], clip) && textures[key].equals(texture);
    }

    static boolean sameClip(ScreenRectangle a, ScreenRectangle b) {
        return a == b || a != null && a.equals(b) && Objects.equals(IPreciseScissor.of(a), IPreciseScissor.of(b));
    }
}
