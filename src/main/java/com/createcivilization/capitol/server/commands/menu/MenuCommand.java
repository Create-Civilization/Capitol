package com.createcivilization.capitol.server.commands.menu;

import com.createcivilization.capitol.server.networking.ServerPayloadHandler;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

// Opens the per-player Manager GUI; the keybind requests the same snapshot with a packet
public class MenuCommand {

	public static LiteralArgumentBuilder<CommandSourceStack> register() {
		return Commands.literal("menu").executes(MenuCommand::open);
	}

	private static int open(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		if (player == null) return 0;

		PacketDistributor.sendToPlayer(player, ServerPayloadHandler.managerGuiFor(player));
		return 1;
	}
}
