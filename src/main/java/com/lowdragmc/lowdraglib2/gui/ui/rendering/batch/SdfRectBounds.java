package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.lowdragmc.lowdraglib2.client.shader.LDLibRenderTypes;
import com.lowdragmc.lowdraglib2.client.shader.LDLibShaders;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import org.jetbrains.annotations.ApiStatus;

/**
 * Window-space bounds of the pixels one quad of {@code sdf_rect_batched} can change, which is much less than the
 * quad: the quad carries a margin past the shape so the anti-aliased edge has room, and most of that margin the
 * shader fills with exact zeros, which premultiplied blending leaves untouched.
 * <p>
 * The shader's distance {@code d} is 1-Lipschitz in local units when all four corner radii are equal, so its
 * {@code fwidth} is at most {@code |a| + |b|}, where {@code a} and {@code b} are the local-space steps of one window
 * pixel along x and y. Output is non-zero only where {@code d < fwidth / 2}, and such a point lies within that
 * distance of the shape's local box. Unequal radii make the corner choice, and with it {@code d}, jump at the axes,
 * so callers fall back to the whole quad for those.
 */
@ApiStatus.Internal
public final class SdfRectBounds {
    /** Window pixels added on every side against rounding differences between this and the GPU. */
    static final float SLACK = 0.5f;
    /** The shader never lets {@code fwidth} fall below this. */
    private static final float MIN_AA = 1e-3f;

    private static final float[] QUAD_WINDOW = new float[8];
    private static final float[] QUAD_LOCAL = new float[8];
    private static final float[] QUAD_BOUNDS = new float[4];

    /**
     * Bounds of {@link LDLibRenderTypes#sdfRect()} draws: the tight bounds of every quad, or the box around the
     * vertices when one of them cannot be vouched for.
     */
    public static final DrawBounds DRAW_BOUNDS = (draw, out) -> draw(draw, out) || draw.vertexBounds(out);

    private SdfRectBounds() {
    }

