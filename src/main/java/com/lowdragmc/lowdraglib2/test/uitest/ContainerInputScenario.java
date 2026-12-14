package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.ui.TestContainerInput;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import net.minecraft.world.item.Items;

/**
 * A click on a container UI outside the container's bounds is the UI's: the container screen does not also throw
 * the carried stack, whether or not anything in the UI took the click. A click outside both still throws it.
 */
@LDLRegisterClient(name = "container_input", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class ContainerInputScenario implements UIScenario {

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(30).tags("container", "input").requiresWorld(true).guiScale(3);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("drop the holders from any previous run", ctx -> TestContainerInput.CLIENT = null)
                .server("drop the server holder", sc -> TestContainerInput.SERVER = null)
                .server("open ui_container_input", sc ->
                        PlayerUIMenuType.openUI(sc.player(), LDLib2.id("ui_container_input")))
                .awaitScreen(ModularUIContainerScreen.class)
                .awaitModularUI()
                .awaitElement("#source")
                .waitUntil("the client holder exists", ctx -> TestContainerInput.CLIENT != null)
                .waitUntilServer("the server holder exists", sc -> TestContainerInput.SERVER != null)

                .click("#source")
                .waitUntilServer("the diamonds are carried",
                        sc -> sc.player().containerMenu.getCarried().is(Items.DIAMOND))

                .click("#outside")
                .waitUntil("the outside button ran", ctx -> client().outsideClicks.get() == 1)
                .ticks(5)
                .checkServer("clicking a button outside the bounds kept the carried stack",
                        sc -> sc.player().containerMenu.getCarried().getCount() == 3)

                .click("#outside_panel")
                .ticks(5)
                .checkServer("clicking a panel outside the bounds kept the carried stack",
                        sc -> sc.player().containerMenu.getCarried().getCount() == 3)

                .click("#target")
                .waitUntilServer("the diamonds landed in the second slot",
                        sc -> server().items.getStackInSlot(1).is(Items.DIAMOND) && server().items.getStackInSlot(1).getCount() == 3)
                .checkServer("nothing is carried", sc -> sc.player().containerMenu.getCarried().isEmpty())

                .click("#target")
                .waitUntilServer("the diamonds are carried again",
                        sc -> sc.player().containerMenu.getCarried().is(Items.DIAMOND))
                .clickAt(2, 2, Keys.MOUSE_LEFT)
                .waitUntilServer("a click outside the UI too threw the carried stack",
                        sc -> sc.player().containerMenu.getCarried().isEmpty())
                .checkServer("the slots are empty",
                        sc -> server().items.getStackInSlot(0).isEmpty() && server().items.getStackInSlot(1).isEmpty())
                .teardown("close the container", ctx -> ctx.requirePlayer().closeContainer());
    }

    private static TestContainerInput client() {
        var holder = TestContainerInput.CLIENT;
        if (holder == null) throw new IllegalStateException("The client never built a ui_container_input holder");
        return holder;
    }

    private static TestContainerInput server() {
        var holder = TestContainerInput.SERVER;
        if (holder == null) throw new IllegalStateException("The server never built a ui_container_input holder");
        return holder;
    }
}
