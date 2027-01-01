package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.CurveCanvas;
import com.lowdragmc.lowdraglib2.gui.ui.elements.CurveTools;
import com.lowdragmc.lowdraglib2.gui.ui.elements.GradientEditor;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.math.GradientColor;
import com.lowdragmc.lowdraglib2.math.GradientKeys;
import com.lowdragmc.lowdraglib2.math.curve.CurveKeys;
import com.lowdragmc.lowdraglib2.math.curve.CurvePreset;
import com.lowdragmc.lowdraglib2.math.curve.ExplicitCubicBezierCurve2;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import dev.vfyjxf.taffy.style.FlexDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/** The editors for curves and gradients by mouse: keys are added, dragged, turned and removed. Screenshots show how they are drawn. */
@LDLRegisterClient(name = "curve_gradient_editors", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class CurveGradientEditorsScenario implements UIScenario {
    private static final CurveCanvas.Key MIDDLE = new CurveCanvas.Key(0, 1);

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("curve", "gradient");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("both editors", ctx -> {
                    var segments = new ArrayList<>(CurvePreset.LINEAR_UP.create());
                    var canvas = new CurveCanvas(() -> List.of(segments));
                    canvas.setId("canvas").layout(layout -> layout.widthPercent(100).height(120));
                    var tools = new CurveTools(canvas);
                    var gradient = new GradientEditor(true).setValue(new GradientColor(0xffff0000, 0x000000ff), false);
                    gradient.setId("gradient").layout(layout -> layout.width(190));
                    ctx.put("segments", segments);
                    ctx.put("tools", tools);
                    return new ModularUI(UI.of(new UIElement()
                            .layout(layout -> layout.widthPercent(100).heightPercent(100).flexDirection(FlexDirection.ROW).gapAll(8).paddingAll(8))
                            .addChildren(new UIElement().layout(layout -> layout.width(200)).addChildren(tools, canvas), gradient)), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .step("press on the curve", ctx -> press(ctx, canvas(ctx).toScreen(0.5f, 0.5f)))
                .step("has added a key", ctx -> ctx.check("two segments", segments(ctx).size() == 2, 2, segments(ctx).size()))
                .step("drag it", ctx -> dragTo(ctx, canvas(ctx).toScreen(0.4f, 0.8f)))
                .step("let go", ctx -> letGo(ctx, canvas(ctx).toScreen(0.4f, 0.8f)))
                .step("is where it was dragged to", ctx -> {
                    var key = new Vector2f(CurveKeys.key(segments(ctx), 1));
                    ctx.check("at 0.4, 0.8", key.distance(0.4f, 0.8f) < 0.02f, "(0.4, 0.8)", key);
                    ctx.check("goes by itself", canvas(ctx).getTangent() == CurveKeys.Tangent.AUTO, CurveKeys.Tangent.AUTO, canvas(ctx).getTangent());
                })
                .step("turn its tangent", ctx -> press(ctx, canvas(ctx).handle(MIDDLE, false)))
                .step("down", ctx -> dragTo(ctx, canvas(ctx).toScreen(0.6f, 0.4f)))
                .step("and let go", ctx -> letGo(ctx, canvas(ctx).toScreen(0.6f, 0.4f)))
                .step("both sides have turned", ctx -> {
                    float in = CurveKeys.slope(segments(ctx), 1, true), out = CurveKeys.slope(segments(ctx), 1, false);
                    ctx.check("down", out < -1, "below -1", out);
                    ctx.check("as one line", Math.abs(in - out) < 0.02f, out, in);
                })
                .screenshot("curve with a turned key")
                .click("step tangent", ctx -> tools(ctx).tangents.get(CurveKeys.Tangent.STEP), Keys.MOUSE_LEFT)
                .check("holds its value", ctx -> segments(ctx).get(1).isStep() && CurveKeys.sample(segments(ctx), 0.9f) < 0.81f)
                .screenshot("curve with a step")
                .step("remove the key", ctx -> ctx.input().moveTo(canvas(ctx).toScreen(MIDDLE).x, canvas(ctx).toScreen(MIDDLE).y))
                .key(Keys.DELETE)
                .check("one segment again", ctx -> segments(ctx).size() == 1)
                .step("a preset", ctx -> canvas(ctx).apply(CurvePreset.BOUNCE))
                .click("presets", ctx -> tools(ctx).presets, Keys.MOUSE_LEFT)
                .check("a menu is open", ctx -> ctx.query().type(Menu.class).count() > 0)
                .screenshot("curve presets")
                .key(Keys.ESCAPE)
                .check("is closed", ctx -> ctx.query().type(Menu.class).count() == 0);

        s.step("press between two colours", ctx -> press(ctx, onRail(ctx, false, 0.5f)))
                .step("has added one", ctx -> {
                    ctx.check("three", GradientKeys.count(gradient(ctx).getValue(), false) == 3, 3, GradientKeys.count(gradient(ctx).getValue(), false));
                    ctx.check("is selected", gradient(ctx).getSelected() == 1 && !gradient(ctx).isAlphaSelected());
                })
                .step("drag it", ctx -> dragTo(ctx, onRail(ctx, false, 0.75f)))
                .step("let go", ctx -> letGo(ctx, onRail(ctx, false, 0.75f)))
                .step("has moved", ctx -> {
                    float at = GradientKeys.position(gradient(ctx).getValue(), false, 1);
                    ctx.check("at 0.75", Math.abs(at - 0.75f) < 0.02f, 0.75f, at);
                })
                .step("brighter than white", ctx -> gradient(ctx).setBrightness(3))
                .screenshot("gradient with a bright key")
                .step("press between two alphas", ctx -> press(ctx, onRail(ctx, true, 0.3f)))
                .step("let go", ctx -> letGo(ctx, onRail(ctx, true, 0.3f)))
                .check("one more alpha", ctx -> GradientKeys.count(gradient(ctx).getValue(), true) == 3 && gradient(ctx).isAlphaSelected())
                .step("nearly gone", ctx -> gradient(ctx).setAlpha(0.1f))
                .screenshot("gradient with an alpha key")
                .click("reverse", ctx -> gradient(ctx).reverse, Keys.MOUSE_LEFT)
                .step("is back to front", ctx -> {
                    var value = gradient(ctx).getValue();
                    ctx.check("colour", Math.abs(GradientKeys.position(value, false, 1) - 0.25f) < 0.02f, 0.25f, GradientKeys.position(value, false, 1));
                    ctx.check("alpha", value.getAlpha(0.7f) < 0.15f, 0.1f, value.getAlpha(0.7f));
                })
                .screenshot("gradient reversed");
    }

    private static void press(TestContext ctx, Vector2f at) {
        ctx.input().moveTo(at.x, at.y);
        ctx.input().mouseDown(at.x, at.y, Keys.MOUSE_LEFT);
    }

    private static void dragTo(TestContext ctx, Vector2f at) {
        ctx.input().dragTo(at.x, at.y, Keys.MOUSE_LEFT);
    }

    private static void letGo(TestContext ctx, Vector2f at) {
        ctx.input().mouseUp(at.x, at.y, Keys.MOUSE_LEFT);
    }

    private static Vector2f onRail(TestContext ctx, boolean alpha, float position) {
        var bar = ElementBounds.of(gradient(ctx).bar);
        return new Vector2f(bar.x() + position * bar.width(), ElementBounds.of(alpha ? gradient(ctx).alphaIndicatorContainer : gradient(ctx).rgbIndicatorContainer).centerY());
    }

    private static CurveCanvas canvas(TestContext ctx) {
        return tools(ctx).canvas;
    }

    private static CurveTools tools(TestContext ctx) {
        return ctx.get("tools");
    }

    private static GradientEditor gradient(TestContext ctx) {
        return (GradientEditor) ctx.query("#gradient").one().element();
    }

    private static List<ExplicitCubicBezierCurve2> segments(TestContext ctx) {
        return ctx.get("segments");
    }
}
