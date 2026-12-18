package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.configurator.IConfigurable;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.configurator.ui.NumberConfigurator;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Inspector;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import org.joml.Vector2d;
import org.joml.Vector3d;
import org.joml.Vector4d;

import java.util.List;

/** Double vectors in an inspector show and take values a float cannot hold. */
@LDLRegisterClient(name = "double_vector_configurator", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class DoubleVectorConfiguratorScenario implements UIScenario {

    private static final String FIELDS = "fields";
    /** 12345678.25 as a float is 12345678. */
    private static final String TYPED = "12345678.25";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("configurator", "inspector").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("an inspector over double vectors", DoubleVectorConfiguratorScenario::buildUI)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the inspector has laid out", ctx -> !numbers(ctx).isEmpty())
                .check("2 + 3 + 4 number fields", ctx -> numbers(ctx).size() == 9)
                .check("each field reads back its component exactly", ctx -> {
                    var f = fields(ctx);
                    double[] expected = {f.flat.x, f.flat.y, f.position.x, f.position.y, f.position.z,
                            f.plane.x, f.plane.y, f.plane.z, f.plane.w};
                    var numbers = numbers(ctx);
                    for (int i = 0; i < expected.length; i++) {
                        if (Double.parseDouble(numbers.get(i).textField.getText()) != expected[i]) return false;
                    }
                    return true;
                })
                .step("type " + TYPED + " into the position's x", ctx -> numbers(ctx).get(2).textField.setText(TYPED, true))
                .settleMs(100)
                .check("x holds it exactly", ctx -> fields(ctx).position.x == 12_345_678.25)
                .check("y and z are untouched", ctx -> fields(ctx).position.y == 64.25
                        && fields(ctx).position.z == -16_777_217.5)
                .closeScreen();
    }

    public static class Fields implements IConfigurable {
        @Configurable
        public Vector2d flat = new Vector2d(-29_999_999.5, 0.125);
        @Configurable
        public Vector3d position = new Vector3d(29_999_999.5, 64.25, -16_777_217.5);
        @Configurable
        public Vector4d plane = new Vector4d(1, 2, 16_777_217.5, -0.5);
    }

    private static ModularUI buildUI(TestContext ctx) {
        var fields = new Fields();
        ctx.put(FIELDS, fields);
        var inspector = new Inspector();
        inspector.layout(layout -> layout.width(260).heightPercent(100));
        inspector.inspect(fields);
        var root = new UIElement();
        root.layout(layout -> layout.widthPercent(100).heightPercent(100));
        return new ModularUI(UI.of(root.addChild(inspector)), ctx.player());
    }

    private static Fields fields(TestContext ctx) {
        return ctx.get(FIELDS);
    }

    /** In the order the inspector shows them: flat, position, plane. */
    private static List<NumberConfigurator> numbers(TestContext ctx) {
        return ctx.query().type(NumberConfigurator.class).list().stream()
                .map(ref -> ref.as(NumberConfigurator.class))
                .toList();
    }
}
