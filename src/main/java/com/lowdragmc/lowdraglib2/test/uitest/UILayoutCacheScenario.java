package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import dev.vfyjxf.taffy.tree.Layout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link UIElement#getTaffyLayout()} answers from a cached layout: it must hand out exactly what the layout tree
 * holds for the element at that moment, across layout passes, removal and re-adding before the next pass, moving
 * to another UI, hiding, and from inside the layout pass itself.
 */
@LDLRegisterClient(name = "ui_layout_cache", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UILayoutCacheScenario implements UIScenario {
    private static final String PROBES = "layout_probes";

    /** Reads its layout straight from the tree as well, and checks the two agree whenever its layout changes. */
    static final class Probe extends UIElement {
        int changes;
        int mismatches;

        Layout fromTree() {
            var tree = getTaffyTree();
            return tree == null ? EMPTY_LAYOUT : tree.getLayout(nodeId);
        }

        @Override
        protected void onLayoutChanged(boolean hasGeometryChanged) {
            super.onLayoutChanged(hasGeometryChanged);
            changes++;
            if (getTaffyLayout() != fromTree()) mismatches++;
        }
    }

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("layout").defaultSettleMs(0);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("probes", ctx -> new ModularUI(UI.of(root(ctx)), ctx.player()))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .frames(3)
                .step("first layout", ctx -> {
                    expectAgree(ctx, "after the first layout");
                    expectWidth(ctx, "a", 40);
                })
                .step("resize a", ctx -> {
                    probe(ctx, "a").layout(layout -> layout.width(70));
                    expectAgree(ctx, "before the next layout");
                    expectWidth(ctx, "a", 40);
                })
                .frames(2)
                .step("a resized", ctx -> {
                    expectAgree(ctx, "after a was resized");
                    expectWidth(ctx, "a", 70);
                })
                .step("move b1 behind b2 before the next layout", ctx -> {
                    var b = probe(ctx, "b");
                    var b1 = probe(ctx, "b1");
                    b.removeChild(b1);
                    expectAgree(ctx, "with b1 taken out");
                    ctx.check("b1 out of the UI reads the empty layout", b1.getTaffyLayout() == UIElement.EMPTY_LAYOUT);
                    b.addChild(b1);
                    expectAgree(ctx, "with b1 back, not laid out yet");
                    expectWidth(ctx, "b1", 0);
                })
                .frames(2)
                .step("b1 laid out again", ctx -> {
                    expectAgree(ctx, "after b1 was laid out again");
                    expectWidth(ctx, "b1", 20);
                })
                .step("move c to another UI and back", ctx -> {
                    var c = probe(ctx, "c");
                    var root = probe(ctx, "root");
                    var elsewhere = new Probe();
                    elsewhere.setId("elsewhere");
                    probes(ctx).put("elsewhere", elsewhere);
                    new ModularUI(UI.of(elsewhere));
                    root.removeChild(c);
                    elsewhere.addChild(c);
                    expectAgree(ctx, "with c in a UI that was never laid out");
                    expectWidth(ctx, "c", 0);
                    elsewhere.removeChild(c);
                    root.addChild(c);
                    expectAgree(ctx, "with c back");
                })
                .frames(2)
                .step("c laid out again", ctx -> {
                    expectAgree(ctx, "after c was laid out again");
                    expectWidth(ctx, "c", 30);
                })
                .step("hide b", ctx -> probe(ctx, "b").setDisplay(false))
                .frames(2)
                .step("b hidden", ctx -> {
                    expectAgree(ctx, "with b hidden");
                    expectWidth(ctx, "b", 0);
                })
                .step("show b", ctx -> probe(ctx, "b").setDisplay(true))
                .frames(2)
                .step("b shown", ctx -> {
                    expectAgree(ctx, "with b shown again");
                    expectWidth(ctx, "b1", 20);
                    int changes = 0, mismatches = 0;
                    for (var probe : probes(ctx).values()) {
                        changes += probe.changes;
                        mismatches += probe.mismatches;
                    }
                    ctx.check("layout changes seen from inside the layout pass", changes > 0, "> 0", changes);
                    ctx.check("and each read the new layout there", mismatches == 0, 0, mismatches);
                })
                .teardown("close the screen", ctx -> ctx.mc().gui.setScreen(null));
    }

    private static UIElement root(TestContext ctx) {
        var probes = new LinkedHashMap<String, Probe>();
        ctx.put(PROBES, probes);
        var root = probe(probes, "root");
        root.layout(layout -> layout.widthPercent(100).heightPercent(100).paddingAll(10).gapAll(2));
        var a = probe(probes, "a");
        a.layout(layout -> layout.width(40).height(10));
        var b = probe(probes, "b");
        b.layout(layout -> layout.gapAll(1));
        for (var key : List.of("b1", "b2")) {
            b.addChild(probe(probes, key).layout(layout -> layout.width(20).height(10)));
        }
        var c = probe(probes, "c");
        c.layout(layout -> layout.width(30).height(10));
        root.addChildren(a, b, c);
        return root;
    }

    private static Probe probe(Map<String, Probe> probes, String id) {
        var probe = new Probe();
        probe.setId(id);
        probes.put(id, probe);
        return probe;
    }

    private static Map<String, Probe> probes(TestContext ctx) {
        return ctx.get(PROBES);
    }

    private static Probe probe(TestContext ctx, String id) {
        return probes(ctx).get(id);
    }

    private static void expectAgree(TestContext ctx, String when) {
        var disagree = new ArrayList<String>();
        probes(ctx).forEach((id, probe) -> {
            if (probe.getTaffyLayout() != probe.fromTree()) disagree.add(id);
        });
        ctx.check("cached layouts are the tree's " + when, disagree.isEmpty(), List.of(), disagree);
    }

    private static void expectWidth(TestContext ctx, String id, float width) {
        var actual = probe(ctx, id).getSizeWidth();
        ctx.check(id + " is " + width + " wide", actual == width, width, actual);
    }
}
