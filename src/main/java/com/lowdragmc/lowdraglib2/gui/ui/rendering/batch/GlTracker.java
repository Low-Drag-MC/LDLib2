package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.mojang.blaze3d.platform.GlStateManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;

/**
 * Mirrors GL state that {@link GlStateManager} sets but does not cache (or caches privately), fed by
 * {@code GlStateManagerMixin}. Values that were never set through {@link GlStateManager} are read back from GL
 * once, the first time they are needed.
 */
@ApiStatus.Internal
@OnlyIn(Dist.CLIENT)
public final class GlTracker {
    static int blendEquation = 32774;
    static int polygonMode = GL11C.GL_FILL;
    static int scissorX, scissorY, scissorW, scissorH;
    private static boolean scissorKnown;
    static int vertexArray;
    private static boolean vertexArrayKnown;
    static int arrayBuffer;
    private static boolean arrayBufferKnown;
    static final int[] textures = new int[12];

    private GlTracker() {
    }

    public static void onBlendEquation(int mode) {
        blendEquation = mode;
    }

    public static void onPolygonMode(int mode) {
        polygonMode = mode;
    }

    public static void onScissorBox(int x, int y, int w, int h) {
        scissorX = x;
        scissorY = y;
        scissorW = w;
        scissorH = h;
        scissorKnown = true;
    }

    public static void onBindVertexArray(int array) {
        vertexArray = array;
        vertexArrayKnown = true;
    }

    public static void onBindBuffer(int target, int buffer) {
        if (target == GL15C.GL_ARRAY_BUFFER) {
            arrayBuffer = buffer;
            arrayBufferKnown = true;
        }
    }

    public static void onBindTexture(int texture) {
        int unit = GlStateManager._getActiveTexture() - 33984;
        if (unit >= 0 && unit < textures.length) textures[unit] = texture;
    }

    public static void onDeleteTexture(int texture) {
        for (int i = 0; i < textures.length; i++) {
            if (textures[i] == texture) textures[i] = -1;
        }
    }

    static void ensureScissorBox() {
        if (scissorKnown) return;
        int[] box = new int[4];
        GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, box);
        onScissorBox(box[0], box[1], box[2], box[3]);
    }

    static void scissorBox(int x, int y, int w, int h) {
        if (!scissorKnown || x != scissorX || y != scissorY || w != scissorW || h != scissorH) {
            GlStateManager._scissorBox(x, y, w, h);
        }
    }

    static int vertexArray() {
        if (!vertexArrayKnown) onBindVertexArray(GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING));
        return vertexArray;
    }

    static int arrayBuffer() {
        if (!arrayBufferKnown) onBindBuffer(GL15C.GL_ARRAY_BUFFER, GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING));
        return arrayBuffer;
    }
}
