package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.IPreciseScissor;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.PreciseScissor.ClipRect;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * The pixels a GUI element can touch, and the clip it needs to stay within them.
 *
 * <p>Both decide how well a frame batches. An element's bounds pick its layer: too small, and it may be drawn under
 * something it covers; too large, and it takes a layer of its own for overlapping what it only sits next to. Elements
 * with different clips are never drawn together, so one that its clip does not cut is better off without it.
 *
 * <p>Every {@code GuiElementRenderState} of LDLib gets its {@code scissorArea} and {@code bounds} from here. One of
 * your own that clips to {@link com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext#peekScissor()} should too:
 * <pre>{@code
 * var area = ElementArea.of(x0, y0, x1, y1, pose, context.peekScissor());
 * context.addGuiElement(new MyRenderState(..., area.scissor(), area.bounds()));
 * }</pre>
 *
 * @param scissor the clip to draw with, or {@code null} when nothing would be cut
 * @param bounds  whole gui units around the pixels left inside the clip, carrying their exact edges
 *                ({@link IPreciseScissor}); {@code null} when none are left, which keeps the element from being drawn
 */
public record ElementArea(@Nullable ScreenRectangle scissor, @Nullable ScreenRectangle bounds) {
    /** How close to a pixel's centre, in pixels, an edge may pass and still count as covering it. */
    private static final double ON_CENTRE = 1 / 64d;
    /** Of an element that is not to be drawn. */
    public static final ElementArea NOTHING = new ElementArea(null, null);

    /** The area of a shape inside the box between two corners, in the units of {@code pose}. */
    public static ElementArea of(float x0, float y0, float x1, float y1, Matrix3x2fc pose,
                                 @Nullable ScreenRectangle scissor) {
        return of(x0, y0, x1, y1, 0, pose, scissor);
    }

    /**
     * @param fringe how many pixels past the box the shape is still visible, as an anti-aliased edge is, under a pose
     *               that does not stretch it
     */
    public static ElementArea of(float x0, float y0, float x1, float y1, float fringe, Matrix3x2fc pose,
                                 @Nullable ScreenRectangle scissor) {
        float ax = pose.m00() * x0, bx = pose.m00() * x1, cx = pose.m10() * y0, dx = pose.m10() * y1;
        float ay = pose.m01() * x0, by = pose.m01() * x1, cy = pose.m11() * y0, dy = pose.m11() * y1;
        var surface = UISurface.current();
        double scaleX = surface.pixelsPerUnitX(), scaleY = surface.pixelsPerUnitY();
        if (fringe > 0) fringe *= stretch(pose);
        return of((Math.min(ax, bx) + Math.min(cx, dx) + pose.m20()) * scaleX - fringe,
                (Math.min(ay, by) + Math.min(cy, dy) + pose.m21()) * scaleY - fringe,
                (Math.max(ax, bx) + Math.max(cx, dx) + pose.m20()) * scaleX + fringe,
                (Math.max(ay, by) + Math.max(cy, dy) + pose.m21()) * scaleY + fringe,
                scaleX, scaleY, scissor, UIBatching.mode());
    }

    /** From edges in pixels, on a target {@code scaleX} by {@code scaleY} pixels to a gui unit. */
    static ElementArea of(double x0, double y0, double x1, double y1, double scaleX, double scaleY,
                          @Nullable ScreenRectangle scissor, UIBatching.Mode mode) {
        // a pixel is covered when its centre is; a shape between two centres still gets the one it starts in
        long left = firstCovered(x0), right = Math.max(left + 1, endCovered(x1));
        long top = firstCovered(y0), bottom = Math.max(top + 1, endCovered(y1));
        if (scissor != null) {
            var clip = IPreciseScissor.clipOf(scissor);
            // the pixels PreciseScissor#quantize lets through
            long clipLeft = Math.round(clip.left() * scaleX), clipRight = Math.round(clip.right() * scaleX);
            long clipTop = Math.round(clip.top() * scaleY), clipBottom = Math.round(clip.bottom() * scaleY);
            if (mode.searchesLayers() && left >= clipLeft && right <= clipRight && top >= clipTop && bottom <= clipBottom) {
                scissor = null;
            } else if (mode == UIBatching.Mode.IN_ORDER && clipLeft < clipRight && clipTop < clipBottom) {
                // the reference: whether anything is left inside the clip is up to the scissor
                left = clipLeft;
                right = clipRight;
                top = clipTop;
                bottom = clipBottom;
            } else {
                left = Math.max(left, clipLeft);
                right = Math.min(right, clipRight);
                top = Math.max(top, clipTop);
                bottom = Math.min(bottom, clipBottom);
                if (left >= right || top >= bottom) return NOTHING;
            }
        }
        var exact = new ClipRect((float) (left / scaleX), (float) (top / scaleY),
                (float) (right / scaleX), (float) (bottom / scaleY));
        int x = Mth.floor(exact.left()), y = Mth.floor(exact.top());
        var bounds = new ScreenRectangle(x, y, Mth.ceil(exact.right()) - x, Mth.ceil(exact.bottom()) - y);
        IPreciseScissor.attach(bounds, exact);
        return new ElementArea(scissor, bounds);
    }

    /** The scale along the longest direction over the one along the shortest; 1 for any zoom or rotation. */
    static float stretch(Matrix3x2fc pose) {
        float squares = pose.m00() * pose.m00() + pose.m01() * pose.m01() + pose.m10() * pose.m10() + pose.m11() * pose.m11();
        float area = 2 * Math.abs(pose.m00() * pose.m11() - pose.m01() * pose.m10());
        if (!(area > 0)) return 1;
        return (squares + (float) Math.sqrt(Math.max(0, squares * squares - area * area))) / area;
    }

    private static long firstCovered(double edge) {
        return (long) Math.ceil(edge - 0.5 - ON_CENTRE);
    }

    private static long endCovered(double edge) {
        return (long) Math.floor(edge - 0.5 + ON_CENTRE) + 1;
    }
}
