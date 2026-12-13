package com.lowdragmc.lowdraglib2.client.font;

import com.lowdragmc.lowdraglib2.client.shader.LDLibRenderPipelines;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.util.Util;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.pipeline.variant.TextRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.function.Function;

/**
 * Builds the render types LDLib's glyph atlas pages are drawn with.
 * <p>
 * These only cover the {@code MultiBufferSource} path, which is what {@link net.minecraft.client.gui.Font}
 * uses for text drawn into the world or a scene. GUI text never reaches a {@code RenderType}: it is deferred
 * to {@link net.minecraft.client.renderer.state.gui.GuiElementRenderState}, which asks for a
 * {@link net.minecraft.client.gui.GuiPipeline} and a texture binding instead. The pipeline for that path
 * is the {@code guiPipeline} carried on {@link GlyphRenderTypes}.
 * <p>
 * The distance field pages have to be sampled with {@code LINEAR}, which is what reconstructs the field
 * between texels. Vanilla cannot express that for glyphs (its {@code GlyphRenderState} hardcodes
 * {@code NEAREST}), which is the reason LDLib submits its own render state for GUI text rather than going
 * through {@code GuiGraphics#text}.
 */
public final class LDTextRenderTypes {

    private LDTextRenderTypes() {
    }

    private record Key(Identifier atlasPage, boolean linear) {
    }

    private static final Function<Key, RenderType> NORMAL = Util.memoize(
            key -> RenderType.create("ldlib_text", setup(key, TextRenderPipelineVariant.WORLD)));
    private static final Function<Key, RenderType> SEE_THROUGH = Util.memoize(
            key -> RenderType.create("ldlib_text_see_through", setup(key, TextRenderPipelineVariant.WORLD_SEE_THROUGH)));
    private static final Function<Key, RenderType> POLYGON_OFFSET = Util.memoize(
            key -> RenderType.create("ldlib_text_polygon_offset", setup(key, TextRenderPipelineVariant.WORLD_POLYGON_OFFSET)));

    /**
     * The same setup as vanilla's world text render types: a variant that takes part in order-independent
     * transparency hands out one pipeline per stage, see-through text is drawn in a phase of its own and has none.
     */
    private static RenderSetup setup(Key key, TextRenderPipelineVariant variant) {
        var shader = LDLibRenderPipelines.TextShader.of(key.linear());
        var builder = variant.supportsOit()
                ? RenderSetup.builder(stage -> LDLibRenderPipelines.text(new LDLibRenderPipelines.TextParameters(shader, variant, stage)))
                : RenderSetup.nonOitBuilder(LDLibRenderPipelines.text(new LDLibRenderPipelines.TextParameters(shader, variant, null)));
        var filter = key.linear() ? FilterMode.LINEAR : FilterMode.NEAREST;
        builder.withTexture("Sampler0", key.atlasPage(), () -> RenderSystem.getSamplerCache().getClampToEdge(filter))
                .useLightmap();
        if (variant.hasPolygonOffset()) {
            builder.sortOnUpload();
        }
        return builder.createRenderSetup();
    }

    /**
     * @param atlasPage the texture id the page is registered under
     * @param linear    true for distance field pages, false for pages rasterized at their drawn size
     */
    public static GlyphRenderTypes of(Identifier atlasPage, boolean linear) {
        var key = new Key(atlasPage, linear);
        return new GlyphRenderTypes(
                NORMAL.apply(key),
                SEE_THROUGH.apply(key),
                POLYGON_OFFSET.apply(key),
                LDLibRenderPipelines.guiText(LDLibRenderPipelines.TextShader.of(linear)));
    }
}