    private static boolean draw(DrawVertices draw, float[] out) {
        int vertexCount = draw.vertexCount();
        if (!draw.isAffine() || draw.mode() != VertexFormat.Mode.QUADS || vertexCount % 4 != 0) return false;
        var format = draw.format();
        if (!format.contains(VertexFormatElement.UV0) || !format.contains(LDLibShaders.SDF_RADIUS)
                || !format.contains(LDLibShaders.SDF_SHAPE)) {
            return false;
        }
        var m = draw.toWindow();
        float[] quadWindow = QUAD_WINDOW, quadLocal = QUAD_LOCAL, quadBounds = QUAD_BOUNDS;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int first = 0; first < vertexCount; first += 4) {
            float r = draw.getFloat(first, LDLibShaders.SDF_RADIUS, 0);
            float halfW = draw.getFloat(first, LDLibShaders.SDF_SHAPE, 0);
            float halfH = draw.getFloat(first, LDLibShaders.SDF_SHAPE, 1);
            float border = draw.getFloat(first, LDLibShaders.SDF_SHAPE, 2);
            for (int k = 0; k < 4; k++) {
                int v = first + k;
                // flat attributes come from each triangle's provoking vertex, so all four must agree
                for (int i = 0; i < 4; i++) {
                    if (draw.getFloat(v, LDLibShaders.SDF_RADIUS, i) != r) return false;
                }
                if (draw.getFloat(v, LDLibShaders.SDF_SHAPE, 0) != halfW
                        || draw.getFloat(v, LDLibShaders.SDF_SHAPE, 1) != halfH
                        || draw.getFloat(v, LDLibShaders.SDF_SHAPE, 2) != border) {
                    return false;
                }
                float x = draw.getFloat(v, VertexFormatElement.POSITION, 0);
                float y = draw.getFloat(v, VertexFormatElement.POSITION, 1);
                float z = draw.getFloat(v, VertexFormatElement.POSITION, 2);
                quadWindow[2 * k] = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
                quadWindow[2 * k + 1] = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
                quadLocal[2 * k] = draw.getFloat(v, VertexFormatElement.UV0, 0);
                quadLocal[2 * k + 1] = draw.getFloat(v, VertexFormatElement.UV0, 1);
            }
            if (!quad(quadWindow, quadLocal, halfW, halfH, quadBounds)) return false;
            minX = Math.min(minX, quadBounds[0]);
            minY = Math.min(minY, quadBounds[1]);
            maxX = Math.max(maxX, quadBounds[2]);
            maxY = Math.max(maxY, quadBounds[3]);
        }
        out[0] = minX;
        out[1] = minY;
        out[2] = maxX;
        out[3] = maxY;
        return true;
    }

    /**
     * @param window the window x, y of the quad's four vertices
     * @param local  the local x, y of the same vertices
     * @param halfW  half the shape's width, in local units
     * @param halfH  half the shape's height, in local units
     * @param out    receives min x, min y, max x, max y in window pixels
     * @return {@code false} if the quad is not an affine image of an axis-aligned local rectangle, in which case
     * the caller must use the quad's own bounds
     */
    static boolean quad(float[] window, float[] local, float halfW, float halfH, float[] out) {
        if (!(halfW >= 0) || !(halfH >= 0)) return false;
        int along = -1, across = -1;
        for (int k = 1; k < 4; k++) {
            boolean sameY = local[2 * k + 1] == local[1], sameX = local[2 * k] == local[0];
            if (sameY && !sameX && along < 0) along = k;
            if (sameX && !sameY && across < 0) across = k;
        }
        if (along < 0 || across < 0) return false;
        int opposite = 6 - along - across;

        float dlx = local[2 * along] - local[0], dly = local[2 * across + 1] - local[1];
        float ux = (window[2 * along] - window[0]) / dlx, uy = (window[2 * along + 1] - window[1]) / dlx;
        float vx = (window[2 * across] - window[0]) / dly, vy = (window[2 * across + 1] - window[1]) / dly;
        float cx = window[0] - local[0] * ux - local[1] * vx;
        float cy = window[1] - local[0] * uy - local[1] * vy;

        float px = cx + local[2 * opposite] * ux + local[2 * opposite + 1] * vx;
        float py = cy + local[2 * opposite] * uy + local[2 * opposite + 1] * vy;
        if (!(Math.abs(px - window[2 * opposite]) <= 0.01f) || !(Math.abs(py - window[2 * opposite + 1]) <= 0.01f)) {
            return false;
        }
        if (local[2 * opposite] == local[0] || local[2 * opposite + 1] == local[1]) return false;

        double det = (double) ux * vy - (double) vx * uy;
        if (!(Math.abs(det) > 1e-9)) return false;
        double stepX = Math.hypot(vy, uy) / Math.abs(det);
        double stepY = Math.hypot(vx, ux) / Math.abs(det);
        float reach = (float) (0.5 * (stepX + stepY)) + MIN_AA;
        if (!Float.isFinite(reach)) return false;

        float minLx = Math.min(local[0], local[2 * opposite]), maxLx = Math.max(local[0], local[2 * opposite]);
        float minLy = Math.min(local[1], local[2 * opposite + 1]), maxLy = Math.max(local[1], local[2 * opposite + 1]);
        float lx0 = Math.max(-halfW - reach, minLx), lx1 = Math.min(halfW + reach, maxLx);
        float ly0 = Math.max(-halfH - reach, minLy), ly1 = Math.min(halfH + reach, maxLy);
        if (lx0 > lx1 || ly0 > ly1) return false;

        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int c = 0; c < 4; c++) {
            float lx = (c & 1) == 0 ? lx0 : lx1, ly = (c & 2) == 0 ? ly0 : ly1;
            float x = cx + lx * ux + ly * vx, y = cy + lx * uy + ly * vy;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        out[0] = minX - SLACK;
        out[1] = minY - SLACK;
        out[2] = maxX + SLACK;
        out[3] = maxY + SLACK;
        return true;
    }
}
