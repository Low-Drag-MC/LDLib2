package com.lowdragmc.lowdraglib2.gui.ui.rendering.batch;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class BatchKeysTest {
    private record Element(RenderPipeline pipeline, TextureSetup textureSetup, @Nullable ScreenRectangle scissorArea)
            implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer consumer) {
        }

        @Override
        public ScreenRectangle bounds() {
            return new ScreenRectangle(0, 0, 1, 1);
        }
    }

    private static Element element(@Nullable ScreenRectangle clip) {
        return new Element(RenderPipelines.GUI, TextureSetup.noTexture(), clip);
    }

    @Test
    void equalClipsShareAKey() {
        var keys = new BatchKeys();
        int key = keys.of(element(new ScreenRectangle(1, 2, 3, 4)));
        keys.of(element(null));
        assertEquals(key, keys.of(element(new ScreenRectangle(1, 2, 3, 4))));
    }

    @Test
    void pipelineAndClipTellElementsApart() {
        var keys = new BatchKeys();
        var clip = new ScreenRectangle(1, 2, 3, 4);
        int key = keys.of(element(clip));
        assertNotEquals(key, keys.of(element(null)));
        assertNotEquals(key, keys.of(element(new ScreenRectangle(1, 2, 3, 5))));
        assertNotEquals(key, keys.of(new Element(RenderPipelines.GUI_TEXTURED, TextureSetup.noTexture(), clip)));
    }

    @Test
    void keysStayWhenThereAreManyAndStartOverWhenCleared() {
        var keys = new BatchKeys();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 500; i++) {
                assertEquals(i, keys.of(element(new ScreenRectangle(i % 7, i, 10, 10))));
            }
            for (int i = 499; i >= 0; i--) {
                assertEquals(i, keys.of(element(new ScreenRectangle(i % 7, i, 10, 10))));
            }
            keys.clear();
        }
    }
}
