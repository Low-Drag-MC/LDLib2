package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.client.shader.LDLibRenderTypes;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.SceneEditor;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.utils.BlockModelObject;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.utils.TransformGizmo;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SDFRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ColorSelector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ProgressBar;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIBatching;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.MCSprites;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.math.Size;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.ui.TestScene;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.capture.FrameCapture;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TimeSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.neoforged.neoforge.client.GlStateBackup;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Batched UI drawing must produce exactly the pixels immediate drawing does. Every scene is captured with the
 * pipeline off, on, off and on again: the two "off" frames prove the scene holds still, and each "on" frame must
 * equal the "off" frame next to it pixel for pixel.
 *
 * <p>Minecraft's clock ({@link Util#timeSource}) is frozen for each comparison, which stops ticks, partial ticks,
 * caret blink, scrolling text and every other animation that reads it, so animated scenes are held to the same
 * standard. The runner's settle delay reads the same clock, which is why this scenario settles for 0 ms and
 * waits in frames instead.
 *
 * <p>A last group compares the per-vertex SDF rect against a copy of the uniform-based one it replaced, drawn
 * in the same frame setup, so the shader conversion is held to the same standard.
 */
@LDLRegisterClient(name = UIBatchingEquivalenceScenario.NAME, group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingEquivalenceScenario implements UIScenario {
    static final String NAME = "ui_batching_equivalence";
    private static final int SETTLE_FRAMES = 3;
    private static final int OPAQUE = 0xFF2B2D30;

    private static TimeSource.NanoTimeSource liveClock;
    static final List<String> EXAMPLES = List.of("button", "label", "text-area", "progress-bar",
            "item-fluid-slots", "toggle", "switch", "selector", "scroller", "text-field", "tag-field",
            "structured-tag-editor", "tree-list", "code-editor", "scene", "search-component", "color-selector",
            "tab-view", "scroller-view", "graph-view", "split-view");

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("rendering", "visual")
                .defaultSettleMs(0)
                .defaultTimeoutMs(60_000)
                .scenarioTimeoutMs(15 * 60_000);
    }

    @Override
    public void define(ScenarioBuilder s) {
        scene(s, "editor", UIRenderBenchScenario::editorScene, UIRenderBenchScenario::showDesign);
        scene(s, "code", UIRenderBenchScenario::codeScene, ctx -> {});
        scene(s, "graph", UIRenderBenchScenario::graphScene, ctx -> {});
        scene(s, "widgets_modern", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.MODERN), ctx -> {});
        scene(s, "widgets_gdp", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.GDP), ctx -> {});
        scene(s, "widgets_mc", ctx -> UIRenderBenchScenario.widgetScene(ctx, StylesheetManager.MC), ctx -> {});
        scene(s, "list", UIRenderBenchScenario::listScene, ctx -> {});
        scene(s, "items", UIBatchingEquivalenceScenario::itemScene, ctx -> {});
        scene(s, "transforms", UIBatchingEquivalenceScenario::transformScene, ctx -> {});
        scene(s, "layers", UIBatchingEquivalenceScenario::layerScene, ctx -> {});
        scene(s, "sdf_shapes", ctx -> sdfScene(ctx, false), ctx -> {});
        scene(s, "sprites", ctx -> UIRenderBenchScenario.spriteScene(ctx, false), ctx -> {});
        scene(s, "third_party", UIBatchingEquivalenceScenario::thirdPartyScene, ctx -> {
            ThirdPartyRenderTypes.PROBLEMS.clear();
            ThirdPartyRenderTypes.probes = 0;
        }, UIBatchingEquivalenceScenario::checkDrawVertices);
        scene(s, "vanilla_text", UIBatchingEquivalenceScenario::vanillaTextScene, ctx -> {},
                UIBatchingEquivalenceScenario::checkVanillaText);

        worldScene(s, "scene_perspective", ctx -> worldScene(ctx, false, false, true));
        worldScene(s, "scene_ortho", ctx -> worldScene(ctx, false, true, false));
        worldScene(s, "scene_fbo", ctx -> worldScene(ctx, true, false, false));
        worldScene(s, "scene_editor_gizmo", UIBatchingEquivalenceScenario::gizmoScene);
        scene(s, "perspective_overlay", UIBatchingEquivalenceScenario::perspectiveScene, ctx -> {});
        readBack(s, "readback_scene_perspective", ctx -> samplingScene(ctx, false), true);
        readBack(s, "readback_scene_ortho", ctx -> samplingScene(ctx, true), true);
        readBack(s, "readback_ui", UIBatchingEquivalenceScenario::samplingUi, false);

        s.group("component examples", g -> {
            g.openScreenTest("component_examples")
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .awaitElement("#right_container")
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop);
            for (var example : EXAMPLES) {
                g.step("show " + example, ctx -> ctx.el("#example-" + example).as(Toggle.class).setValue(true, true))
                        .frames(10);
                compare(g, "example_" + example);
            }
            g.closeScreen();
        });

        // the legacy rect transforms its corners on the GPU, the new one on the CPU to batch them: a rotated corner
        // landing on a rasterizer snapping boundary may round the other way, one level off along that edge
        legacy(s, "legacy sdf rect", "sdf", ctx -> sdfScene(ctx, true), UIBatchingEquivalenceScenario::useSdf, 1);
        legacy(s, "legacy tiled sprite", "sprite", ctx -> UIRenderBenchScenario.spriteScene(ctx, true),
                UIRenderBenchScenario::useSprites, 0);

        s.teardown("default pipeline, live clock and test textures", ctx -> {
            UIDrawBatcher.setOverride(null);
            thawClock();
            var textures = Minecraft.getInstance().getTextureManager();
            textures.release(SWAPPED);
            if (dynamic != null) {
                textures.release(DYNAMIC);
                dynamic = null;
            }
            if (depthCopy != null) {
                depthCopy.destroyBuffers();
                depthCopy = null;
            }
        });
    }

    static void freezeClock() {
        if (liveClock != null) return;
        liveClock = Util.timeSource;
        long now = liveClock.getAsLong();
        Util.timeSource = () -> now;
    }

    /** Hands time back to the clock it was taken from; it jumps forward by however long it stood still. */
    static void thawClock() {
        if (liveClock == null) return;
        Util.timeSource = liveClock;
        liveClock = null;
    }

    /**
     * Compares a texture's pre-batching implementation, drawn immediately, with its current one drawn both ways.
     * {@code use} switches every texture of the scene between the two; {@code tolerance} is the channel delta allowed.
     */
    private static void legacy(ScenarioBuilder s, String group, String name, Function<TestContext, ModularUI> factory,
                               BiConsumer<TestContext, Boolean> use, int tolerance) {
        s.group(group, g -> {
            g.openModularUI(name + "_legacy", factory)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop)
                    .frames(10)
                    .step("immediate, legacy " + name, ctx -> {
                        freezeClock();
                        UIDrawBatcher.setOverride(false);
                        use.accept(ctx, true);
                    })
                    .frames(SETTLE_FRAMES)
                    .step("capture legacy " + name, ctx -> ctx.put("legacy_ref", grab()))
                    .step("immediate, new " + name, ctx -> use.accept(ctx, false))
                    .frames(SETTLE_FRAMES)
                    .step("new " + name + " matches legacy drawn immediately",
                            ctx -> expectSame(ctx, ctx.scenarioName(), name + "_legacy_vs_new_immediate",
                                    ctx.get("legacy_ref"), grab(), tolerance))
                    .step("batched, new " + name, ctx -> UIDrawBatcher.setOverride(true))
                    .frames(SETTLE_FRAMES)
                    .step("batched " + name + " matches legacy",
                            ctx -> expectSame(ctx, ctx.scenarioName(), name + "_legacy_vs_new_batched",
                                    ctx.get("legacy_ref"), grab(), tolerance))
                    .step("release", ctx -> {
                        ctx.state().remove("legacy_ref");
                        UIDrawBatcher.setOverride(null);
                        thawClock();
                    })
                    .closeScreen();
        });
    }

    static void scene(ScenarioBuilder s, String name, Function<TestContext, ModularUI> factory,
                      Consumer<TestContext> setup) {
        scene(s, name, factory, setup, null);
    }

    private static void scene(ScenarioBuilder s, String name, Function<TestContext, ModularUI> factory,
                              Consumer<TestContext> setup, @Nullable Consumer<TestContext> verify) {
        s.group(name, g -> {
            g.openModularUI(name, factory)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(5)
                    .step("set up " + name, setup)
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop)
                    .frames(30);
            compare(g, name);
            if (verify != null) g.step("verify " + name, verify);
            g.closeScreen();
        });
    }

    private static void checkDrawVertices(TestContext ctx) {
        int probes = ThirdPartyRenderTypes.probes;
        var problems = ThirdPartyRenderTypes.PROBLEMS;
        ctx.check("third_party: a custom DrawBounds was consulted", probes > 0, "> 0", probes);
        ctx.check("third_party: DrawVertices kept its contract", problems.isEmpty(), "no problems",
                problems.size() + " " + problems.stream().distinct().limit(3).toList());
        ctx.check("third_party: DrawVertices refuses reads once DrawBounds#compute returned",
                probes > 0 && ThirdPartyRenderTypes.keptViewRefused());
    }

    private static void checkVanillaText(TestContext ctx) {
        var types = new ArrayList<RenderType>();
        var builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
        for (var mode : Font.DisplayMode.values()) {
            Minecraft.getInstance().font.drawInBatch("A生", 0, 0, 0xFFFFFFFF, false, new Matrix4f(), type -> {
                types.add(type);
                return builder;
            }, mode, 0, LightTexture.FULL_BRIGHT);
        }
        var mesh = builder.build();
        if (mesh != null) mesh.close();
        var refused = types.stream().filter(type -> !UIBatching.isBatchable(type))
                .map(UIRenderProfiler::renderTypeName).distinct().toList();
        ctx.check("vanilla_text: every type Minecraft's font draws with is batchable",
                !types.isEmpty() && refused.isEmpty(), "none refused", types.size() + " draws, refused " + refused);
    }

    /**
     * A 3D scene inside the UI, compared like any other scene. Its content runs a pass that changes GL state
     * behind {@link com.mojang.blaze3d.platform.GlStateManager}'s back, as Photon's scene pipeline does, so a
     * draw deferred from inside the scene would be replayed under the wrong state.
     */
    private static void worldScene(ScenarioBuilder s, String name, Function<TestContext, ModularUI> factory) {
        s.group(name, g -> {
            g.openModularUI(name, factory)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop)
                    .waitUntil("the scene is ready", ctx -> {
                        Scene scene = ctx.get(SCENE);
                        return scene.getRenderer() != null && !scene.getRenderer().isCompiling();
                    })
                    .frames(30)
                    .step("forget earlier frames", ctx -> recordedInScene = false);
            compare(g, name);
            g.check(name + ": nothing was recorded while the 3D scene drew", ctx -> !recordedInScene)
                    .step("release", ctx -> {
                        ctx.log("%s: %s inside the scene".formatted(name, sceneScissor));
                        ctx.state().remove(SCENE);
                    })
                    .closeScreen();
        });
    }

    /**
     * Content that reads the framebuffer back mid-frame, as scene effects sample colour and depth, must read the
     * same values with batching on. Reads through {@link GlStateManager} and {@link RenderTarget} copies are
     * barriers everywhere; a raw GL read is only safe inside a scene, where nothing records, so for plain UI code
     * it is measured and logged rather than required.
     */
    private static void readBack(ScenarioBuilder s, String name, Function<TestContext, ModularUI> factory,
                                 boolean rawMustMatch) {
        s.group(name, g -> {
            g.openModularUI(name, factory)
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .step("opaque backdrop", UIBatchingEquivalenceScenario::opaqueBackdrop)
                    .waitUntil("the content is ready", ctx -> {
                        Scene scene = ctx.state().containsKey(SCENE) ? ctx.get(SCENE) : null;
                        return scene == null || scene.getRenderer() != null && !scene.getRenderer().isCompiling();
                    })
                    .frames(30)
                    .step(name + ": immediate", ctx -> {
                        freezeClock();
                        UIDrawBatcher.setOverride(false);
                        lastReadBack = null;
                    })
                    .frames(SETTLE_FRAMES)
                    .step(name + ": keep the immediate read-back", ctx -> ctx.put(name + "_off", lastReadBack))
                    .step(name + ": batched", ctx -> {
                        UIDrawBatcher.setOverride(true);
                        lastReadBack = null;
                    })
                    .frames(SETTLE_FRAMES)
                    .step(name + ": batched read-back equals immediate", ctx -> {
                        try {
                            ReadBack off = ctx.get(name + "_off"), on = lastReadBack;
                            ctx.require(name + ": both modes read the framebuffer back", off != null && on != null);
                            ctx.check(name + ": the read covers what was drawn just before it", off.covered() > 0,
                                    "> 0", off.covered());
                            int stateColor = differing(off.stateColor(), on.stateColor());
                            int stateDepth = differing(off.stateDepth(), on.stateDepth());
                            int copiedDepth = differing(off.copiedDepth(), on.copiedDepth());
                            int rawColor = differing(off.rawColor(), on.rawColor());
                            int rawDepth = differing(off.rawDepth(), on.rawDepth());
                            int flushedColor = differing(off.flushedColor(), on.flushedColor());
                            ctx.log(("%s: differing samples of %d - GlStateManager colour %d, depth %d; depth copied "
                                    + "through RenderTarget %d; raw GL colour %d, depth %d; raw GL colour after "
                                    + "UIBatching.flush %d").formatted(name, off.rawColor().length, stateColor,
                                    stateDepth, copiedDepth, rawColor, rawDepth, flushedColor));
                            ctx.check(name + ": raw GL colour read after UIBatching.flush", flushedColor == 0, 0,
                                    flushedColor);
                            ctx.check(name + ": colour read through GlStateManager", stateColor == 0, 0, stateColor);
                            ctx.check(name + ": depth read through GlStateManager", stateDepth == 0, 0, stateDepth);
                            ctx.check(name + ": depth copied through RenderTarget", copiedDepth == 0, 0, copiedDepth);
                            if (rawMustMatch) {
                                ctx.check(name + ": colour read with raw GL", rawColor == 0, 0, rawColor);
                                ctx.check(name + ": depth read with raw GL", rawDepth == 0, 0, rawDepth);
                            }
                        } finally {
                            ctx.state().remove(name + "_off");
                            UIDrawBatcher.setOverride(null);
                            thawClock();
                        }
                    });
            compare(g, name);
            g.step("release", ctx -> ctx.state().remove(SCENE)).closeScreen();
        });
    }

    /** The world behind a translucent UI keeps moving; an opaque root keeps it out of the captures. */
    static void opaqueBackdrop(TestContext ctx) {
        opaqueBackdrop(ctx.requireUI());
    }

    static void opaqueBackdrop(ModularUI ui) {
        var root = ui.ui.rootElement;
        if (root.getStyle().backgroundTexture() == IGuiTexture.EMPTY) {
            root.style(style -> style.backgroundTexture(new ColorRectTexture(OPAQUE)));
        }
    }

    private record Counts(double draws, double commands, double batches) {
        static Counts of(UIRenderProfiler.Result result) {
            return new Counts(UIRenderProfiler.Result.stats(result.drawCalls()).mean(),
                    UIRenderProfiler.Result.stats(result.batchedCommands()).mean(),
                    UIRenderProfiler.Result.stats(result.batches()).mean());
        }
    }

    static void compare(ScenarioBuilder g, String name) {
        String off1 = name + "_off1", off2 = name + "_off2", on1 = name + "_on1";
        g.step(name + ": immediate", ctx -> {
                    freezeClock();
                    UIDrawBatcher.setOverride(false);
                    UIRenderProfiler.start(false);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": capture immediate", ctx -> {
                    ctx.put(name + "_off_counts", Counts.of(UIRenderProfiler.stop()));
                    ctx.put(off1, grab());
                })
                .step(name + ": batched", ctx -> {
                    UIDrawBatcher.setOverride(true);
                    UIRenderProfiler.start(false);
                })
                .frames(SETTLE_FRAMES)
                .step(name + ": capture batched", ctx -> {
                    ctx.put(name + "_on_counts", Counts.of(UIRenderProfiler.stop()));
                    ctx.put(on1, grab());
                })
                .step(name + ": immediate again", ctx -> UIDrawBatcher.setOverride(false))
                .frames(SETTLE_FRAMES)
                .step(name + ": capture immediate again", ctx -> ctx.put(off2, grab()))
                .step(name + ": batched again", ctx -> UIDrawBatcher.setOverride(true))
                .frames(SETTLE_FRAMES)
                .step(name + ": batched frames equal immediate frames", ctx -> {
                    int[] a1 = ctx.get(off1), b1 = ctx.get(on1), a2 = ctx.get(off2), b2 = grab();
                    try {
                        expectSame(ctx, name + "_still", a1, a2);
                        expectSame(ctx, name + "_first", a1, b1);
                        expectSame(ctx, name + "_second", a2, b2);
                        Counts off = ctx.get(name + "_off_counts"), on = ctx.get(name + "_on_counts");
                        ctx.log("%s: draw calls %.1f immediate -> %.1f batched (%.1f draws recorded into %.1f batches)"
                                .formatted(name, off.draws(), on.draws(), on.commands(), on.batches()));
                        ctx.check(name + ": the batched frames recorded draws", on.commands() > 0);
                    } finally {
                        ctx.state().remove(off1);
                        ctx.state().remove(on1);
                        ctx.state().remove(off2);
                        ctx.state().remove(name + "_off_counts");
                        ctx.state().remove(name + "_on_counts");
                        UIDrawBatcher.setOverride(null);
                        thawClock();
                    }
                });
    }

    private static int width;
    private static int height;

    static int[] grab() {
        var image = FrameCapture.grab();
        try {
            width = image.getWidth();
            height = image.getHeight();
            return image.getPixelsRGBA();
        } finally {
            FrameCapture.closeQuietly(image);
        }
    }

    private static void expectSame(TestContext ctx, String label, int[] expected, int[] actual) {
        expectSame(ctx, ctx.scenarioName(), label, expected, actual, 0);
    }

    static void expectSame(TestContext ctx, String scenario, String label, int[] expected, int[] actual) {
        expectSame(ctx, scenario, label, expected, actual, 0);
    }

    /**
     * Checks no channel of two frames differs by more than {@code tolerance}, and writes both plus a diff, under
     * {@code scenario}, when one does.
     */
    static void expectSame(TestContext ctx, String scenario, String label, int[] expected, int[] actual,
                           int tolerance) {
        ctx.require(label + ": frames have the same size", expected.length == actual.length);
        int changed = 0, beyond = 0, maxDelta = 0;
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] == actual[i]) continue;
            changed++;
            int delta = 0;
            for (int shift = 0; shift < 32; shift += 8) {
                delta = Math.max(delta, Math.abs(((expected[i] >>> shift) & 0xFF) - ((actual[i] >>> shift) & 0xFF)));
            }
            maxDelta = Math.max(maxDelta, delta);
            if (delta > tolerance) beyond++;
            int x = i % width, y = i / width;
            x0 = Math.min(x0, x);
            y0 = Math.min(y0, y);
            x1 = Math.max(x1, x);
            y1 = Math.max(y1, y);
        }
        if (changed > 0) {
            ctx.log("%s: %d pixels differ, max channel delta %d, within x=[%d,%d] y=[%d,%d]"
                    .formatted(label, changed, maxDelta, x0, x1, y0, y1));
        }
        if (beyond > 0) {
            var dir = ctx.outDir().resolve("screenshots").resolve(scenario);
            write(dir.resolve(label + "_expected.png"), expected, null);
            write(dir.resolve(label + "_actual.png"), actual, null);
            write(dir.resolve(label + "_diff.png"), expected, actual);
            ctx.attach(label + "_diff", dir.resolve(label + "_diff.png").toString());
        }
        ctx.check(label + (tolerance == 0 ? ": identical pixels" : ": pixels within " + tolerance), beyond == 0, 0,
                beyond);
    }

    private static void write(Path path, int[] pixels, int[] other) {
        var image = new NativeImage(width, height, false);
        try {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int i = y * width + x;
                    int p = pixels[i];
                    if (other != null) {
                        // dim the frame and paint the differing pixels red
                        p = other[i] != p ? 0xFF0000FF : 0xFF000000 | (((p >> 2) & 0x3F3F3F));
                    }
                    image.setPixelRGBA(x, y, p);
                }
            }
            FrameCapture.write(image, path);
        } catch (IOException e) {
            throw new IllegalStateException("could not write " + path, e);
        } finally {
            image.close();
        }
    }

    // region scenes

    private static final List<ItemStack> STATIC_ITEMS = List.of(
            new ItemStack(Items.STONE), new ItemStack(Items.GRANITE), new ItemStack(Items.OAK_PLANKS),
            new ItemStack(Items.OAK_LOG), new ItemStack(Items.BRICKS), new ItemStack(Items.BOOKSHELF),
            new ItemStack(Items.GLASS), new ItemStack(Items.OAK_LEAVES), new ItemStack(Items.GRASS_BLOCK),
            new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.FURNACE), new ItemStack(Items.CHEST),
            new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.IRON_INGOT, 12), new ItemStack(Items.GOLD_INGOT),
            new ItemStack(Items.EMERALD), new ItemStack(Items.STICK, 3), new ItemStack(Items.APPLE),
            new ItemStack(Items.BREAD), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.DIAMOND_PICKAXE),
            new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 32), new ItemStack(Items.BOOK),
            new ItemStack(Items.REDSTONE), new ItemStack(Items.COAL, 7), new ItemStack(Items.OAK_DOOR),
            new ItemStack(Items.TORCH), new ItemStack(Items.RED_WOOL), new ItemStack(Items.WHITE_STAINED_GLASS),
            new ItemStack(Items.ICE), new ItemStack(Items.SLIME_BLOCK), new ItemStack(Items.SHIELD),
            new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.TNT), new ItemStack(Items.ANVIL));

    private static ModularUI itemScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(2).gapAll(2));
        for (int i = 0; i < 96; i++) {
            var stack = STATIC_ITEMS.get(i % STATIC_ITEMS.size()).copy();
            if (i % 7 == 3 && stack.isDamageableItem()) stack.setDamageValue(stack.getMaxDamage() / 3);
            var cell = new UIElement();
            IGuiTexture background = i % 2 == 0 ? Sprites.BORDER : SDFRectTexture.of(0xFF3C3F41);
            cell.layout(layout -> layout.width(56).height(30).paddingAll(2));
            cell.style(style -> style.backgroundTexture(background));
            var icon = new UIElement();
            icon.layout(layout -> layout.width(16).height(16));
            icon.style(style -> style.backgroundTexture(new ItemStackTexture(stack)));
            cell.addChildren(icon, new Label().setText(stack.getHoverName().getString()));
            root.addChild(cell);
        }
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private static UIElement card(int index) {
        var card = new UIElement();
        card.layout(layout -> layout.width(110).paddingAll(4).gapAll(2));
        card.style(style -> style.backgroundTexture(index % 2 == 0
                ? new SDFRectTexture().setColor(0xE0404650).setRadius(5).setStroke(1).setBorderColor(0xFF8090A0)
                : Sprites.BORDER));
        card.addChildren(
                new Label().setText("Card " + index),
                new Button().setText("Press " + index),
                new Toggle().setText("toggle"),
                new ProgressBar().setProgress((index % 5) / 5f));
        return card;
    }

    static ModularUI transformScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(20).gapAll(6));
        float[] rotations = {0, 15, 45, 90, -30, 180, 7.5f, -60};
        float[] scales = {1, 0.75f, 1.25f, 0.5f, 1.5f};
        for (int i = 0; i < 40; i++) {
            var card = card(i);
            float rotation = rotations[i % rotations.length], scale = scales[i % scales.length];
            card.style(style -> style.transform2D(new Transform2D().rotation(rotation).scale(scale)));
            // every fourth card pulls itself over its neighbour so rotated draws overlap
            if (i % 4 == 1) card.layout(layout -> layout.marginLeft(-40));
            root.addChild(card);
        }
        return UIRenderBenchScenario.themed(ctx, root);
    }

    static ModularUI layerScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(10).gapAll(10));

        // translucent groups go through an off-screen layer
        for (int i = 0; i < 6; i++) {
            var group = new UIElement();
            group.layout(layout -> layout.width(150).paddingAll(4).gapAll(3));
            float opacity = 0.3f + 0.1f * i;
            group.style(style -> style.opacity(opacity).backgroundTexture(SDFRectTexture.of(0xFF506070)));
            group.addChildren(card(i), card(i + 1));
            root.addChild(group);
        }

        // nested clipping: some children fit their clip, others are cut by it
        for (int i = 0; i < 6; i++) {
            var outer = new UIElement();
            outer.layout(layout -> layout.width(120).height(90).paddingAll(4));
            outer.style(style -> style.overflowVisible(false).backgroundTexture(Sprites.BORDER));
            var inner = new UIElement();
            int shift = i * 12;
            inner.layout(layout -> layout.width(140).height(120).marginLeft(-shift / 2f).marginTop(-shift / 3f).paddingAll(3));
            inner.style(style -> style.overflowVisible(false).backgroundTexture(SDFRectTexture.of(0xFF2F3F4F)));
            inner.addChildren(card(i + 10), new Label().setText("clipped text that runs well past the edge " + i));
            outer.addChild(inner);
            root.addChild(outer);
        }

        // absolutely placed, overlapping, z-ordered
        var stack = new UIElement();
        stack.layout(layout -> layout.width(300).height(200));
        stack.style(style -> style.backgroundTexture(SDFRectTexture.of(0xFF202830)));
        int[] zIndices = {0, 2, 1, -1, 3};
        for (int i = 0; i < zIndices.length; i++) {
            var card = card(i + 20);
            int z = zIndices[i], offset = i * 30;
            card.layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(offset).top(offset / 2f));
            card.style(style -> style.zIndex(z));
            stack.addChild(card);
        }
        root.addChild(stack);

        // tinted subtrees change the shader colour mid-frame
        for (int i = 0; i < 4; i++) {
            var tinted = card(i + 30);
            int color = new int[]{0xFFFF8080, 0xFF80FF80, 0x808080FF, 0xFFFFFFFF}[i];
            tinted.style(style -> style.color(color));
            root.addChild(tinted);
        }

        var colors = new ColorSelector();
        colors.layout(layout -> layout.width(200).height(160));
        colors.setColor(0xFF3A7BD5);
        root.addChild(colors);
        root.addChild(new TextField().setText("a text field"));
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private record SdfSpec(int color, int border, float stroke, Vector4f radius, float width, float height,
                           float rotation) {
    }

    private static List<SdfSpec> sdfSpecs() {
        var specs = new ArrayList<SdfSpec>();
        int[] colors = {0xFFE06C75, 0x80FFFFFF, 0xFF61AFEF, 0x40000000, 0xFF98C379, 0xC0C678DD};
        float[] strokes = {0, 0.5f, 1, 2.5f};
        Vector4f[] radii = {new Vector4f(0), new Vector4f(3), new Vector4f(8), new Vector4f(40),
                new Vector4f(0, 6, 0, 6), new Vector4f(2, 4, 8, 16)};
        float[] rotations = {0, 0, 0, 30, 0, -45};
        for (int i = 0; i < 72; i++) {
            specs.add(new SdfSpec(colors[i % colors.length], 0xFF000000 | (i * 0x1F3D5B),
                    strokes[i % strokes.length], radii[(i / 2) % radii.length],
                    18 + (i % 5) * 7.25f, 10 + (i % 4) * 5.5f, rotations[(i / 3) % rotations.length]));
        }
        return specs;
    }

    private static ModularUI sdfScene(TestContext ctx, boolean legacy) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(6.5f));
        var specs = sdfSpecs();
        var elements = new ArrayList<UIElement>();
        for (int i = 0; i < specs.size(); i++) {
            var spec = specs.get(i);
            var element = new UIElement();
            // no gap: neighbours touch, so the anti-aliased edges of adjacent rects meet
            float margin = i % 3 == 0 ? 0 : 1.5f;
            element.layout(layout -> layout.width(spec.width()).height(spec.height()).marginAll(margin));
            if (spec.rotation() != 0) {
                element.style(style -> style.transform2D(new Transform2D().rotation(spec.rotation())));
            }
            element.addChild(new Label().setText(Integer.toString(i)));
            elements.add(element);
            root.addChild(element);
        }
        ctx.put("sdf_elements", elements);
        ctx.put("sdf_specs", specs);
        useSdf(ctx, legacy);
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private static void useSdf(TestContext ctx, boolean legacy) {
        List<UIElement> elements = ctx.get("sdf_elements");
        List<SdfSpec> specs = ctx.get("sdf_specs");
        for (int i = 0; i < elements.size(); i++) {
            var spec = specs.get(i);
            IGuiTexture texture = legacy
                    ? new LegacySdfRectTexture(spec.color(), spec.border(), spec.stroke(), new Vector4f(spec.radius()))
                    : new SDFRectTexture().setColor(spec.color()).setBorderColor(spec.border())
                    .setStroke(spec.stroke()).setRadius(new Vector4f(spec.radius()));
            elements.get(i).style(style -> style.backgroundTexture(texture));
        }
    }

    private static final ResourceLocation DYNAMIC = LDLib2.id("uitest/batching_dynamic");
    private static final ResourceLocation SWAPPED = LDLib2.id("uitest/batching_swapped");
    private static DynamicTexture dynamic;

    /**
     * Textures written the way another mod might write them: render types of its own, marked or not and with bounds
     * of their own that may not write anything, vanilla blit, a shader colour set around a fill, a texture
     * re-uploaded between two draws that sample it, a texture name pointed elsewhere and released between draws,
     * and raw GL fenced off with {@link UIBatching#drawImmediately}. Labels and some overlap between neighbours
     * interleave them with LDLib's own batched draws.
     */
    private static ModularUI thirdPartyScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(6).gapAll(4));
        var tiled = SpriteTexture.of(MCSprites.MC).setSprite(0, 48, 16, 16).setBorder(2)
                .setWrapMode(SpriteTexture.WrapMode.REPEAT);
        for (int i = 0; i < 60; i++) {
            int color = 0xFF000000 | (i * 0x3C6EF3 & 0xFFFFFF);
            IGuiTexture texture = switch (i % 12) {
                case 0 -> quad(ThirdPartyRenderTypes.UNMARKED, color);
                case 1 -> quad(ThirdPartyRenderTypes.MARKED, color);
                case 2 -> quad(ThirdPartyRenderTypes.UNBOUNDED, color & 0xA0FFFFFF);
                case 3 -> quad(ThirdPartyRenderTypes.PADDED, color);
                case 4 -> (graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
                    graphics.blit(MCSprites.MC, (int) x, (int) y, 0, 0, (int) width, (int) height, 128, 128);
                    graphics.drawString(Minecraft.getInstance().font, "blit", (int) x + 2, (int) y + 2, 0xFFFFFF00);
                };
                case 5 -> (graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
                    graphics.flush();
                    RenderSystem.setShaderColor(1f, 0.6f, 0.3f, 1f);
                    graphics.fill((int) x, (int) y, (int) (x + width), (int) (y + height), 0xFFFFFFFF);
                    graphics.flush();
                    RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                };
                case 6 -> uploaded(color);
                case 7 -> LegacySpriteTexture.of(tiled);
                case 8 -> (graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
                    graphics.flush();
                    int middle = (int) (x + width / 2);
                    UIBatching.drawImmediately(() -> {
                        GL11.glColorMask(true, false, false, true);
                        UIBatching.drawImmediately(() -> {
                            graphics.fill((int) x, (int) y, middle, (int) (y + height), 0xFFFFFFFF);
                            graphics.flush();
                        });
                        graphics.fill(middle, (int) y, (int) (x + width), (int) (y + height), 0xFFFFFFFF);
                        graphics.flush();
                        GL11.glColorMask(true, true, true, true);
                    });
                };
                case 9 -> quad(ThirdPartyRenderTypes.LAZY, color);
                case 10 -> swapped(color);
                default -> tiled.copy().setColor(color);
            };
            var element = new UIElement();
            element.layout(layout -> layout.width(70).height(34));
            if (i % 5 == 4) element.layout(layout -> layout.marginLeft(-18));
            element.style(style -> style.backgroundTexture(texture));
            element.addChild(new Label().setText("tp " + i));
            root.addChild(element);
        }
        return UIRenderBenchScenario.themed(ctx, root);
    }

    /**
     * Text drawn with Minecraft's font, which NeoForge gives render types of its own, between fills that cover it
     * and are covered by it, in every display mode, styled and on a second glyph page, next to LDLib's own labels.
     */
    private static ModularUI vanillaTextScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(6).gapAll(4));
        var font = Minecraft.getInstance().font;
        for (int i = 0; i < 60; i++) {
            int color = 0xFF000000 | (i * 0x3C6EF3 & 0xFFFFFF);
            int index = i;
            IGuiTexture texture = (graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
                int left = (int) x, top = (int) y, right = (int) (x + width), bottom = (int) (y + height);
                graphics.fill(left, top, right, bottom, 0xC0101010);
                graphics.fill(left + 1, bottom - 6, left + 1 + (index * 7) % (right - left - 2), bottom - 1, color);
                switch (index % 4) {
                    case 0 -> graphics.drawString(font, "HP " + index, left + 2, top + 2, 0xFFFFFFFF);
                    case 1 -> graphics.drawString(font, Component.literal("生命 " + index)
                            .withStyle(ChatFormatting.BOLD), left + 2, top + 2, color, false);
                    case 2 -> {
                        font.drawInBatch("see " + index, left + 2, top + 2, 0xFFFFFF00, true,
                                graphics.pose().last().pose(), graphics.bufferSource(), Font.DisplayMode.SEE_THROUGH,
                                0, LightTexture.FULL_BRIGHT);
                        graphics.flush();
                    }
                    default -> {
                        font.drawInBatch(Component.literal("off " + index).withStyle(ChatFormatting.ITALIC),
                                left + 2, top + 2, 0xFF80FFFF, false, graphics.pose().last().pose(),
                                graphics.bufferSource(), Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
                        graphics.flush();
                    }
                }
                graphics.fill(left + 12, top + 4, left + 22, top + 14, 0x80FF4040);
                graphics.drawString(font, String.valueOf(index % 10), right - 8, bottom - 10, 0xFFFFFFFF);
            };
            var element = new UIElement();
            element.layout(layout -> layout.width(70).height(34));
            if (i % 5 == 4) element.layout(layout -> layout.marginLeft(-18));
            element.style(style -> style.backgroundTexture(texture));
            element.addChild(new Label().setText("sdf " + i));
            root.addChild(element);
        }
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private static IGuiTexture quad(RenderType type, int color) {
        return (graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
            var pose = graphics.pose().last().pose();
            var buffer = graphics.bufferSource().getBuffer(type);
            buffer.addVertex(pose, x, y + height, 0).setColor(color);
            buffer.addVertex(pose, x + width, y + height, 0).setColor(color);
            buffer.addVertex(pose, x + width, y, 0).setColor(color);
            buffer.addVertex(pose, x, y, 0).setColor(color);
        };
    }

    /**
     * Fills a shared texture with {@code color} and draws it into the left half, then refills it with the inverse
     * and draws the right half, so the second upload must wait for the first draw.
     */
    private static IGuiTexture uploaded(int color) {
        return (graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
            if (dynamic == null) {
                dynamic = new DynamicTexture(4, 4, false);
                Minecraft.getInstance().getTextureManager().register(DYNAMIC, dynamic);
            }
            float half = width / 2;
            uploadAndDraw(graphics, color, x, y, half, height);
            uploadAndDraw(graphics, ~color | 0xFF000000, x + half, y, half, height);
        };
    }

    private static void uploadAndDraw(GuiGraphics graphics, int color, float x, float y, float width, float height) {
        dynamic.getPixels().fillRect(0, 0, 4, 4, abgr(color));
        dynamic.upload();
        drawTexture(graphics, DYNAMIC, x, y, width, height);
    }

    /**
     * Registers a texture under a shared name and draws the left half with it, registers another under the same name
     * and draws the right half, then releases the name.
     */
    private static IGuiTexture swapped(int color) {
        return (graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
            var first = solid(color);
            var second = solid(~color | 0xFF000000);
            var textures = Minecraft.getInstance().getTextureManager();
            float half = width / 2;
            textures.register(SWAPPED, first);
            drawTexture(graphics, SWAPPED, x, y, half, height);
            textures.register(SWAPPED, second);
            drawTexture(graphics, SWAPPED, x + half, y, half, height);
            textures.release(SWAPPED);
        };
    }

    private static DynamicTexture solid(int color) {
        var image = new NativeImage(4, 4, false);
        image.fillRect(0, 0, 4, 4, abgr(color));
        return new DynamicTexture(image);
    }

    private static int abgr(int argb) {
        return 0xFF000000 | (argb & 0xFF) << 16 | (argb & 0xFF00) | (argb >> 16 & 0xFF);
    }

    private static void drawTexture(GuiGraphics graphics, ResourceLocation texture, float x, float y, float width,
                                    float height) {
        var type = LDLibRenderTypes.guiTexture(texture);
        var pose = graphics.pose().last().pose();
        var buffer = graphics.bufferSource().getBuffer(type);
        buffer.addVertex(pose, x, y + height, 0).setUv(0, 1).setColor(-1);
        buffer.addVertex(pose, x + width, y + height, 0).setUv(1, 1).setColor(-1);
        buffer.addVertex(pose, x + width, y, 0).setUv(1, 0).setColor(-1);
        buffer.addVertex(pose, x, y, 0).setUv(0, 0).setColor(-1);
        graphics.bufferSource().endBatch(type);
    }

    private static final String SCENE = "equivalence_scene";
    private static final GlStateBackup SCISSOR_PROBE = new GlStateBackup();
    private static boolean recordedInScene;
    private static String sceneScissor = "scene not drawn";

    private static ModularUI worldScene(TestContext ctx, boolean fbo, boolean ortho, boolean cache) {
        var world = (TrackedDummyWorld) TestScene.createTestScene();
        placeSign(world, new BlockPos(0, 1, 1), false);
        placeSign(world, new BlockPos(2, 1, 1), true);
        placeSign(world, new BlockPos(1, 3, 0), false);
        var center = new Vector3f(1.5f, 1.5f, 0);

        var scene = new Scene();
        scene.layout(layout -> layout.width(360).height(230));
        if (fbo) {
            scene.createScene(world, true, Size.of(540, 345));
        } else {
            scene.createScene(world);
        }
        scene.setTickWorld(false)
                .setRenderedCore(world.getFilledBlocks().longStream().mapToObj(BlockPos::of).toList());
        if (cache) scene.useCacheBuffer();
        if (ortho) scene.useOrtho();
        scene.setCenter(center);
        scene.setCameraYawAndPitch(70, 25);
        scene.setAfterWorldRender(s -> foreignScenePass(center));
        ctx.put(SCENE, scene);
        return UIRenderBenchScenario.themed(ctx, sceneFrame(scene));
    }

    private static ModularUI gizmoScene(TestContext ctx) {
        var player = ctx.requirePlayer();
        var origin = player.getOnPos();
        var position = new Vector3f(origin.getX() + 0.5f, origin.getY() + 1.5f, origin.getZ() + 0.5f);
        var editor = new SceneEditor() {
            @Override
            protected void renderAfterWorld(MultiBufferSource bufferSource, float partialTicks) {
                super.renderAfterWorld(bufferSource, partialTicks);
                foreignScenePass(position);
            }
        };
        editor.layout(layout -> layout.width(360).height(230));
        editor.scene.createScene(player.level())
                .setTickWorld(false)
                .setRenderedCore(List.of(origin, origin.offset(1, 0, 0), origin.offset(-1, 0, 0),
                        origin.offset(0, 0, 1), origin.offset(0, 0, -1)));
        var target = new BlockModelObject();
        target.transform().position(position);
        editor.addSceneObject(target);
        editor.setTransformGizmoTarget(target.transform());
        editor.setTransformGizmoMode(TransformGizmo.Mode.ROTATE);
        editor.scene.setCameraYawAndPitch(35, 30);
        editor.scene.setZoom(5);
        editor.scene.setCenter(position);
        ctx.put(SCENE, editor.scene);
        return UIRenderBenchScenario.themed(ctx, sceneFrame(editor));
    }

    /**
     * 3D drawn by a UI element of its own, the way a mod might preview something without a scene: it sets a
     * perspective projection and then does what {@link #foreignScenePass} does.
     */
    private static ModularUI perspectiveScene(TestContext ctx) {
        var preview = new UIElement();
        preview.layout(layout -> layout.width(360).height(230));
        preview.style(style -> style.backgroundTexture((graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
            graphics.flush();
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f().setPerspective((float) Math.toRadians(60),
                    (float) Minecraft.getInstance().getWindow().getWidth() / Minecraft.getInstance().getWindow().getHeight(),
                    0.05f, 100f), VertexSorting.DISTANCE_TO_ORIGIN);
            var modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix();
            modelView.identity().translate(0, -0.5f, -4).rotateY(0.6f);
            RenderSystem.applyModelViewMatrix();
            try {
                foreignScenePass(new Vector3f(0, 0, 0));
            } finally {
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
            }
        }));
        return UIRenderBenchScenario.themed(ctx, sceneFrame(preview));
    }

    private static final int READ_SIZE = 64;
    private static TextureTarget depthCopy;
    private static ReadBack lastReadBack;

    /**
     * One read-back of a square of the framebuffer, made the ways scene effects make it. {@code covered} counts
     * the pixels the draws just before the read changed, so the read is known to look at fresh content.
     */
    private record ReadBack(int[] rawColor, float[] rawDepth, int[] flushedColor, int[] stateColor,
                            float[] stateDepth, float[] copiedDepth, int covered) {
    }

    private static ModularUI samplingScene(TestContext ctx, boolean ortho) {
        ensureDepthCopy();
        var world = (TrackedDummyWorld) TestScene.createTestScene();
        placeSign(world, new BlockPos(1, 1, 1), false);
        var center = new Vector3f(1.5f, 1.5f, 0);
        var scene = new Scene();
        scene.layout(layout -> layout.width(360).height(230));
        scene.createScene(world);
        scene.setTickWorld(false)
                .setRenderedCore(world.getFilledBlocks().longStream().mapToObj(BlockPos::of).toList());
        if (ortho) scene.useOrtho();
        scene.setCenter(center);
        scene.setCameraYawAndPitch(70, 25);
        scene.setAfterWorldRender(s -> {
            int x = GlStateManager.Viewport.x() + GlStateManager.Viewport.width() / 2;
            int y = GlStateManager.Viewport.y() + GlStateManager.Viewport.height() / 2;
            int[] before = rawColor(x, y);
            sceneContent(center);
            lastReadBack = readBack(x, y, before);
        });
        ctx.put(SCENE, scene);
        return UIRenderBenchScenario.themed(ctx, sceneFrame(scene));
    }

    /** Plain UI code reading back what the cards under it drew, as a backdrop effect would. */
    private static ModularUI samplingUi(TestContext ctx) {
        ensureDepthCopy();
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(8).gapAll(4));
        for (int i = 0; i < 12; i++) root.addChild(card(i));
        var sampler = new UIElement();
        sampler.layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(60).top(30).width(40).height(40));
        sampler.style(style -> style.backgroundTexture((graphics, mouseX, mouseY, x, y, width, height, partialTicks) -> {
            var surface = UISurface.current();
            var at = graphics.pose().last().pose().transformPosition(x + width / 2, y + height / 2, 0, new Vector3f());
            int px = (int) (at.x * surface.guiScale());
            int py = surface.framebufferHeight() - (int) (at.y * surface.guiScale());
            lastReadBack = readBack(px, py, null);
        }));
        root.addChild(sampler);
        return UIRenderBenchScenario.themed(ctx, root);
    }

    /** Batchable draws inside the scene: a depth-writing GUI quad and a gizmo-style overlay, both facing +Z. */
    private static void sceneContent(Vector3f at) {
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var quad = buffers.getBuffer(RenderType.gui());
        float x = at.x, y = at.y, z = at.z + 0.8f;
        for (int side = 0; side < 2; side++) {
            float[][] corners = {{x - 0.5f, y - 0.5f}, {x + 0.5f, y - 0.5f}, {x + 0.5f, y + 0.5f}, {x - 0.5f, y + 0.5f}};
            for (int i = 0; i < 4; i++) {
                var c = corners[side == 0 ? i : 3 - i];
                quad.addVertex(c[0], c[1], z).setColor(0.2f, 0.8f, 0.3f, 1f);
            }
        }
        buffers.endBatch(RenderType.gui());
        var overlay = buffers.getBuffer(LDLibRenderTypes.positionColorNoDepth());
        float[][] tri = {{x - 0.3f, y - 0.2f}, {x + 0.3f, y - 0.2f}, {x, y + 0.35f}};
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 3; i++) {
                var c = tri[side == 0 ? i : 2 - i];
                overlay.addVertex(c[0], c[1], z + 0.1f).setColor(1f, 0.5f, 0f, 0.8f);
            }
        }
        buffers.endBatch(LDLibRenderTypes.positionColorNoDepth());
    }

    private static void ensureDepthCopy() {
        var target = UISurface.current().target();
        if (depthCopy != null && depthCopy.width == target.width && depthCopy.height == target.height) return;
        if (depthCopy != null) depthCopy.destroyBuffers();
        depthCopy = new TextureTarget(target.width, target.height, true, Minecraft.ON_OSX);
        target.bindWrite(true);
    }

    private static int[] rawColor(int centerX, int centerY) {
        int n = READ_SIZE * READ_SIZE;
        var buffer = MemoryUtil.memAlloc(n * 4);
        try {
            GL11.glReadPixels(centerX - READ_SIZE / 2, centerY - READ_SIZE / 2, READ_SIZE, READ_SIZE,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            int[] out = new int[n];
            buffer.asIntBuffer().get(out);
            return out;
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    /**
     * Reads the square around a window pixel: raw GL first, so it sees exactly what is in the framebuffer, then
     * through {@link GlStateManager}, then from a depth copy made the way {@link RenderTarget#copyDepthFrom} makes
     * it, which is how Photon hands scene depth to its particles.
     */
    private static ReadBack readBack(int centerX, int centerY, int[] before) {
        int x = centerX - READ_SIZE / 2, y = centerY - READ_SIZE / 2, n = READ_SIZE * READ_SIZE;
        var target = UISurface.current().target();
        var buffer = MemoryUtil.memAlloc(n * 4);
        try {
            int[] rawColor = rawColor(centerX, centerY);
            GL11.glReadPixels(x, y, READ_SIZE, READ_SIZE, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, buffer);
            float[] rawDepth = floats(buffer, n);
            UIBatching.flush();
            int[] flushedColor = rawColor(centerX, centerY);
            GlStateManager._readPixels(x, y, READ_SIZE, READ_SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            int[] stateColor = new int[n];
            buffer.asIntBuffer().get(stateColor);
            GlStateManager._readPixels(x, y, READ_SIZE, READ_SIZE, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, buffer);
            float[] stateDepth = floats(buffer, n);
            float[] copiedDepth = new float[0];
            if (depthCopy != null && depthCopy.width == target.width && depthCopy.height == target.height) {
                depthCopy.copyDepthFrom(target);
                GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, depthCopy.frameBufferId);
                GlStateManager._readPixels(x, y, READ_SIZE, READ_SIZE, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, buffer);
                copiedDepth = floats(buffer, n);
                target.bindWrite(false);
            }
            int covered = before != null ? differing(before, stateColor) : varied(stateColor);
            return new ReadBack(rawColor, rawDepth, flushedColor, stateColor, stateDepth, copiedDepth, covered);
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    private static float[] floats(ByteBuffer buffer, int n) {
        float[] out = new float[n];
        buffer.asFloatBuffer().get(out);
        return out;
    }

    /** Pixels unlike the first one: a read of drawn UI is not one flat colour. */
    private static int varied(int[] pixels) {
        int count = 0;
        for (int p : pixels) if (p != pixels[0]) count++;
        return count;
    }

    private static int differing(int[] a, int[] b) {
        if (a.length != b.length) return Math.max(a.length, b.length);
        int count = 0;
        for (int i = 0; i < a.length; i++) if (a[i] != b[i]) count++;
        return count;
    }

    private static int differing(float[] a, float[] b) {
        if (a.length != b.length) return Math.max(a.length, b.length);
        int count = 0;
        for (int i = 0; i < a.length; i++) if (Float.compare(a[i], b[i]) != 0) count++;
        return count;
    }

    /** UI around and on top of the scene, so batched draws come before, after and over it. */
    private static UIElement sceneFrame(UIElement scene) {
        var root = new UIElement();
        root.layout(layout -> layout.paddingAll(8).gapAll(4));
        root.addChild(card(0));
        var holder = new UIElement();
        holder.addChild(scene);
        // stacked down the left edge, over the scene but clear of its middle
        for (int i = 0; i < 3; i++) {
            var badge = card(i + 1);
            int offset = i * 8;
            badge.layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(4 + offset).top(4 + offset * 7));
            holder.addChild(badge);
        }
        root.addChild(holder);
        root.addChild(card(4));
        return root;
    }

    private static void placeSign(TrackedDummyWorld world, BlockPos pos, boolean glowing) {
        world.setBlockAndUpdate(pos, Blocks.OAK_SIGN.defaultBlockState());
        if (world.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            sign.setText(sign.getFrontText()
                    .setMessage(0, Component.literal("UI"))
                    .setMessage(1, Component.literal("batching"))
                    .setColor(glowing ? DyeColor.LIME : DyeColor.BLACK)
                    .setHasGlowingText(glowing), true);
        }
    }

    /**
     * Scene content of the kind Photon draws: an overlay through a batchable type, as the transform gizmo
     * draws, then a wireframe pass that sets the polygon mode with raw GL around an immediate draw.
     */
    private static void foreignScenePass(Vector3f at) {
        recordedInScene |= UIDrawBatcher.isRecording();
        GlStateManager._backupGlState(SCISSOR_PROBE);
        sceneScissor = "cached scissor " + SCISSOR_PROBE.scissorEnabled;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var overlay = buffers.getBuffer(LDLibRenderTypes.positionColorNoDepth());
        float x = at.x, y = at.y + 0.4f, z = at.z;
        // both windings, so culling keeps one of them whichever side the camera is on
        overlay.addVertex(x - 0.7f, y, z).setColor(1f, 0.5f, 0f, 0.8f);
        overlay.addVertex(x + 0.7f, y, z).setColor(1f, 0.5f, 0f, 0.8f);
        overlay.addVertex(x, y + 0.9f, z).setColor(1f, 0.5f, 0f, 0.8f);
        overlay.addVertex(x + 0.7f, y, z).setColor(1f, 0.5f, 0f, 0.8f);
        overlay.addVertex(x - 0.7f, y, z).setColor(1f, 0.5f, 0f, 0.8f);
        overlay.addVertex(x, y + 0.9f, z).setColor(1f, 0.5f, 0f, 0.8f);
        buffers.endBatch(LDLibRenderTypes.positionColorNoDepth());

        GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, GL11.GL_LINE);
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var wire = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            wire.addVertex(x - 0.5f, y - 1.2f, z + 0.6f).setColor(0f, 1f, 1f, 1f);
            wire.addVertex(x + 0.5f, y - 1.2f, z + 0.6f).setColor(0f, 1f, 1f, 1f);
            wire.addVertex(x, y - 0.4f, z + 0.6f).setColor(0f, 1f, 1f, 1f);
            BufferUploader.drawWithShader(wire.buildOrThrow());
        } finally {
            GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, GL11.GL_FILL);
        }
    }

    // endregion
}
