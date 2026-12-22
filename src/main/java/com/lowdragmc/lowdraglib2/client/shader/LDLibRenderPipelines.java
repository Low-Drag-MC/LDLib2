package com.lowdragmc.lowdraglib2.client.shader;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.TextRenderPipelineVariant;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Every pipeline LDLib draws with, grouped by the kind of render pass it is drawn in.
 * <p>
 * A pipeline is compiled against the layout of the pass it is used in (its attachment formats), not on its own, so
 * each group below knows its layout and registers itself for precompilation with it:
 * <ul>
 *     <li><b>GUI</b>: {@link GuiPipeline}s, drawn by the GUI renderer into its colour-only pass. They state no depth,
 *     the pass has no depth attachment to test against.</li>
 *     <li><b>World</b>: {@link RenderPipeline}s for render types drawn into a level-style colour + depth pass.</li>
 *     <li><b>Text</b>: built on demand per {@link TextParameters}, the way vanilla's {@code RenderPipelines#text} is,
 *     so the world variants also get one pipeline per order-independent transparency stage.</li>
 *     <li><b>Utility</b>: full-screen passes LDLib opens itself, each with its own layout.</li>
 * </ul>
 */
public final class LDLibRenderPipelines {
    private LDLibRenderPipelines() {
    }

    /** Pipelines precompiled for the GUI renderer's pass, in declaration order. Above the fields that fill it. */
    private static final List<RenderPipeline> GUI = new ArrayList<>();
    /** Pipelines precompiled for a level-style colour + depth pass. Above the fields that fill it. */
    private static final List<RenderPipeline> WORLD = new ArrayList<>();

    /** What every GUI pipeline binds: the same groups as vanilla's {@code RenderPipelines#gui}. */
    private static final RenderPipeline.Snippet GUI_SNIPPET = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .buildSnippet();

    private static GuiPipeline gui(RenderPipeline pipeline) {
        GUI.add(pipeline);
        return GuiPipeline.of(() -> pipeline);
    }

    private static RenderPipeline world(RenderPipeline pipeline) {
        WORLD.add(pipeline);
        return pipeline;
    }

    // ------------------------------------------------------------------------------------------------------------
    // GUI
    // ------------------------------------------------------------------------------------------------------------

    public static final GuiPipeline GUI_TRIANGLE = gui(RenderPipeline.builder(GUI_SNIPPET)
            .withVertexShader("core/gui")
            .withFragmentShader("core/gui")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withLocation(LDLib2.id("pipeline/gui_triangle"))
            .build());

    /**
     * Lines as a quad to a segment. Any number of them share a draw, where {@link #STRIP_LINES} takes one each.
     */
    public static final GuiPipeline QUAD_LINES = gui(RenderPipeline.builder(GUI_SNIPPET)
            .withVertexShader("core/gui")
            .withFragmentShader("core/gui")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withLocation(LDLib2.id("pipeline/quad_lines"))
            .build());

    public static final GuiPipeline STRIP_LINES = gui(RenderPipeline.builder(GUI_SNIPPET)
            .withVertexShader("core/gui")
            .withFragmentShader("core/gui")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
            .withLocation(LDLib2.id("pipeline/strip_lines"))
            .build());

