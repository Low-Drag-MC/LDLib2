package com.lowdragmc.lowdraglib2.test.uitest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.editor.resource.FilePath;
import com.lowdragmc.lowdraglib2.editor.resource.UIResource;
import com.lowdragmc.lowdraglib2.gui.editor.view.UIEditorView;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.UITemplate;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ProgressBar;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.Languages;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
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
 * <p>Every scene is warmed up, timed with the profiler in its cheap mode, then counted with the
 * per-render-type breakdown on — the breakdown costs a map lookup per draw, so it never shares a pass
 * with the timing.
 */
@LDLRegisterClient(name = UIRenderBenchScenario.NAME, group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIRenderBenchScenario implements UIScenario {
    static final String NAME = "ui_render_bench";
    private static final int WARMUP_FRAMES = Integer.getInteger("ldlib2.bench.warmup", 120);
    private static final int MEASURE_FRAMES = Integer.getInteger("ldlib2.bench.frames", 400);
    private static final int COUNT_FRAMES = 30;
    private static final String PIPELINE = "legacy";

    private record Scene(String name, String description, Function<TestContext, ModularUI> factory,
                         Consumer<TestContext> setup) {
        Scene(String name, String description, Function<TestContext, ModularUI> factory) {
            this(name, description, factory, ctx -> {});
        }
    }

    private final Map<String, JsonObject> results = new LinkedHashMap<>();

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
                new Scene("items", "grid of 192 item stacks with labels", UIRenderBenchScenario::itemScene));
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
            s.group(scene.name(), g -> g
                    .openModularUI(scene.name(), scene.factory())
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(5)
                    .step("set up " + scene.name(), scene.setup())
                    .frames(WARMUP_FRAMES)
                    .screenshot(scene.name())
                    .step("time " + scene.name(), ctx -> UIRenderProfiler.start(false))
                    .frames(MEASURE_FRAMES)
                    .step("collect timing", ctx -> record(scene, "timing", UIRenderProfiler.stop()))
                    .step("count " + scene.name(), ctx -> UIRenderProfiler.start(true))
                    .frames(COUNT_FRAMES)
                    .step("collect counts", ctx -> record(scene, "counts", UIRenderProfiler.stop()))
                    .closeScreen());
        }
        s.step("write results", this::writeResults)
                .teardown("restore the frame rate", ctx -> {
                    var options = ctx.mc().options;
                    options.enableVsync().set(previousVsync[0]);
                    options.framerateLimit().set(previousLimit[0]);
                    ctx.mc().getWindow().updateVsync(previousVsync[0]);
                });
    }

    private void record(Scene scene, String pass, UIRenderProfiler.Result result) {
        var json = results.computeIfAbsent(scene.name(), name -> {
            var o = new JsonObject();
            o.addProperty("description", scene.description());
            return o;
        });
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
        root.addProperty("pipeline", PIPELINE);
        root.addProperty("window", ctx.mc().getWindow().getWidth() + "x" + ctx.mc().getWindow().getHeight());
        root.addProperty("guiScale", ctx.mc().getWindow().getGuiScale());
        root.addProperty("warmupFrames", WARMUP_FRAMES);
        root.addProperty("measureFrames", MEASURE_FRAMES);
        var scenes = new JsonObject();
        results.forEach(scenes::add);
        root.add("scenes", scenes);

        var text = new StringBuilder();
        text.append("pipeline=%s window=%s guiScale=%s\n".formatted(PIPELINE,
                root.get("window").getAsString(), root.get("guiScale").getAsString()));
        text.append("%-8s %9s %9s %9s %9s %9s %8s %8s %8s %8s\n".formatted("scene", "cpu_avg", "cpu_p95",
                "gpu_avg", "frame_avg", "fps", "draws", "applies", "uploads", "barrier"));
        results.forEach((name, o) -> {
            var timing = o.getAsJsonObject("timing");
            var counts = o.getAsJsonObject("counts");
            double frameMs = timing.getAsJsonObject("frameMs").get("mean").getAsDouble();
            text.append("%-8s %9.3f %9.3f %9.3f %9.3f %9.1f %8.1f %8.1f %8.1f %8.1f\n".formatted(name,
                    timing.getAsJsonObject("cpuMs").get("mean").getAsDouble(),
                    timing.getAsJsonObject("cpuMs").get("p95").getAsDouble(),
                    timing.getAsJsonObject("gpuMs").get("mean").getAsDouble(),
                    frameMs, frameMs > 0 ? 1000 / frameMs : 0,
                    counts.getAsJsonObject("drawCalls").get("mean").getAsDouble(),
                    counts.getAsJsonObject("shaderApplies").get("mean").getAsDouble(),
                    counts.getAsJsonObject("bufferUploads").get("mean").getAsDouble(),
                    counts.getAsJsonObject("barrierFlushes").get("mean").getAsDouble()));
        });
        results.forEach((name, o) -> {
            var counts = o.getAsJsonObject("counts");
            text.append("\n[").append(name).append("] render types per frame: ")
                    .append(counts.get("renderTypes")).append("\n");
            text.append("[").append(name).append("] immediate shaders per frame: ")
                    .append(counts.get("immediateShaders")).append("\n");
        });

        var dir = ctx.outDir().resolve("bench");
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(NAME + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(root));
            Files.writeString(dir.resolve(NAME + ".txt"), text);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        LDLib2.LOGGER.info("[bench]\n{}", text);
    }

    // region scenes

    private static ModularUI themed(TestContext ctx, UIElement root) {
        root.layout(layout -> layout.widthPercent(100).heightPercent(100));
        return new ModularUI(UI.of(root, StylesheetManager.MODERN), ctx.player());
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

    private static ModularUI editorScene(TestContext ctx) {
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
    private static void showDesign(TestContext ctx) {
        UIEditorView view = ctx.get("bench_editor_view");
        TestEditor editor = ctx.get("bench_editor");
        editor.centerWindow.getLeftTop().selectView(view);
        var root = view.getCurrentUI().rootElement;
        view.focusElement(root.getChildren().isEmpty() ? root : root.getChildren().getFirst());
    }

    private static ModularUI codeScene(TestContext ctx) {
        var code = new CodeEditor().setLanguage(Languages.LSS);
        code.setValue(lssSource(ctx), false);
        code.layout(layout -> layout.widthPercent(100).heightPercent(100));
        var root = new UIElement().addChild(code);
        return themed(ctx, root);
    }

    private static ModularUI graphScene(TestContext ctx) {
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

    private static ModularUI widgetScene(TestContext ctx) {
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
        return themed(ctx, root);
    }

    private static ModularUI listScene(TestContext ctx) {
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

    private static List<Item> items(int count) {
        return BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).limit(count).toList();
    }

    // endregion
}
