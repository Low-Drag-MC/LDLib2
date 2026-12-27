package com.lowdragmc.lowdraglib2.test.uitest.mp;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.test.ui.TestMenuScreen;
import com.lowdragmc.lowdraglib2.uitest.mp.MPScenario;
import com.lowdragmc.lowdraglib2.uitest.mp.MPScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.mp.MPScenarioOptions;

/** A dedicated server opens a UI that chooses its own menu and screen class, and only the client has the latter. */
@LDLRegister(name = "mp_menu_screen", group = "ldlib2", registry = MPScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class MPMenuScreenScenario implements MPScenario {

    @Override
    public void configure(MPScenarioOptions options) {
        options.clients("A").tags("mp", "screen");
    }

    @Override
    public void define(MPScenarioBuilder s) {
        s.client("A", "it is in the scenario", b -> b.check("no screen is open", ctx -> ctx.screen() == null))
                .server("open ui_menu_screen", sc -> PlayerUIMenuType.openUI(sc.player("A"), LDLib2.id("ui_menu_screen")))
                .server("it has its own menu class", sc -> sc.check("the menu",
                        sc.player("A").containerMenu instanceof TestMenuScreen.CustomMenu))
                .client("A", "it opens in its own screen class", b -> b
                        .awaitScreen(TestMenuScreen.FramedScreen.class)
                        .awaitModularUI()
                        .checkExists("#root")
                        .closeScreen());
    }
}
