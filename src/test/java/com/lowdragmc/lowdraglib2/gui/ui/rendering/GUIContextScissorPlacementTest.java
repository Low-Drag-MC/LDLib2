package com.lowdragmc.lowdraglib2.gui.ui.rendering;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext.ScissorPlacement;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A subtree placed inside the scissor box skips each element's own test, and one placed outside is not drawn at all,
 * so the placement of a box has to agree with the test of every box within it.
 */
class GUIContextScissorPlacementTest {
    private static final int CASES = 20_000;
    private static final int BOXES_PER_CASE = 40;

    @Test
    void everyBoxWithinAPlacedBoxIsTestedTheSameWay() {
        var random = new Random(20261212);
        int inside = 0, outside = 0;
        for (int i = 0; i < CASES; i++) {
            var scissor = scissor(random);
            float minX = coordinate(random), minY = coordinate(random);
            float maxX = minX + extent(random), maxY = minY + extent(random);
            var placement = GUIContext.place(scissor, minX, minY, maxX, maxY);
            if (placement == ScissorPlacement.PARTLY) continue;
            if (placement == ScissorPlacement.INSIDE) inside++;
            else outside++;
            for (int b = 0; b < BOXES_PER_CASE; b++) {
                float left = within(random, minX, maxX), right = within(random, left, maxX);
                float top = within(random, minY, maxY), bottom = within(random, top, maxY);
                var passes = GUIContext.isInside(scissor, left, top, right - left, bottom - top);
                var box = "[%s, %s]x[%s, %s] in [%s, %s]x[%s, %s] against %s"
                        .formatted(left, right, top, bottom, minX, maxX, minY, maxY, scissor);
                if (placement == ScissorPlacement.INSIDE) assertTrue(passes, box);
                else assertFalse(passes, box);
            }
        }
        assertTrue(inside > 100, "few cases were inside: " + inside);
        assertTrue(outside > 100, "few cases were outside: " + outside);
    }

    @Test
    void theEdgesArePlacedAsTheTestRoundsThem() {
        var scissor = new ScreenRectangle(10, 10, 20, 20);
        // the test rounds a box outwards to whole pixels and is strict
        assertEquals(ScissorPlacement.PARTLY, GUIContext.place(scissor, 0, 15, 10.25f, 20));
        assertTrue(GUIContext.isInside(scissor, 10.1f, 15, 0.1f, 1));
        assertEquals(ScissorPlacement.OUTSIDE, GUIContext.place(scissor, 0, 15, 10, 20));
        assertFalse(GUIContext.isInside(scissor, 5, 15, 5, 1));
        assertEquals(ScissorPlacement.PARTLY, GUIContext.place(scissor, 29.5f, 15, 40, 20));
        assertTrue(GUIContext.isInside(scissor, 29.5f, 15, 0, 0));
        assertEquals(ScissorPlacement.PARTLY, GUIContext.place(scissor, 10, 15, 20, 20));
        assertEquals(ScissorPlacement.INSIDE, GUIContext.place(scissor, 10.5f, 10.5f, 29.5f, 29.5f));
    }

    @Test
    void withNoScissorEverythingIsInside() {
        assertEquals(ScissorPlacement.INSIDE, GUIContext.place(null, -1e5f, -1e5f, 1e5f, 1e5f));
        assertTrue(GUIContext.isInside(null, -1e5f, -1e5f, 0, 0));
    }

    @Test
    void anEmptyScissorHasNothingInside() {
        var empty = ScreenRectangle.empty();
        assertEquals(ScissorPlacement.OUTSIDE, GUIContext.place(empty, 1, 1, 5, 5));
        assertEquals(ScissorPlacement.PARTLY, GUIContext.place(empty, -1, -1, 1, 1));
        assertFalse(GUIContext.isInside(empty, 1, 1, 4, 4));
    }

    private static ScreenRectangle scissor(Random random) {
        if (random.nextInt(50) == 0) return ScreenRectangle.empty();
        return new ScreenRectangle(random.nextInt(41) - 20, random.nextInt(41) - 20, random.nextInt(21), random.nextInt(21));
    }

    /** On a 1/64 grid, often on a whole pixel, where the rounding of the edges turns. */
    private static float coordinate(Random random) {
        var whole = random.nextInt(61) - 30;
        return random.nextBoolean() ? whole : whole + random.nextInt(64) / 64f;
    }

    private static float extent(Random random) {
        return random.nextInt(5) == 0 ? 0 : random.nextInt(20 * 64) / 64f;
    }

    private static float within(Random random, float from, float to) {
        return switch (random.nextInt(4)) {
            case 0 -> from;
            case 1 -> to;
            default -> from + Math.round((to - from) * random.nextFloat() * 64) / 64f;
        };
    }
}
