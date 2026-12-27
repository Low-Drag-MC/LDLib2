package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.factory.HeldItemUIMenuType;
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestBlock;
import com.lowdragmc.lowdraglib2.test.TestItem;
import com.lowdragmc.lowdraglib2.test.ui.TestMenuScreen;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.ServerContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import java.util.function.Consumer;

/** A player's, a block's and a held item's UI each open with the menu and the screen class they choose. */
@LDLRegisterClient(name = "custom_menu_screen", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class CustomMenuScreenScenario implements UIScenario {

    private static final BlockPos POS = new BlockPos(0, -60, 3);

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(30).tags("container", "screen").requiresWorld(true);
    }

    @Override
    public void define(ScenarioBuilder s) {
        opens(s, "a player's UI", TestMenuScreen.CustomMenu.class, TestMenuScreen.FramedScreen.class,
                sc -> PlayerUIMenuType.openUI(sc.player(), LDLib2.id("ui_menu_screen")));
        opens(s, "a player's UI that chooses nothing", ModularUIContainerMenu.class, ModularUIContainerScreen.class,
                sc -> PlayerUIMenuType.openUI(sc.player(), LDLib2.id("ui_container_input")));

        s.setBlock(POS, TestBlock.BLOCK).awaitClientBlockEntity(POS);
        opens(s, "a block's UI", TestMenuScreen.CustomMenu.class, TestMenuScreen.FramedScreen.class,
                sc -> BlockUIMenuType.openUI(sc.player(), POS));

        s.setHeldItem(new ItemStack(TestItem.ITEM));
        opens(s, "a held item's UI", TestMenuScreen.CustomMenu.class, TestMenuScreen.FramedScreen.class,
                sc -> HeldItemUIMenuType.openUI(sc.player(), InteractionHand.MAIN_HAND));

        s.teardownServer("take the block and the item away", sc -> {
            sc.level().setBlockAndUpdate(POS, Blocks.AIR.defaultBlockState());
            sc.player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
    }

    private static void opens(ScenarioBuilder s, String name, Class<?> menu, Class<?> screen, Consumer<ServerContext> open) {
        s.group(name, g -> g
                .server("open it", open)
                .awaitScreen(ModularUIContainerScreen.class)
                .awaitModularUI()
                .checkEquals("the screen", screen, ctx -> ctx.screen().getClass())
                .checkEquals("the client's menu", menu, ctx -> ctx.requirePlayer().containerMenu.getClass())
                .checkServer("the server's menu", sc -> sc.player().containerMenu.getClass() == menu)
                .closeScreen()
                .waitUntilServer("it is closed", sc -> sc.player().containerMenu == sc.player().inventoryMenu));
    }
}
