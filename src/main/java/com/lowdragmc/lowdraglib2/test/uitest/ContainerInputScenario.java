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
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Consumer;

/**
 * Input a container UI takes stops there: the container screen does not also run its slot clicks, throws or
 * inventory key on it. Anywhere the UI reaches counts as inside the container, so a click there with nothing taking
 * it throws nothing either. Input the UI leaves alone still reaches the container.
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
                        sc -> server().items.getResource(1).is(Items.DIAMOND) && server().items.getAmountAsLong(1) == 3)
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
                        sc -> server().items.getResource(0).isEmpty() && server().items.getResource(1).isEmpty())

                .click("#locked")
                .ticks(5)
                .checkServer("an inactive slot is not picked up from",
                        sc -> server().locked.getItem(0).is(Items.GOLD_INGOT) && sc.player().containerMenu.getCarried().isEmpty())

                // the wheel over a UI slot reaches the bundle in it, and leaving the slot unselects it again
                .hover("#bundle")
                .scroll("#bundle", -1)
                .waitUntil("the bundle selected an item",
                        ctx -> BundleItem.getSelectedItemIndex(client().bundles.getItem(0)) >= 0)
                .hover("#key_sink")
                .waitUntil("leaving the slot unselected it",
                        ctx -> BundleItem.getSelectedItemIndex(client().bundles.getItem(0)) < 0)

                .click("#key_sink")
                .checkFocused("#key_sink")
                .key(InputConstants.KEY_E)
                .frames(3)
                .check("the sink took the key", ctx -> client().sinkKeys.get() == 1)
                .checkScreen(ModularUIContainerScreen.class)

                .blur()
                .step("keep the screen open on the inventory key", ctx -> ctx.requireUI().shouldCloseOnKeyInventory(false))
                .key(InputConstants.KEY_E)
                .frames(3)
                .checkScreen(ModularUIContainerScreen.class)
                .step("close on it again", ctx -> ctx.requireUI().shouldCloseOnKeyInventory(true))
                .key(InputConstants.KEY_E)
                .waitUntil("the inventory key closed the screen",
                        ctx -> !(ctx.screen() instanceof ModularUIContainerScreen))
                .check("the sink did not see the second key", ctx -> client().sinkKeys.get() == 1)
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
