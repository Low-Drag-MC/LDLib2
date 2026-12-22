package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Edges are in pixels here; {@code scale} pixels make a gui unit, which is what bounds and clips are in. */
class ElementAreaTest {
    private static ElementArea area(double x0, double x1, double scale, ScreenRectangle scissor) {
        return ElementArea.of(x0, 0.25, x1, 7.75, scale, scale, scissor, true);
    }

    @Test
    void aClipThatCutsNothingIsLeftOut() {
        var clip = new ScreenRectangle(10, 0, 20, 10);
        assertNull(area(40, 120, 4, clip).scissor());
        assertNull(area(39.6, 120.4, 4, clip).scissor(), "neither edge reaches the next pixel's centre");
        assertSame(clip, area(39.4, 120, 4, clip).scissor());
        assertSame(clip, area(40, 120.6, 4, clip).scissor());
        assertSame(clip, area(39.5, 120, 4, clip).scissor(), "an edge through a pixel's centre may cover it");
    }

    @Test
    void aClipIsKeptWhenItShouldBe() {
        var clip = new ScreenRectangle(10, 0, 20, 10);
        assertSame(clip, ElementArea.of(50, 1, 60, 2, 4, 4, clip, false).scissor());
    }

    @Test
    void nothingIsDrawnOutsideTheClip() {
        var clip = new ScreenRectangle(10, 0, 20, 10);
        assertNull(area(0, 40, 4, clip).bounds());
        assertNull(area(0, 40.4, 4, clip).bounds());
        assertNotNull(area(0, 40.6, 4, clip).bounds());
        assertNull(area(120, 200, 4, clip).bounds());
    }

    @Test
    void boundsHoldEveryPixelCovered() {
        var random = new Random(11);
        for (int i = 0; i < 20_000; i++) {
            double scale = switch (random.nextInt(4)) {
                case 0 -> 1;
                case 1 -> 3;
                case 2 -> 4;
                default -> 1103 / 368d;
            };
            double x0 = random.nextDouble() * 400 - 50, x1 = x0 + random.nextDouble() * 60;
            var bounds = area(x0, x1, scale, null).bounds();
            assertNotNull(bounds);
            for (long pixel = (long) Math.floor(x0) - 2; pixel <= x1 + 2; pixel++) {
                if (pixel + 0.5 < x0 || pixel + 0.5 > x1) continue;
                assertTrue(bounds.left() * scale <= pixel + 1e-3 && bounds.right() * scale >= pixel + 1 - 1e-3,
                        pixel + " of " + x0 + ".." + x1 + " at " + scale + " in " + bounds);
            }
        }
    }

    @Test
    void aShapeBetweenTwoPixelCentresStillHasBounds() {
        var bounds = area(10.6, 10.9, 1, null).bounds();
        assertNotNull(bounds);
        assertEquals(1, bounds.width());
    }
}
