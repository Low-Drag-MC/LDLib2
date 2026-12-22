package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;

import static com.lowdragmc.lowdraglib2.test.uitest.UIBatchingComparison.*;

/** Batching ({@link UIBatchingComparison}) every component of the examples screen. */
@LDLRegisterClient(name = "ui_batching_examples", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingExamplesScenario implements UIScenario {
    @Override
    public void configure(ScenarioOptions options) {
        UIBatchingComparison.configure(options);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.group("component examples", g -> {
            g.openScreenTest("component_examples")
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .awaitElement("#right_container")
                    .step("opaque backdrop", UIFrameEquivalence::opaqueBackdrop);
            for (var example : UIFrameEquivalence.EXAMPLES) {
                g.step("show " + example, ctx -> ctx.el("#example-" + example).as(Toggle.class).setValue(true, true))
                        .frames(10);
                compare(g, "example_" + example, null);
            }
            g.closeScreen();
        });

        s.teardown("default batching, live clock", ctx -> UIBatchingComparison.restore());
    }
}
