package com.createcivilization.capitol.server.commands;

import com.createcivilization.capitol.server.commands.claim.ClaimCommand;
import com.createcivilization.capitol.server.commands.claim.UnclaimCommand;
import com.createcivilization.capitol.server.commands.info.InfoCommand;
import com.createcivilization.capitol.server.commands.invite.InviteCommand;
import com.createcivilization.capitol.server.commands.team.TeamCommand;
import com.createcivilization.capitol.server.commands.war.WarCommand;
import com.createcivilization.capitol.server.commands.help.HelpCommand;
import com.createcivilization.capitol.server.commands.mail.MailCommand;
import com.createcivilization.capitol.server.commands.menu.MenuCommand;
import com.createcivilization.capitol.server.commands.subclaim.SubclaimCommand;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public class CapitolCommands {
	public static void init(IEventBus bus) {
		NeoForge.EVENT_BUS.addListener(CapitolCommands::register);
	}

	private static void register(RegisterCommandsEvent event) {
		CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
		registerCommand(dispatcher, HelpCommand.register());
		registerCommand(dispatcher, InfoCommand.register());
		registerCommand(dispatcher, ClaimCommand.register());
		registerCommand(dispatcher, UnclaimCommand.register());
		registerCommand(dispatcher, TeamCommand.register());
		registerCommand(dispatcher, InviteCommand.register());
		registerCommand(dispatcher, SubclaimCommand.register());
		registerCommand(dispatcher, WarCommand.register());
		registerCommand(dispatcher, MailCommand.register());
		registerCommand(dispatcher, MenuCommand.register());
	}

	private static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher, LiteralArgumentBuilder<CommandSourceStack> command){
		dispatcher.register(Commands.literal("capitol").then(command));
	}
}
