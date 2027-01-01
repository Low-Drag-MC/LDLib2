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
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Consumer;

/**
 * A click on a container UI outside the container's bounds is the UI's: the container screen does not also throw
 * the carried stack, whether or not anything in the UI took the click. A click outside both still throws it.
 * Tooltips are only drawn next to the carried stack when the UI asks for it.
 */
@LDLRegisterClient(name = "container_input", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class ContainerInputScenario implements UIScenario {
    private static int tooltips;
    private static final Consumer<RenderTooltipEvent.Pre> COUNT_TOOLTIPS = event -> tooltips++;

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

                .step("count the tooltips", ctx -> {
                    tooltips = 0;
                    NeoForge.EVENT_BUS.addListener(RenderTooltipEvent.Pre.class, COUNT_TOOLTIPS);
                })
                .ticks(5)
                .check("no tooltip is drawn while an item is carried", ctx -> tooltips == 0)
                .step("draw tooltips while carrying", ctx -> ctx.requireUI().setDrawTooltipsWhileCarrying(true))
                .waitUntil("the tooltip is drawn while an item is carried", ctx -> tooltips > 0)
                .screenshot("tooltip-while-carrying")
                .step("no tooltips at all", ctx -> ctx.requireUI().setDrawTooltips(false))
                .ticks(2)
                .step("start over", ctx -> tooltips = 0)
                .ticks(5)
                .check("drawTooltips still turns every tooltip off", ctx -> tooltips == 0)
                .step("back to the default", ctx -> {
                    ctx.requireUI().setDrawTooltips(true);
                    ctx.requireUI().setDrawTooltipsWhileCarrying(false);
                })

                .click("#target")
                .waitUntilServer("the diamonds landed in the second slot",
                        sc -> server().items.getStackInSlot(1).is(Items.DIAMOND) && server().items.getStackInSlot(1).getCount() == 3)
                .checkServer("nothing is carried", sc -> sc.player().containerMenu.getCarried().isEmpty())
                .hover("#outside_panel")
                .step("start over", ctx -> tooltips = 0)
                .waitUntil("the tooltip is drawn when nothing is carried", ctx -> tooltips > 0)

                .click("#target")
                .waitUntilServer("the diamonds are carried again",
                        sc -> sc.player().containerMenu.getCarried().is(Items.DIAMOND))
                .clickAt(2, 2, Keys.MOUSE_LEFT)
                .waitUntilServer("a click outside the UI too threw the carried stack",
                        sc -> sc.player().containerMenu.getCarried().isEmpty())
                .checkServer("the slots are empty",
                        sc -> server().items.getStackInSlot(0).isEmpty() && server().items.getStackInSlot(1).isEmpty())
                .teardown("stop counting tooltips", ctx -> NeoForge.EVENT_BUS.unregister(COUNT_TOOLTIPS))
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
