package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.lowdragmc.lowdraglib2.test.uitest.UIBatchingComparison.*;

/** Batching ({@link UIBatchingComparison}) Minecraft's own GUI: the HUD, a blurred background, slots and a tooltip. */
@LDLRegisterClient(name = "ui_batching_vanilla", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIBatchingVanillaScenario implements UIScenario {
    @Override
    public void configure(ScenarioOptions options) {
        UIBatchingComparison.configure(options);
        options.requiresWorld(true);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("fill the inventory", UIBatchingVanillaScenario::fillInventory);
        s.group("chest", g -> {
            g.openScreen("chest", UIBatchingVanillaScenario::chest)
                    .awaitScreen(ContainerScreen.class)
                    .hoverAt("a slot", ctx -> new float[]{ctx.mc().getWindow().getGuiScaledWidth() / 2f - 72,
                            ctx.mc().getWindow().getGuiScaledHeight() / 2f + 10})
                    .frames(20)
                    .screenshot("chest");
            compare(g, "chest", null);
            g.closeScreen();
        });
        s.group("pause menu", g -> {
            g.openScreen("pause menu", ctx -> new PauseScreen(true))
                    .awaitScreen(PauseScreen.class)
                    .frames(20)
                    .screenshot("pause_menu");
            compare(g, "pause_menu", null);
            g.closeScreen();
        });
        s.teardown("default batching, live clock", ctx -> UIBatchingComparison.restore());
    }

    private static Screen chest(TestContext ctx) {
        var inventory = ctx.mc().player.getInventory();
        return new ContainerScreen(ChestMenu.threeRows(0, inventory), inventory, Component.literal("Chest"));
    }

    private static void fillInventory(TestContext ctx) {
        var inventory = ctx.mc().player.getInventory();
        var items = new ItemStack[]{new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.COBBLESTONE, 64),
                new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 3), new ItemStack(Items.SHIELD), new ItemStack(Items.CHEST, 12)};
        items[0].setDamageValue(700);
        for (int slot = 0; slot < 36; slot++) {
            inventory.setItem(slot, items[slot % items.length].copy());
        }
    }
}
