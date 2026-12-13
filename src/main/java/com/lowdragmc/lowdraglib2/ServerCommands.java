package com.lowdragmc.lowdraglib2;

import java.util.ArrayList;
import java.util.List;

import com.lowdragmc.lowdraglib2.gui.editor.UIEditor;
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * @author KilaBash
 * @date 2023/2/9
 * @implNote ServerCommands
 */
public class ServerCommands {
	/**
	 * @param selection command requirements must be permission checks, so singleplayer-only commands are left off
	 *                  a dedicated server's tree instead, as vanilla does with {@code /publish}.
	 */
	public static List<LiteralArgumentBuilder<CommandSourceStack>> createServerCommands(Commands.CommandSelection selection) {
        var commands = new ArrayList<LiteralArgumentBuilder<CommandSourceStack>>();
        if (selection != Commands.CommandSelection.DEDICATED) {
            commands.add(Commands.literal("ldlib2_ui_editor")
                    .executes(context -> {
                        // an integrated server opened to LAN still registers it
                        if (!context.getSource().getServer().isSingleplayer()) {
                            context.getSource().sendFailure(Component.literal("This command can only be used in singleplayer"));
                            return 0;
                        }
                        if (context.getSource().getPlayer() == null) return 0;
                        PlayerUIMenuType.openUI(context.getSource().getPlayer(), UIEditor.WINDOW_ID);
                        return 1;
                    }));
        }
        if (LDLib2Registries.MENU_TESTS != null && !LDLib2Registries.MENU_TESTS.values().isEmpty()) {
            commands.add(createMenuTestCommands());
        }
        return commands;
	}

    private static LiteralArgumentBuilder<CommandSourceStack> createMenuTestCommands() {
        var builder = Commands.literal("ldlib2_menu_test");
        if (LDLib2Registries.MENU_TESTS == null) {
            return builder;
        }
        for (var uiTest : LDLib2Registries.MENU_TESTS) {
            builder = builder.then(Commands.literal(uiTest.annotation().name())
                    .executes(context -> {
                        var player = context.getSource().getPlayer();
                        PlayerUIMenuType.openUI(player, LDLib2.id(uiTest.annotation().name()));
                        return 1;
                    }));
        }
        return builder;
    }

}
