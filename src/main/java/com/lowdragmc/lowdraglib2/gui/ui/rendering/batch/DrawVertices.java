package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4fc;

/**
 * Read-only view of the vertices of a draw the UI batcher is recording, handed to {@link DrawBounds}. It is only
 * valid during the {@link DrawBounds#compute} call it is passed to; do not keep it.
 */
@OnlyIn(Dist.CLIENT)
public interface DrawVertices {
    /**
     * @return the vertex format of the draw, which is always its render type's format
     */
    VertexFormat format();

    /**
     * @return the draw mode of the draw: quads, triangles, a triangle strip or a triangle fan
     */
    VertexFormat.Mode mode();

    /**
     * @return the number of vertices, in the order the mesh was built
     */
    int vertexCount();

    /**
     * Reads one component of a float element of one vertex.
     *
     * @param vertex    the vertex index, from 0 to {@link #vertexCount()} - 1
     * @param element   an element of {@link #format()} whose type is {@link VertexFormatElement.Type#FLOAT}
     * @param component the component index, from 0 to {@code element.count()} - 1
     * @return the component's value
     * @throws IllegalArgumentException  if the format has no such element, or it is not made of floats
     * @throws IndexOutOfBoundsException if {@code vertex} or {@code component} is out of range
     */
    float getFloat(int vertex, VertexFormatElement element, int component);

    /**
     * The transform from a vertex position to window pixels under the state the draw was recorded with: viewport
     * after projection after model-view. Window pixels have their origin at the bottom left, as in
     * {@code glViewport} and {@code glScissor}.
     *
     * @return the transform; do not modify it
     */
    Matrix4fc toWindow();

    /**
     * @return {@code true} if {@link #toWindow()} has no perspective part, so a position maps to window pixels
     * without a divide by w
     */
    boolean isAffine();

    /**
     * Computes the bounds the batcher uses for render types without {@link DrawBounds}: the window-space box
     * around every vertex position. Useful as the fallback of a custom {@link DrawBounds}.
     *
     * @param out receives {@code minX, minY, maxX, maxY} in window pixels
     * @return {@code false} if the positions do not map to finite window coordinates
     */
    boolean vertexBounds(float[] out);
}
