package com.lowdragmc.lowdraglib2.gui.ui.elements;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link Math#clamp} throws on reversed or NaN bounds, which scroll steps and style-driven zoom limits can produce.
 */
class ClampBoundsTest {

    @Test
    void scrollClampKeepsSignAndBounds() {
        assertEquals(0.2f, ScrollerView.scrollClamp(0.1f, 0.2f, 0.5f));
        assertEquals(-0.2f, ScrollerView.scrollClamp(-0.1f, 0.2f, 0.5f));
        assertEquals(0.3f, ScrollerView.scrollClamp(0.3f, 0.2f, 0.5f));
        assertEquals(-0.5f, ScrollerView.scrollClamp(-0.9f, 0.2f, 0.5f));
    }

    @Test
    void scrollClampToleratesDegenerateBounds() {
        // content narrower than the view port divides by a negative or zero extent
        assertDoesNotThrow(() -> ScrollerView.scrollClamp(0.5f, 8f / -10f, 16f / -10f));
        assertDoesNotThrow(() -> ScrollerView.scrollClamp(0.5f, 8f / 0f, 16f / 0f));
        assertDoesNotThrow(() -> ScrollerView.scrollClamp(0.5f, 0f / 0f, 0f / 0f));
    }

    @Test
    void graphViewScaleFollowsStyleLimits() {
        assertEquals(2f, GraphView.clampScale(5f, 0.5f, 2f));
        assertEquals(0.5f, GraphView.clampScale(0.1f, 0.5f, 2f));
        assertEquals(1f, GraphView.clampScale(1f, 0.5f, 2f));
    }

    @Test
    void graphViewScaleWithReversedStyleLimitsUsesMinimum() {
        assertEquals(3f, GraphView.clampScale(1f, 3f, 2f));
        assertEquals(3f, GraphView.clampScale(5f, 3f, 2f));
    }
}
