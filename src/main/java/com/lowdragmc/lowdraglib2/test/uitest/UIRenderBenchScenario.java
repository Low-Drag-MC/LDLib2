package com.lowdragmc.lowdraglib2.test.uitest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.editor.resource.FilePath;
import com.lowdragmc.lowdraglib2.editor.resource.UIResource;
import com.lowdragmc.lowdraglib2.gui.editor.view.UIEditorView;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.UISubtreeCulling;
import com.lowdragmc.lowdraglib2.gui.ui.UITemplate;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ProgressBar;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TreeList;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.Languages;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.batch.UIDrawBatcher;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.MCSprites;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeModel;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestAddNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestConstantNode;
import com.lowdragmc.lowdraglib2.test.noddegraphtoolkit.TestGraph;
import com.lowdragmc.lowdraglib2.uitest.RunConfig;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Frame-time benchmark for drawing complex UIs. Not a test: it only runs when selected by name
 * ({@code -PldTest=ui_render_bench}), and writes {@code bench/ui_render_bench.{json,txt}} into the run's
 * output directory.
 *
 * <p>Every scene is warmed up and then measured once per pipeline in the same process: draws issued
 * immediately ({@code immediate}, batching off), through the batcher ({@code batched}), and through the batcher
 * while every subtree is walked ({@code full_walk}, {@link UISubtreeCulling} off). Timing passes alternate
 * between them in several rounds so drift in clocks or background load hits all alike.
 * Each pipeline is then counted with the per-render-type breakdown on — the breakdown costs a map lookup
 * per draw, so it never shares a pass with the timing. Last, the UI's tick is timed with every subtree walked and
 * with subtrees in which nothing ticks skipped, again alternating.
 */
