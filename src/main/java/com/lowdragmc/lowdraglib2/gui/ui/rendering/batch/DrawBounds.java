package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Tells the UI batcher which window pixels a draw of a batchable render type can change. Without one the batcher
 * takes the box around the draw's vertex positions, which is wrong for a render type whose vertex shader moves
 * vertices, and looser than needed for one whose fragment shader leaves much of its geometry untouched.
 *
 * <p>The batcher reorders two draws only when their bounds do not overlap, records a draw whose bounds lie inside the
 * scissor box without the scissor, and drops a draw whose bounds lie outside the viewport or scissor box. Bounds that
 * miss a pixel the draw actually changes can therefore put it in the wrong order against another draw, let it paint
 * outside the scissor box, or lose it, all without an error. Bounds larger than needed are always safe; they only
 * reorder less.
 *
 * @see UIBatching#batchable(RenderType, DrawBounds)
 */
@OnlyIn(Dist.CLIENT)
@FunctionalInterface
public interface DrawBounds {
    /**
     * Computes the bounds of one draw as it is recorded. Called on the render thread from inside
     * {@link RenderType#draw}, after the type's setup ran; it must not issue GL calls or keep {@code draw}. An
     * exception it throws propagates out of {@link RenderType#draw}, and the draw is dropped.
     *
     * @param draw the draw's vertices and their transform to window pixels
     * @param out  receives {@code minX, minY, maxX, maxY} in window pixels with the origin at the bottom left, as
     *             in {@code glViewport}; the batcher rounds them outwards and clips them to the viewport and scissor
     * @return {@code false} if the bounds cannot be told, in which case the draw counts as covering the whole
     * viewport: always correct, but nothing is reordered across it. Bounds left unwritten, non-finite, of
     * magnitude {@code 1e8} or more, or inverted are treated the same way.
     */
    boolean compute(DrawVertices draw, float[] out);
}
