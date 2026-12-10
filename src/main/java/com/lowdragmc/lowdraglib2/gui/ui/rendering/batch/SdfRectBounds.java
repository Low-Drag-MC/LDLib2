package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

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
final class SdfRectBounds {
    /** Window pixels added on every side against rounding differences between this and the GPU. */
    static final float SLACK = 0.5f;
    /** The shader never lets {@code fwidth} fall below this. */
    private static final float MIN_AA = 1e-3f;

    private SdfRectBounds() {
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