    public static final GuiPipeline GRAPH_WIRE = gui(RenderPipeline.builder(GUI_SNIPPET)
            .withVertexShader("core/position_tex_color")
            .withFragmentShader(LDLib2.id("core/graph_wire"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withLocation(LDLib2.id("pipeline/graph_wire"))
            .build());

    public static final GuiPipeline ROUNDED_RECT = gui(RenderPipeline.builder(GUI_SNIPPET)
            .withVertexShader(LDLib2.id("core/rounded_rect"))
            .withFragmentShader(LDLib2.id("core/rounded_rect"))
            .withVertexBinding(0, LDLibShaders.ROUNDED_RECT_FORMAT)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withLocation(LDLib2.id("pipeline/rounded_rect"))
            .build());

    public static final GuiPipeline HSB = gui(RenderPipeline.builder(GUI_SNIPPET)
            .withVertexShader(LDLib2.id("core/hsb_block"))
            .withFragmentShader(LDLib2.id("core/hsb_block"))
            .withVertexBinding(0, LDLibShaders.HSB_VERTEX_FORMAT)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withLocation(LDLib2.id("pipeline/hsb"))
            .build());

    /**
     * Multiplies destination color and alpha by mask sample's factor. Used by visual-layer
     * mask baking: after a UI subtree is rendered into an off-target, draw the mask
     * with this pipeline to punch the mask shape into the off-target while preserving
     * premultiplied-alpha semantics for the final {@link GuiPipeline#TEXTURED_PREMULTIPLIED_ALPHA} blit.
     * Blend: (ZERO, SRC_ALPHA, ZERO, SRC_ALPHA) -> dst.rgba *= src.alpha.
     */
    public static final GuiPipeline MASK_ALPHA_MULTIPLY = gui(RenderPipeline.builder(GUI_SNIPPET)
            .withVertexShader(LDLib2.id("core/mask_alpha_multiply"))
            .withFragmentShader(LDLib2.id("core/mask_alpha_multiply"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withColorTargetState(new ColorTargetState(new BlendFunction(
                    BlendFactor.ZERO, BlendFactor.SRC_ALPHA,
                    BlendFactor.ZERO, BlendFactor.SRC_ALPHA)))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withLocation(LDLib2.id("pipeline/mask_alpha_multiply"))
            .build());

    // ------------------------------------------------------------------------------------------------------------
    // World
    // ------------------------------------------------------------------------------------------------------------

    /** Translucent position-colour geometry drawn over everything, still writing depth. */
    public static final RenderPipeline POSITION_COLOR_NO_DEPTH = world(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withLocation(LDLib2.id("pipeline/position_color_no_depth"))
            .build());

    /** Additive (lightning-blended) quads over a block, without a depth test. */
    public static final RenderPipeline BLOCK_OVERLAY = world(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withLocation(LDLib2.id("pipeline/block_overlay"))
            .build());

    /** Vanilla's line shader, translucent and drawn over everything. */
    public static final RenderPipeline NO_DEPTH_LINES = world(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withVertexShader("core/rendertype_lines")
            .withFragmentShader("core/rendertype_lines")
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
            .withPrimitiveTopology(PrimitiveTopology.LINES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withLocation(LDLib2.id("pipeline/no_depth_lines"))
            .build());

    // ------------------------------------------------------------------------------------------------------------
    // Text
    // ------------------------------------------------------------------------------------------------------------

    /** The two glyph shaders LDLib's atlas pages are drawn with. */
    public enum TextShader {
        /** Glyphs sampled from a signed distance field atlas, which has to be sampled {@code LINEAR}. */
        SDF("sdf_text"),
        /** Glyphs rasterized at the size they are drawn at, one texel to a device pixel, sampled {@code NEAREST}. */
        RASTER("raster_text");

        private final String shader;

        TextShader(String shader) {
            this.shader = shader;
        }

        public static TextShader of(boolean linear) {
            return linear ? SDF : RASTER;
        }
    }

    /**
     * One LDLib text pipeline: a glyph shader, one of vanilla's text variants (which decides depth, polygon offset,
     * fog and light, and whether it takes part in order-independent transparency), and the transparency stage, null
     * outside it. The grayscale variants are not used: LDLib's pages are single channel coverage either way.
     */
    public record TextParameters(TextShader shader, TextRenderPipelineVariant variant, @Nullable OitStage oitStage) {
    }

    /** The variants LDLib draws text with. */
    private static final List<TextRenderPipelineVariant> TEXT_VARIANTS = List.of(
            TextRenderPipelineVariant.GUI,
            TextRenderPipelineVariant.WORLD,
            TextRenderPipelineVariant.WORLD_POLYGON_OFFSET,
            TextRenderPipelineVariant.WORLD_SEE_THROUGH);

    /**
     * The text pipeline for {@code params}, built once and cached by vanilla's dynamic pipeline cache.
     * <p>
     * Mirrors {@code RenderPipelines#text}: no depth for the GUI or see-through text, the depth test (and the polygon
     * offset that keeps text off the surface it sits on) for the world, fog and lightmap only where vanilla applies
     * them, and the OIT snippets for each transparency stage. Unlike vanilla's, every variant shares
     * {@link LDLibShaders#SDF_TEXT_FORMAT}, because one glyph emits the same vertices into the GUI and into a
     * {@code MultiBufferSource}.
     */
    public static RenderPipeline text(TextParameters params) {
        return RenderPipelines.dynamicPipeline(params, LDLib2.id("text"), p -> {
            var variant = p.variant();
            var builder = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexShader(LDLib2.id("core/" + p.shader().shader))
                    .withFragmentShader(LDLib2.id("core/" + p.shader().shader))
                    .withVertexBinding(0, LDLibShaders.SDF_TEXT_FORMAT)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS);
            if (variant.affectedByFogAndLight()) {
                builder.withBindGroupLayout(BindGroupLayouts.FOG)
                        .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
                        .withShaderDefine("AFFECTED_BY_FOG_AND_LIGHT");
            }
            return RenderPipelines.finishDynamicPipeline(builder,
                    LDLib2.id(p.shader().shader + "_" + variant.name()),
                    variant.supportsOit(),
                    p.oitStage(),
                    nonOit -> {
                        nonOit.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
                        if (variant.hasPolygonOffset()) {
                            // reversed depth: towards the viewer is a positive bias, the same as vanilla's
                            nonOit.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, 1.0F, 10.0F));
                        } else if (variant.affectedByFogAndLight()) {
                            nonOit.withDepthStencilState(DepthStencilState.DEFAULT);
                        } else {
                            nonOit.withDepthStencilState(Optional.empty());
                        }
                    });
        });
    }

    /** The GUI text pipelines, one per glyph shader. Resolved lazily, like vanilla's {@link GuiPipeline#TEXT}. */
    public static final GuiPipeline SDF_TEXT_GUI = GuiPipeline.of(
            () -> text(new TextParameters(TextShader.SDF, TextRenderPipelineVariant.GUI, null)));
    public static final GuiPipeline RASTER_TEXT_GUI = GuiPipeline.of(
            () -> text(new TextParameters(TextShader.RASTER, TextRenderPipelineVariant.GUI, null)));

    public static GuiPipeline guiText(TextShader shader) {
        return shader == TextShader.SDF ? SDF_TEXT_GUI : RASTER_TEXT_GUI;
    }

    // ------------------------------------------------------------------------------------------------------------
    // Utility passes
    // ------------------------------------------------------------------------------------------------------------

    /** The single channel target the UI recorder converts frames into. */
    public static final RenderPassLayout I420_LAYOUT = RenderPassLayout.simple("ldlib2 I420", GpuFormat.R8_UNORM);

    /**
     * The UI recorder's frame conversion ({@code uitest.record.YuvConverter}): a region of {@code Source}, cropped and
     * scaled, written as the bytes of one I420 frame into a single-channel target ({@link #I420_LAYOUT}). Drawn only
     * by {@code -PldRecord} runs, so it is left to compile on first use; a full-screen triangle, so it needs neither
     * vertices nor the game's transforms.
     */
    public static final RenderPipeline UITEST_I420 = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(LDLib2.id("pipeline/uitest_i420"))
            .withVertexShader("core/screentriangle")
            .withFragmentShader(LDLib2.id("uitest/i420"))
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("Source", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("I420Params", UniformType.UNIFORM_BUFFER)
                    .build())
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    /**
     * Copies a whole colour texture into the bound target, colour only: a target cleared to opaque first stays opaque,
     * whatever alpha the source was left with. See {@code GameFrameCapture}. Drawn into {@link RenderPassLayouts#COLOR_ONLY}.
     */
    public static final RenderPipeline OPAQUE_SCREEN_COPY = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withVertexShader("core/screentriangle")
            .withFragmentShader("core/blit_screen")
            .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
            .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_COLOR))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withLocation(LDLib2.id("pipeline/opaque_screen_copy"))
            .build();

    public static void register(RegisterRenderPipelinesEvent event) {
        GUI.forEach(pipeline -> event.registerStaticPipeline(pipeline, RenderPassLayouts.COLOR_ONLY));
        WORLD.forEach(pipeline -> event.registerStaticPipeline(pipeline, RenderPassLayouts.COLOR_DEPTH));
        event.registerStaticPipeline(OPAQUE_SCREEN_COPY, RenderPassLayouts.COLOR_ONLY);
        event.registerDynamicPipelines((registrar, context) -> {
            for (var shader : TextShader.values()) {
                for (var variant : TEXT_VARIANTS) {
                    var plain = text(new TextParameters(shader, variant, null));
                    if (variant == TextRenderPipelineVariant.GUI) {
                        registrar.register(plain, RenderPassLayouts.COLOR_ONLY);
                        continue;
                    }
                    // registerOit only adds the stage pipelines, and only while improved transparency is on
                    registrar.register(plain, RenderPassLayouts.COLOR_DEPTH);
                    if (variant.supportsOit()) {
                        registrar.registerOit(stage -> text(new TextParameters(shader, variant, stage)));
                    }
                }
            }
        });
    }
}
