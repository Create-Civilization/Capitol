package com.createcivilization.capitol.server.commands.info;

import com.createcivilization.capitol.common.compat.sable.SableCompat;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.SubClaim;
import com.createcivilization.capitol.common.data.SubClaimProtection;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import com.createcivilization.capitol.common.modules.database.CapitolDatabase;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

public class InfoCommand {

	public static LiteralArgumentBuilder<CommandSourceStack> register() {
		LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal("info")
			.executes(InfoCommand::info);

		if (SableCompat.LOADED) {
			builder.then(Commands.literal("sub_level")
				.executes(InfoCommand::infoSubLevel));
		}
		return builder;
	}

	private static int info(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team chunkOwner = database.getChunkOwner(player.chunkPosition(), player.level());
		MutableComponent msg = chunkOwner == null
			? Component.translatable("commands.capitol.claim.info.unclaimed").withStyle(ChatFormatting.YELLOW)
			: Component.translatable("commands.capitol.claim.info.owner",
				Component.literal(chunkOwner.getName()).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY);

		String dimension = player.level().dimension().location().toString();
		BlockPos pos = player.blockPosition();
		SubClaim subClaim = database.getSubClaimAt(dimension, pos.getX(), pos.getY(), pos.getZ());
		if (subClaim != null) appendSubClaimInfo(msg, context, database, subClaim);

		MutableComponent out = msg;
		context.getSource().sendSuccess(() -> out, false);
		return 1;
	}

	private static void appendSubClaimInfo(MutableComponent msg, CommandContext<CommandSourceStack> context, CapitolDatabase database, SubClaim subClaim) {
		GameProfileCache profileCache = context.getSource().getServer().getProfileCache();
		String owner = subClaim.ownerUuid() == null ? "None"
			: profileCache.get(subClaim.ownerUuid()).map(GameProfile::getName).orElse(subClaim.ownerUuid().toString());
		String bounds = subClaim.minX() + ", " + subClaim.minY() + ", " + subClaim.minZ()
			+ " → " + subClaim.maxX() + ", " + subClaim.maxY() + ", " + subClaim.maxZ();

		StringBuilder permissions = new StringBuilder();
		for (Permission permission : Permission.values()) {
			if (subClaim.hasPermission(permission)) {
				if (permissions.length() > 0) permissions.append(", ");
				permissions.append(permission.name().toLowerCase());
			}
		}
		StringBuilder protections = new StringBuilder();
		for (SubClaimProtection protection : SubClaimProtection.values()) {
			if (subClaim.hasProtection(protection)) {
				if (protections.length() > 0) protections.append(", ");
				protections.append(protection.getKey());
			}
		}

		msg.append(Component.literal("\n"))
			.append(Component.literal(subClaim.name()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
			.append(Component.literal(" (" + subClaim.id() + ")").withStyle(ChatFormatting.DARK_GRAY))
			.append(Component.literal("\n"))
			.append(Component.translatable("commands.capitol.subclaim.info.owner").withStyle(ChatFormatting.GRAY))
			.append(Component.literal(owner).withStyle(ChatFormatting.WHITE))
			.append(Component.literal("\n"))
			.append(Component.translatable("commands.capitol.subclaim.info.bounds").withStyle(ChatFormatting.GRAY))
			.append(Component.literal(bounds).withStyle(ChatFormatting.WHITE))
			.append(Component.literal("\n"))
			.append(Component.translatable("commands.capitol.subclaim.info.permissions").withStyle(ChatFormatting.GRAY))
			.append(Component.literal(permissions.length() > 0 ? permissions.toString() : "None").withStyle(ChatFormatting.WHITE))
			.append(Component.literal("\n"))
			.append(Component.translatable("commands.capitol.subclaim.info.protections").withStyle(ChatFormatting.GRAY))
			.append(Component.literal(protections.length() > 0 ? protections.toString() : "None").withStyle(ChatFormatting.WHITE));
	}

	private static int infoSubLevel(CommandContext<CommandSourceStack> context) {
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		UUID subLevelId = SableCompat.getPlayerSubLevelId(player);
		if (subLevelId == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_sub_level").withStyle(ChatFormatting.RED));
			return 0;
		}

		Team owner = DatabaseManager.database.getSubLevelOwner(subLevelId);
		if (owner == null) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.sub_level.info.unclaimed").withStyle(ChatFormatting.YELLOW), false);
		} else {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.info.owner",
				Component.literal(owner.getName()).withStyle(ChatFormatting.GOLD))
				.withStyle(ChatFormatting.GRAY), false);
		}
		return 1;
	}
}