@LDLRegisterClient(name = UIRenderBenchScenario.NAME, group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIRenderBenchScenario implements UIScenario {
    static final String NAME = "ui_render_bench";
    private static final int WARMUP_FRAMES = Integer.getInteger("ldlib2.bench.warmup", 120);
    private static final int MEASURE_FRAMES = Integer.getInteger("ldlib2.bench.frames", 400);
    private static final int COUNT_FRAMES = 30;
    private static final int ROUNDS = Integer.getInteger("ldlib2.bench.rounds", 4);
    private static final int SETTLE_FRAMES = 20;
    private static final int TICK_SAMPLES = 500;
    private static final String[] PIPELINES = {"immediate", "batched", "full_walk"};

    private record Scene(String name, String description, Function<TestContext, ModularUI> factory,
                         Consumer<TestContext> setup, @Nullable Function<TestContext, float[]> hover) {
        Scene(String name, String description, Function<TestContext, ModularUI> factory,
              Consumer<TestContext> setup) {
            this(name, description, factory, setup, null);
        }

        Scene(String name, String description, Function<TestContext, ModularUI> factory) {
            this(name, description, factory, ctx -> {});
        }
    }

    private final Map<String, JsonObject> results = new LinkedHashMap<>();
    private final Map<String, List<UIRenderProfiler.Result>> timings = new LinkedHashMap<>();
    private final Map<String, String> plans = new LinkedHashMap<>();

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("bench")
                .defaultTimeoutMs(120_000)
                .scenarioTimeoutMs(30 * 60_000)
                .skipUnless(selectedByName(), "a benchmark, select it by name: -PldTest=" + NAME);
    }

    private static boolean selectedByName() {
        var selection = System.getProperty(RunConfig.PROP_RUN, "");
        return Arrays.stream(selection.split(",")).map(String::trim).anyMatch(NAME::equalsIgnoreCase);
    }

    private static List<Scene> scenes() {
        return List.of(
                new Scene("editor", "editor shell + UI editor view (example layout, element selected in inspector)",
                        UIRenderBenchScenario::editorScene, UIRenderBenchScenario::showDesign),
                new Scene("code", "full-screen code editor, ~400 lines of LSS", UIRenderBenchScenario::codeScene),
                new Scene("graph", "node graph, 10x10 nodes with wires, full detail",
                        UIRenderBenchScenario::graphScene),
                new Scene("widgets", "wrap grid of cards, each with label/button/toggle/field/progress/selector",
                        UIRenderBenchScenario::widgetScene),
                new Scene("list", "scroller with 300 icon/label/button rows", UIRenderBenchScenario::listScene),
                new Scene("tree", "side panel tree of 1800 expanded nodes (eye button, arrow, icon, clipped label), "
                        + "cursor over the rows", UIRenderBenchScenario::treeScene, ctx -> {},
                        UIRenderBenchScenario::treeHoverPoint),
                new Scene("items", "grid of 192 item stacks with labels", UIRenderBenchScenario::itemScene),
                new Scene("sprites", "grid of 240 nine-slice sprites, mostly tiled (repeat / mirrored), with labels",
                        ctx -> spriteScene(ctx, false)),
                new Scene("sprites_legacy", "the sprites scene with the tiled center drawn as before (uniform shader)",
                        ctx -> spriteScene(ctx, true)));
    }

    @Override
    public void define(ScenarioBuilder s) {
        var previousVsync = new boolean[1];
        var previousLimit = new int[1];
        s.step("uncap the frame rate", ctx -> {
            var options = ctx.mc().options;
            previousVsync[0] = options.enableVsync().get();
            previousLimit[0] = options.framerateLimit().get();
            options.enableVsync().set(false);
            options.framerateLimit().set(260);
            ctx.mc().getWindow().updateVsync(false);
        });
        for (var scene : scenes()) {
            s.group(scene.name(), g -> {
                g.openModularUI(scene.name(), scene.factory())
                        .awaitScreen(ModularUIScreen.class)
                        .awaitModularUI()
                        .frames(5)
                        .step("set up " + scene.name(), scene.setup());
                if (scene.hover() != null) {
                    g.hoverAt("into " + scene.name(), scene.hover());
                }
                g.frames(WARMUP_FRAMES);
                for (var pipeline : PIPELINES) {
                    usePipeline(g, pipeline).screenshot(scene.name() + "_" + pipeline);
                }
                for (int round = 0; round < ROUNDS; round++) {
                    for (int i = 0; i < PIPELINES.length; i++) {
                        var pipeline = PIPELINES[round % 2 == 0 ? i : PIPELINES.length - 1 - i];
                        usePipeline(g, pipeline)
                                .step("time " + scene.name() + " " + pipeline, ctx -> UIRenderProfiler.start(false))
                                .frames(Math.max(1, MEASURE_FRAMES / ROUNDS))
                                .step("collect timing", ctx -> timings
                                        .computeIfAbsent(scene.name() + "/" + pipeline, k -> new ArrayList<>())
                                        .add(UIRenderProfiler.stop()));
                    }
                }
                for (var pipeline : PIPELINES) {
                    usePipeline(g, pipeline)
                            .step("count " + scene.name() + " " + pipeline, ctx -> {
                                UIRenderProfiler.start(true);
                                if (pipeline.equals("batched")) {
                                    UIDrawBatcher.capturePlan(plan -> plans.put(scene.name(), plan));
                                }
                            })
                            .frames(COUNT_FRAMES)
                            .step("collect counts", ctx -> {
                                var counts = UIRenderProfiler.stop();
                                record(scene, pipeline, "timing", merge(timings.get(scene.name() + "/" + pipeline)));
                                record(scene, pipeline, "counts", counts);
                            });
                }
                g.step("time ticks " + scene.name(), ctx -> recordTicks(scene, ctx.requireUI()));
                g.step("default pipeline", ctx -> {
                    UIDrawBatcher.setOverride(null);
                    UISubtreeCulling.setOverride(null);
                }).closeScreen();
            });
        }
        s.step("write results", this::writeResults)
                .teardown("restore the frame rate", ctx -> {
                    UIDrawBatcher.setOverride(null);
                    UISubtreeCulling.setOverride(null);
                    var options = ctx.mc().options;
                    options.enableVsync().set(previousVsync[0]);
                    options.framerateLimit().set(previousLimit[0]);
                    ctx.mc().getWindow().updateVsync(previousVsync[0]);
                });
    }

    private static ScenarioBuilder usePipeline(ScenarioBuilder g, String pipeline) {
        return g.step("pipeline " + pipeline, ctx -> {
                    UIDrawBatcher.setOverride(!pipeline.equals("immediate"));
                    UISubtreeCulling.setOverride(pipeline.equals("full_walk") ? UISubtreeCulling.Mode.OFF : null);
                })
                .frames(SETTLE_FRAMES);
    }

    private static UIRenderProfiler.Result merge(List<UIRenderProfiler.Result> parts) {
        var first = parts.get(0);
        return new UIRenderProfiler.Result(
                concat(parts, UIRenderProfiler.Result::cpuNanos), concat(parts, UIRenderProfiler.Result::gpuNanos),
                concat(parts, UIRenderProfiler.Result::framePeriods), concat(parts, UIRenderProfiler.Result::drawCalls),
                concat(parts, UIRenderProfiler.Result::shaderApplies), concat(parts, UIRenderProfiler.Result::bufferUploads),
                concat(parts, UIRenderProfiler.Result::renderTypeDraws), concat(parts, UIRenderProfiler.Result::immediateDraws),
                concat(parts, UIRenderProfiler.Result::barrierFlushes), concat(parts, UIRenderProfiler.Result::batchFlushes),
                concat(parts, UIRenderProfiler.Result::batchedCommands), concat(parts, UIRenderProfiler.Result::batches),
                first.renderTypeCounts(), first.immediateCounts());
    }

    private static long[] concat(List<UIRenderProfiler.Result> parts, Function<UIRenderProfiler.Result, long[]> field) {
        return parts.stream().map(field).flatMapToLong(Arrays::stream).toArray();
    }

    private JsonObject sceneJson(Scene scene) {
        return results.computeIfAbsent(scene.name(), name -> {
            var o = new JsonObject();
            o.addProperty("description", scene.description());
            return o;
        });
    }

    /** Times {@link ModularUI#tick()} with every subtree walked and with idle ones skipped, after a warm-up round. */
    private void recordTicks(Scene scene, ModularUI mui) {
        var modes = new UISubtreeCulling.Mode[]{UISubtreeCulling.Mode.OFF, UISubtreeCulling.Mode.ON};
        var samples = new long[modes.length][ROUNDS * TICK_SAMPLES];
        try {
            for (int round = -1; round < ROUNDS; round++) {
                for (int i = 0; i < modes.length; i++) {
                    var mode = round % 2 == 0 ? i : modes.length - 1 - i;
                    UISubtreeCulling.setOverride(modes[mode]);
                    for (int n = 0; n < TICK_SAMPLES; n++) {
                        var start = Util.getNanos();
                        mui.tick();
                        var elapsed = Util.getNanos() - start;
                        if (round >= 0) samples[mode][round * TICK_SAMPLES + n] = elapsed;
                    }
                }
            }
        } finally {
            UISubtreeCulling.setOverride(null);
        }
        var o = new JsonObject();
        o.add("walkUs", statsUs(samples[0]));
        o.add("skipUs", statsUs(samples[1]));
        sceneJson(scene).add("tick", o);
    }

    private void record(Scene scene, String pipeline, String pass, UIRenderProfiler.Result result) {
        var sceneJson = sceneJson(scene);
        var json = sceneJson.has(pipeline) ? sceneJson.getAsJsonObject(pipeline) : new JsonObject();
        sceneJson.add(pipeline, json);
        var o = new JsonObject();
        o.addProperty("frames", result.frames());
        o.add("cpuMs", statsMs(result.cpuNanos()));
        o.add("gpuMs", statsMs(result.gpuNanos()));
        o.add("frameMs", statsMs(result.framePeriods()));
        o.add("drawCalls", statsCount(result.drawCalls()));
        o.add("shaderApplies", statsCount(result.shaderApplies()));
        o.add("bufferUploads", statsCount(result.bufferUploads()));
        o.add("renderTypeDraws", statsCount(result.renderTypeDraws()));
        o.add("immediateDraws", statsCount(result.immediateDraws()));
        o.add("barrierFlushes", statsCount(result.barrierFlushes()));
        o.add("batchFlushes", statsCount(result.batchFlushes()));
        o.add("batchedCommands", statsCount(result.batchedCommands()));
        o.add("batches", statsCount(result.batches()));
        if (pass.equals("counts")) {
            o.add("renderTypes", toArray(result.topBreakdown(result.renderTypeCounts(), 20)));
            o.add("immediateShaders", toArray(result.topBreakdown(result.immediateCounts(), 20)));
        }
        json.add(pass, o);
    }

    private static JsonArray toArray(List<String> lines) {
        var array = new JsonArray();
        lines.forEach(array::add);
        return array;
    }

    private static JsonObject statsMs(long[] nanos) {
        var stats = UIRenderProfiler.Result.stats(nanos);
        var o = new JsonObject();
        o.addProperty("mean", round(stats.mean() / 1e6));
        o.addProperty("p50", round(stats.p50() / 1e6));
        o.addProperty("p95", round(stats.p95() / 1e6));
        o.addProperty("samples", nanos.length);
        return o;
    }

    private static JsonObject statsUs(long[] nanos) {
        var stats = UIRenderProfiler.Result.stats(nanos);
        var o = new JsonObject();
        o.addProperty("mean", round(stats.mean() / 1e3));
        o.addProperty("p50", round(stats.p50() / 1e3));
        o.addProperty("p95", round(stats.p95() / 1e3));
        o.addProperty("samples", nanos.length);
        return o;
    }

    private static JsonObject statsCount(long[] values) {
        var stats = UIRenderProfiler.Result.stats(values);
        var o = new JsonObject();
        o.addProperty("mean", round(stats.mean()));
        o.addProperty("max", stats.max());
        return o;
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    private void writeResults(TestContext ctx) {
        var root = new JsonObject();
        root.addProperty("format", 2);
        root.addProperty("rounds", ROUNDS);
        root.addProperty("window", ctx.mc().getWindow().getWidth() + "x" + ctx.mc().getWindow().getHeight());
        root.addProperty("guiScale", ctx.mc().getWindow().getGuiScale());
        root.addProperty("warmupFrames", WARMUP_FRAMES);
        root.addProperty("measureFrames", MEASURE_FRAMES);
        var scenes = new JsonObject();
        results.forEach(scenes::add);
        root.add("scenes", scenes);

        var text = new StringBuilder();
        text.append("window=%s guiScale=%s rounds=%d\n".formatted(
                root.get("window").getAsString(), root.get("guiScale").getAsString(), ROUNDS));
        text.append("%-8s %-9s %9s %9s %9s %9s %9s %8s %8s %8s %8s\n".formatted("scene", "pipeline", "cpu_avg",
                "cpu_p95", "gpu_avg", "frame_avg", "fps", "draws", "applies", "uploads", "barrier"));
        results.forEach((name, scene) -> {
            for (var pipeline : PIPELINES) {
                var o = scene.getAsJsonObject(pipeline);
                var timing = o.getAsJsonObject("timing");
                var counts = o.getAsJsonObject("counts");
                double frameMs = timing.getAsJsonObject("frameMs").get("mean").getAsDouble();
                text.append("%-8s %-9s %9.3f %9.3f %9.3f %9.3f %9.1f %8.1f %8.1f %8.1f %8.1f\n".formatted(name,
                        pipeline,
                        timing.getAsJsonObject("cpuMs").get("mean").getAsDouble(),
                        timing.getAsJsonObject("cpuMs").get("p95").getAsDouble(),
                        timing.getAsJsonObject("gpuMs").get("mean").getAsDouble(),
                        frameMs, frameMs > 0 ? 1000 / frameMs : 0,
                        counts.getAsJsonObject("drawCalls").get("mean").getAsDouble(),
                        counts.getAsJsonObject("shaderApplies").get("mean").getAsDouble(),
                        counts.getAsJsonObject("bufferUploads").get("mean").getAsDouble(),
                        counts.getAsJsonObject("barrierFlushes").get("mean").getAsDouble()));
            }
        });
        text.append("\n%-8s %10s %10s %10s %10s\n".formatted("scene", "tick_walk", "walk_p95", "tick_skip",
                "skip_p95"));
        results.forEach((name, scene) -> {
            var tick = scene.getAsJsonObject("tick");
            var walk = tick.getAsJsonObject("walkUs");
            var skip = tick.getAsJsonObject("skipUs");
            text.append("%-8s %10.2f %10.2f %10.2f %10.2f  (us)\n".formatted(name, walk.get("mean").getAsDouble(),
                    walk.get("p95").getAsDouble(), skip.get("mean").getAsDouble(), skip.get("p95").getAsDouble()));
        });
        results.forEach((name, scene) -> {
            for (var pipeline : PIPELINES) {
                var counts = scene.getAsJsonObject(pipeline).getAsJsonObject("counts");
                text.append("\n[").append(name).append("/").append(pipeline).append("] render types per frame: ")
                        .append(counts.get("renderTypes")).append("\n");
                text.append("[").append(name).append("/").append(pipeline).append("] immediate shaders per frame: ")
                        .append(counts.get("immediateShaders")).append("\n");
            }
        });

        var dir = ctx.outDir().resolve("bench");
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(NAME + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(root));
            Files.writeString(dir.resolve(NAME + ".txt"), text);
            for (var plan : plans.entrySet()) {
                Files.writeString(dir.resolve("plan_" + plan.getKey() + ".txt"), plan.getValue());
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        LDLib2.LOGGER.info("[bench]\n{}", text);
    }

    // region scenes

    static ModularUI themed(TestContext ctx, UIElement root) {
        return themed(ctx, root, StylesheetManager.MODERN);
    }

    static ModularUI themed(TestContext ctx, UIElement root, ResourceLocation theme) {
        root.layout(layout -> layout.widthPercent(100).heightPercent(100));
        return new ModularUI(UI.of(root, theme), ctx.player());
    }

    private static String[] lssSource(TestContext ctx) {
        try (var reader = new BufferedReader(ctx.mc().getResourceManager()
                .getResourceOrThrow(StylesheetManager.MODERN).openAsReader())) {
            var lines = reader.lines().toList();
            var all = new ArrayList<String>(lines);
            while (all.size() < 400) all.addAll(lines);
            return all.subList(0, 400).toArray(String[]::new);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static ModularUI editorScene(TestContext ctx) {
        var editor = new TestEditor();
        editor.stylesheetEditor.setValue(lssSource(ctx), false);
        var template = UIResource.INSTANCE.getResourceInstance()
                .getResource(new FilePath(LDLib2.id("resources/examples/example_layout.ui.nbt")));
        var designed = template == null ? new UIElement() : template.createUI().rootElement;
        var view = new UIEditorView().loadTemplate(UITemplate.of(designed), t -> {});
        editor.centerWindow.getLeftTop().addView(view);
        editor.layout(layout -> layout.widthPercent(100).heightPercent(100));
        ctx.put("bench_editor_view", view);
        ctx.put("bench_editor", editor);
        return new ModularUI(UI.of(editor), ctx.player());
    }

    /** Brings the UI editor tab to the front and selects an element, so hierarchy and inspector are populated. */
    static void showDesign(TestContext ctx) {
        UIEditorView view = ctx.get("bench_editor_view");
        TestEditor editor = ctx.get("bench_editor");
        editor.centerWindow.getLeftTop().selectView(view);
        var root = view.getCurrentUI().rootElement;
        view.focusElement(root.getChildren().isEmpty() ? root : root.getChildren().getFirst());
    }

    static ModularUI codeScene(TestContext ctx) {
        var code = new CodeEditor().setLanguage(Languages.LSS);
        code.setValue(lssSource(ctx), false);
        code.layout(layout -> layout.widthPercent(100).heightPercent(100));
        var root = new UIElement().addChild(code);
        return themed(ctx, root);
    }

    static ModularUI graphScene(TestContext ctx) {
        var editor = new GraphView();
        editor.layout(layout -> layout.widthPercent(100).heightPercent(100));
        editor.loadGraph(buildGrid(10));
        var root = new UIElement().addChild(editor);
        var ui = themed(ctx, root);
        ctx.put("bench_graph", editor);
        return ui;
    }

    private static Graph buildGrid(int size) {
        var graph = new TestGraph();
        var nodes = new NodeModel[size][size];
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                nodes[row][column] = graph.graphModel.createNodeModel(
                        column == 0 ? new TestConstantNode() : new TestAddNode(),
                        new Vector2f(column * 180f, row * 110f));
            }
        }
        for (int row = 0; row < size; row++) {
            for (int column = 1; column < size; column++) {
                var from = nodes[row][column - 1].getOutputsById().get("out");
                var to = nodes[row][column].getInputsById().get("in1");
                if (from != null && to != null) graph.graphModel.createWire(from, to);
            }
        }
        return graph;
    }

    static ModularUI widgetScene(TestContext ctx) {
        return widgetScene(ctx, StylesheetManager.MODERN);
    }

    static ModularUI widgetScene(TestContext ctx, ResourceLocation theme) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP)
                .paddingAll(2).gapAll(2));
        root.style(style -> style.backgroundTexture(Sprites.RECT_SOLID));
        for (int i = 0; i < 64; i++) {
            var card = new UIElement();
            card.layout(layout -> layout.width(114).paddingAll(3).gapAll(1));
            card.style(style -> style.backgroundTexture(Sprites.BORDER));
            int index = i;
            card.addChildren(
                    new Label().setText("Card " + index),
                    new Button().setText("Action " + index),
                    new Toggle().setText("enabled"),
                    new TextField().setText("value " + index),
                    new ProgressBar().setProgress((index % 10) / 10f),
                    new Selector<String>().setCandidates(List.of("alpha", "beta", "gamma")).setSelected("beta"));
            root.addChild(card);
        }
        return themed(ctx, root, theme);
    }

    static ModularUI listScene(TestContext ctx) {
        var scroller = new ScrollerView();
        scroller.layout(layout -> layout.widthPercent(100).heightPercent(100));
        var items = items(300);
        for (int i = 0; i < 300; i++) {
            var row = new UIElement();
            row.layout(layout -> layout.flexDirection(FlexDirection.ROW).height(14).gapAll(2).paddingHorizontal(2));
            row.style(style -> style.backgroundTexture(Sprites.RECT_RD));
            var icon = new UIElement();
            icon.layout(layout -> layout.width(12).height(12));
            icon.style(style -> style.backgroundTexture(Sprites.BORDER));
            var name = new Label().setText(BuiltInRegistries.ITEM.getKey(items.get(i)).toString());
            name.layout(layout -> layout.flex(1));
            row.addChildren(icon, name, new Label().setText("#" + i), new Button().setText("edit"));
            scroller.addScrollViewChild(row);
        }
        return themed(ctx, new UIElement().addChild(scroller));
    }

    static ModularUI treeScene(TestContext ctx) {
        var builder = TreeBuilder.<String, String>start("scene");
        for (int g = 0; g < 60; g++) {
            int group = g;
            builder.branch("group " + group, branch -> {
                for (int i = 0; i < 29; i++) branch.leaf("object " + group + "-" + i, null);
            });
        }
        var rootNode = builder.build();
        var tree = new TreeList<>(rootNode);
        tree.setDraggable(true)
                .setNodeUISupplier(node -> {
                    var icon = new UIElement()
                            .layout(layout -> layout.setAspectRatio(1).heightPercent(100))
                            .style(style -> style.backgroundTexture(node.isBranch() ? Icons.FOLDER : Icons.FILE));
                    var label = new TextElement();
                    label.textStyle(style -> style.textWrap(TextWrap.HOVER_ROLL).textAlignVertical(Vertical.CENTER))
                            .setText(node.getKey(), false)
                            .layout(layout -> layout.heightPercent(100).flex(1));
                    label.setOverflowVisible(false);
                    return new UIElement()
                            .layout(layout -> layout.flexDirection(FlexDirection.ROW).gapAll(2).height(10).flex(1))
                            .addChildren(icon, label);
                })
                .setOnNodeUICreated((node, row) -> row.addChildAt(new Button().noText()
                        .buttonStyle(style -> style.baseTexture(Icons.EYE))
                        .layout(layout -> layout.width(7).height(7)), 0));
        tree.expandAllNodesIf(rootNode, node -> true);
        var scroller = new ScrollerView();
        scroller.layout(layout -> layout.width(220).heightPercent(100));
        scroller.addScrollViewChild(tree);
        ctx.put("bench_tree_scroller", scroller);
        var root = new UIElement().layout(layout -> layout.flexDirection(FlexDirection.ROW));
        root.style(style -> style.backgroundTexture(Sprites.RECT_SOLID));
        return themed(ctx, root.addChild(scroller));
    }

    static float[] treeHoverPoint(TestContext ctx) {
        ScrollerView scroller = ctx.get("bench_tree_scroller");
        return new float[]{scroller.getPositionX() + scroller.getSizeWidth() / 2,
                scroller.getPositionY() + scroller.getSizeHeight() / 2};
    }

    private static ModularUI itemScene(TestContext ctx) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(2).gapAll(2));
        for (var item : items(192)) {
            var cell = new UIElement();
            cell.layout(layout -> layout.width(56).height(30).paddingAll(2));
            cell.style(style -> style.backgroundTexture(Sprites.BORDER));
            var icon = new UIElement();
            icon.layout(layout -> layout.width(16).height(16));
            icon.style(style -> style.backgroundTexture(new ItemStackTexture(item)));
            var label = new Label().setText(BuiltInRegistries.ITEM.getKey(item).getPath());
            cell.addChildren(icon, label);
            root.addChild(cell);
        }
        return themed(ctx, root);
    }

    record SpriteSpec(SpriteTexture texture, float width, float height, float rotation, boolean label) {
    }

    static List<SpriteSpec> spriteSpecs(int count) {
        var grid = LDLib2.id("textures/gui/grid_bg.png");
        SpriteTexture[] bases = {
                SpriteTexture.of(MCSprites.MC).setSprite(0, 48, 16, 16).setBorder(2),
                SpriteTexture.of(MCSprites.MC).setSprite(0, 0, 16, 16).setBorder(5),
                SpriteTexture.of(grid).setSprite(0, 0, 32, 32),
                SpriteTexture.of(LDLib2.id("textures/gui/icon.png")),
                SpriteTexture.of(LDLib2.id("textures/gui/slot.png")).setBorder(1),
                SpriteTexture.of(MCSprites.MC).setSprite(16, 0, 16, 16).setBorder(3, 1, 2, 4)};
        SpriteTexture.WrapMode[] modes = {SpriteTexture.WrapMode.REPEAT, SpriteTexture.WrapMode.MIRRORED_REPEAT,
                SpriteTexture.WrapMode.REPEAT, SpriteTexture.WrapMode.CLAMP};
        int[] colors = {-1, 0x80FFFFFF, 0xFFFF9090, -1, 0xC080C0FF, -1, 0x40FFFFFF};
        float[] rotations = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 15};
        var specs = new ArrayList<SpriteSpec>();
        for (int i = 0; i < count; i++) {
            var texture = bases[i % bases.length].copy().setWrapMode(modes[(i / 2) % modes.length])
                    .setColor(colors[i % colors.length]);
            specs.add(new SpriteSpec(texture, 20 + (i % 7) * 9.5f, 14 + (i % 5) * 6.25f,
                    rotations[i % rotations.length], i % 3 == 0));
        }
        return specs;
    }

    /**
     * Sprites from several images, most of them tiled, some tinted or translucent, a few rotated; every third
     * carries a label. {@code legacy} draws the tiled centers the way they were drawn before they could batch.
     */
    static ModularUI spriteScene(TestContext ctx, boolean legacy) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(4).gapAll(3));
        var specs = spriteSpecs(240);
        var elements = new ArrayList<UIElement>();
        for (var spec : specs) {
            var element = new UIElement();
            element.layout(layout -> layout.width(spec.width()).height(spec.height()));
            if (spec.rotation() != 0) {
                element.style(style -> style.transform2D(new Transform2D().rotation(spec.rotation())));
            }
            if (spec.label()) element.addChild(new Label().setText("sprite"));
            elements.add(element);
            root.addChild(element);
        }
        ctx.put("sprite_elements", elements);
        ctx.put("sprite_specs", specs);
        useSprites(ctx, legacy);
        return themed(ctx, root);
    }

    static void useSprites(TestContext ctx, boolean legacy) {
        List<UIElement> elements = ctx.get("sprite_elements");
        List<SpriteSpec> specs = ctx.get("sprite_specs");
        for (int i = 0; i < elements.size(); i++) {
            var texture = specs.get(i).texture();
            IGuiTexture background = legacy ? LegacySpriteTexture.of(texture) : texture.copy();
            elements.get(i).style(style -> style.backgroundTexture(background));
        }
    }

    static List<Item> items(int count) {
        return BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).limit(count).toList();
    }

    // endregion
}
