package com.lowdragmc.lowdraglib2.client.shader;

import com.lowdragmc.lowdraglib2.client.LDLibClientConfig;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.SdfRectBounds;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIBatching;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.OptionalDouble;
import java.util.function.Function;

@OnlyIn(Dist.CLIENT)
public class LDLibRenderTypes extends RenderType {
    private static final RenderType POSITION_COLOR_NO_DEPTH = create("position_color_no_depth",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 256, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false));

    private static final RenderType NO_DEPTH_LINES = create("lines",
            DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 256, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(3f)))
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(ITEM_ENTITY_TARGET)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));


    private static final RenderStateShard.ShaderStateShard GUI_TEXTURE_SHADER = new RenderStateShard.ShaderStateShard(
            LDLibShaders::getGuiTexture);

    private static final Function<ResourceLocation, RenderType> GUI_TEXTURE = Util.<ResourceLocation, RenderType>memoize(
            texture -> create(
                    "gui_texture",
                    DefaultVertexFormat.POSITION_TEX_COLOR,
                    VertexFormat.Mode.QUADS,
                    1536,
                    CompositeState.builder()
                            .setShaderState(GUI_TEXTURE_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            )
    ).andThen(UIBatching::batchable);

    private static final RenderStateShard.ShaderStateShard HSB_SHADER = new RenderStateShard.ShaderStateShard(
            LDLibShaders::getHsbShader);

    private static final RenderType HSB = create("hsb",
            LDLibShaders.HSB_VERTEX_FORMAT, VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(HSB_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderType RECT = create("rect",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES,
            1536, false, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_GUI_OVERLAY_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderType STRIP_LINES = create("stripLines",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLE_STRIP,
            1536, false, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_GUI_OVERLAY_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
    );

    /**
     * Pushes the SDF tuning uniforms right before the shader is used. The supplier runs at draw time, which is
     * before {@code ShaderInstance#apply} uploads the uniform values.
     */
    private static final RenderStateShard.ShaderStateShard SDF_TEXT_SHADER = new RenderStateShard.ShaderStateShard(() -> {
        var shader = LDLibShaders.getSdfText();
        if (shader != null) {
            var sharpness = shader.getUniform("Sharpness");
            if (sharpness != null) sharpness.set(LDLibClientConfig.sharpness());
            var weight = shader.getUniform("Weight");
            if (weight != null) weight.set(LDLibClientConfig.weight());
        }
        return shader;
    });

    /**
     * These mirror vanilla's {@code RenderType.text*} states one for one, only swapping the shader and turning
     * on linear filtering, so LDLib text layers against the rest of the GUI exactly like vanilla text does.
     */
    private static final Function<ResourceLocation, RenderType> SDF_TEXT = Util.<ResourceLocation, RenderType>memoize(
            texture -> create("ldlib_sdf_text", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 786432, false, true,
                    sdfTextState(texture).createCompositeState(false))).andThen(UIBatching::batchable);

    private static final Function<ResourceLocation, RenderType> SDF_TEXT_SEE_THROUGH = Util.<ResourceLocation, RenderType>memoize(
            texture -> create("ldlib_sdf_text_see_through", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 1536, false, true,
                    sdfTextState(texture)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false))).andThen(UIBatching::batchable);

    private static final Function<ResourceLocation, RenderType> SDF_TEXT_POLYGON_OFFSET = Util.<ResourceLocation, RenderType>memoize(
            texture -> create("ldlib_sdf_text_polygon_offset", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 1536, false, true,
                    sdfTextState(texture)
                            .setLayeringState(POLYGON_OFFSET_LAYERING)
                            .createCompositeState(false))).andThen(UIBatching::batchable);

    private static CompositeState.CompositeStateBuilder sdfTextState(ResourceLocation texture) {
        return CompositeState.builder()
                .setShaderState(SDF_TEXT_SHADER)
                // blur = true so the atlas is sampled with GL_LINEAR, which the distance field relies on
                .setTextureState(new TextureStateShard(texture, true, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setLightmapState(LIGHTMAP);
    }

    private static final RenderStateShard.ShaderStateShard GRAPH_WIRE_SHADER = new RenderStateShard.ShaderStateShard(
            LDLibShaders::getGraphWireShader);
    private static final RenderType GRAPH_WIRE = create("graphWire",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.TRIANGLE_STRIP,
            1536, false, false,
            CompositeState.builder()
                    .setShaderState(GRAPH_WIRE_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderStateShard.ShaderStateShard SDF_RECT_SHADER = new RenderStateShard.ShaderStateShard(
            LDLibShaders::getSDFRectBatched);

    /**
     * Premultiplied alpha, which is what the SDF rect fragment shader outputs.
     */
    private static final RenderStateShard.TransparencyStateShard PREMULTIPLIED_TRANSPARENCY =
            new RenderStateShard.TransparencyStateShard("ldlib2_premultiplied_transparency", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            }, () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    /**
     * Rounded, bordered rects whose shape and colors travel per vertex in
     * {@link LDLibShaders#SDF_RECT_VERTEX_FORMAT}. Depth test and write mask are left to the caller, like the
     * immediate SDF rect draw this replaces.
     */
    private static final RenderType SDF_RECT = create("ldlib2_sdf_rect",
            LDLibShaders.SDF_RECT_VERTEX_FORMAT, VertexFormat.Mode.QUADS, 1536, false, false,
            CompositeState.builder()
                    .setShaderState(SDF_RECT_SHADER)
                    .setTransparencyState(PREMULTIPLIED_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false));

    static {
        UIBatching.batchable(SDF_RECT, SdfRectBounds.DRAW_BOUNDS);
        UIBatching.batchable(POSITION_COLOR_NO_DEPTH);
        UIBatching.batchable(HSB);
        UIBatching.batchable(RECT);
        UIBatching.batchable(STRIP_LINES);
        UIBatching.batchable(GRAPH_WIRE);
    }

    private static final RenderStateShard.ShaderStateShard SPRITE_WRAP_SHADER = new RenderStateShard.ShaderStateShard(
            LDLibShaders::getSpriteBlitBatched);

    private static final RenderStateShard.TransparencyStateShard KEEP_TRANSPARENCY =
            new RenderStateShard.TransparencyStateShard("ldlib2_keep_transparency", () -> {}, () -> {});

    /**
     * Tiled sprite centers, whose UV bounds and wrap mode travel per vertex in
     * {@link LDLibShaders#SPRITE_WRAP_VERTEX_FORMAT}. Blending, depth test and write masks are left to the caller,
     * like the immediate tiled draw this replaces; the texture is sampled nearest, like {@link #guiTexture}.
     */
    private static final Function<ResourceLocation, RenderType> SPRITE_WRAP = Util.<ResourceLocation, RenderType>memoize(
            texture -> create("ldlib2_sprite_wrap", LDLibShaders.SPRITE_WRAP_VERTEX_FORMAT,
                    VertexFormat.Mode.QUADS, 1536, false, false,
                    CompositeState.builder()
                            .setShaderState(SPRITE_WRAP_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(KEEP_TRANSPARENCY)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .createCompositeState(false))).andThen(UIBatching::batchable);

    public LDLibRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
    }

    public static RenderType positionColorNoDepth() {
        return POSITION_COLOR_NO_DEPTH;
    }

    public static RenderType noDepthLines() {
        return NO_DEPTH_LINES;
    }

    public static RenderType guiTexture(ResourceLocation location) {
        return GUI_TEXTURE.apply(location);
    }

    public static RenderType hsb() {
        return HSB;
    }

    public static RenderType rect() {
        return RECT;
    }

    public static RenderType stripLines() {
        return STRIP_LINES;
    }

    public static RenderType graphWire() {
        return GRAPH_WIRE;
    }

    public static RenderType sdfRect() {
        return SDF_RECT;
    }

    /**
     * @param texture the sprite's image
     * @return the render type for the tiled center of a {@code SpriteTexture} in {@code REPEAT} or
     * {@code MIRRORED_REPEAT} mode, in {@link LDLibShaders#SPRITE_WRAP_VERTEX_FORMAT}
     */
    public static RenderType spriteWrap(ResourceLocation texture) {
        return SPRITE_WRAP.apply(texture);
    }

    private static final RenderStateShard.ShaderStateShard RASTER_TEXT_SHADER =
            new RenderStateShard.ShaderStateShard(LDLibShaders::getRasterText);

    private static final Function<ResourceLocation, RenderType> RASTER_TEXT = Util.<ResourceLocation, RenderType>memoize(
            texture -> create("ldlib_raster_text", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 786432, false, true,
                    CompositeState.builder()
                            .setShaderState(RASTER_TEXT_SHADER)
                            // nearest: the glyph was rasterized at the size it is drawn at, so one texel is
                            // one device pixel and filtering would only give back the softness this avoids
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setLightmapState(LIGHTMAP)
                            .createCompositeState(false))).andThen(UIBatching::batchable);

    /**
     * Render types for glyphs rasterized at the size they are drawn at. Unlike the distance field they need no
     * see-through or polygon offset variants of their own, so one type covers all three display modes.
     */
    public static GlyphRenderTypes rasterTextGlyphs(ResourceLocation atlasPage) {
        var type = RASTER_TEXT.apply(atlasPage);
        return new GlyphRenderTypes(type, type, type);
    }

    /**
     * Render types for glyphs baked into an SDF glyph atlas page. Mirrors the three display modes vanilla
     * expects from {@link net.minecraft.client.gui.font.GlyphRenderTypes}.
     */
    public static GlyphRenderTypes sdfTextGlyphs(ResourceLocation atlasPage) {
        return new GlyphRenderTypes(SDF_TEXT.apply(atlasPage), SDF_TEXT_SEE_THROUGH.apply(atlasPage),
                SDF_TEXT_POLYGON_OFFSET.apply(atlasPage));
    }
}
