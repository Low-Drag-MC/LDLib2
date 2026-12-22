package com.lowdragmc.lowdraglib2.client.scene;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SceneRenderStateTest {
    @Test
    void boundsUseTransformedScreenCoordinates() {
        var pose = new Matrix3x2f().translation(40.0f, 30.0f);

        SceneRenderState state;
        try (var ignored = UISurface.push(new Surface())) {
            state = new SceneRenderState(
                    null,
                    10.0f, 20.0f, 100.0f, 50.0f,
                    0, 0,
                    pose,
                    10, 20, 110, 70,
                    1.0f,
                    null
            );
        }

        var bounds = state.bounds();

        assertNotNull(bounds);
        assertEquals(50, bounds.left());
        assertEquals(50, bounds.top());
        assertEquals(100, bounds.width());
        assertEquals(50, bounds.height());
    }

    /** The game window is out of reach in a unit test. */
    private static final class Surface implements UISurface {
        @Override
        public RenderTarget target() {
            throw new UnsupportedOperationException();
        }

        @Override
        public int framebufferWidth() {
            return screenWidth();
        }

        @Override
        public int framebufferHeight() {
            return screenHeight();
        }

        @Override
        public double guiScale() {
            return 2;
        }

        @Override
        public int screenWidth() {
            return 800;
        }

        @Override
        public int screenHeight() {
            return 600;
        }

        @Override
        public long windowHandle() {
            return 0;
        }
    }
}
