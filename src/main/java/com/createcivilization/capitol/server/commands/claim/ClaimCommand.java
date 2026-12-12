package com.createcivilization.capitol.server.commands.claim;

import com.createcivilization.capitol.common.compat.sable.SableCompat;
import com.createcivilization.capitol.common.config.CapitolConfig;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import com.createcivilization.capitol.common.modules.database.CapitolDatabase;
import com.createcivilization.capitol.common.networking.packets.S2CChunkData;
import com.createcivilization.capitol.server.events.AutoClaimEvents;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

import java.util.UUID;

public class ClaimCommand {

	public static LiteralArgumentBuilder<CommandSourceStack> register() {
		LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal("claim")
			.then(Commands.literal("chunk")
				.executes(ClaimCommand::claim));

		builder.then(Commands.literal("auto")
			.executes(ClaimCommand::auto));

		builder.then(Commands.literal("radius")
			.then(Commands.argument("radius", IntegerArgumentType.integer(1, 8))
				.executes(ClaimCommand::claimRadius)));

		if (SableCompat.LOADED) {
			builder.then(Commands.literal("sub_level")
				.executes(ClaimCommand::claimSubLevel));
		}

		return builder;
	}

	private static int claim(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!Permission.CLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team))) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.no_permission").withStyle(ChatFormatting.RED));
			return 0;
		}

		int serverLimit = CapitolConfig.MAX_TEAM_CLAIMS.get();
		int teamLimit = team.getMaxClaims();
		int effectiveLimit = (teamLimit > 0) ? Math.min(serverLimit, teamLimit) : serverLimit;

		if (team.getCurrentClaims() >= effectiveLimit) {
			boolean isServerLimit = (teamLimit <= 0) || (serverLimit <= teamLimit);
			String limitName = isServerLimit ? "server" : "team";
			int limitValue = isServerLimit ? serverLimit : teamLimit;
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.limit_reached", limitName, limitValue).withStyle(ChatFormatting.RED));
			return 0;
		}

		ChunkPos chunkPos = player.chunkPosition();
		Team existingOwner = database.getChunkOwner(chunkPos, player.level());
		if (existingOwner != null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.already_claimed", existingOwner.getName()).withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!database.isChunkAdjacentToOwnClaim(team, chunkPos, player.level())) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.not_adjacent").withStyle(ChatFormatting.RED));
			return 0;
		}

		database.claimChunk(team, chunkPos, player.level());
		S2CChunkData packet = new S2CChunkData(chunkPos.toLong(), team, java.util.Optional.empty());
		PacketDistributor.sendToPlayersTrackingChunk(context.getSource().getLevel(), chunkPos, packet);

		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.success").withStyle(ChatFormatting.GREEN), true);
		return 1;
	}

	private static int claimRadius(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!Permission.CLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team))) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.no_permission").withStyle(ChatFormatting.RED));
			return 0;
		}

		int radius = IntegerArgumentType.getInteger(context, "radius");
		int serverLimit = CapitolConfig.MAX_TEAM_CLAIMS.get();
		int teamLimit = team.getMaxClaims();
		int effectiveLimit = (teamLimit > 0) ? Math.min(serverLimit, teamLimit) : serverLimit;

		ServerLevel level = context.getSource().getLevel();
		ChunkPos center = player.chunkPosition();
		List<ChunkPos> candidates = new ArrayList<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				ChunkPos pos = new ChunkPos(center.x + dx, center.z + dz);
				if (database.getChunkOwner(pos, level) == null) candidates.add(pos);
			}
		}

		int currentClaims = team.getCurrentClaims();
		boolean hasAnyClaim = currentClaims > 0;
		int claimed = 0;
		boolean progress = true;
		while (progress && currentClaims < effectiveLimit) {
			progress = false;
			for (ChunkPos pos : candidates) {
				if (currentClaims >= effectiveLimit) break;
				if (database.getChunkOwner(pos, level) != null) continue;
				boolean claimable = hasAnyClaim
					? hasOwnNeighbor(database, team, pos, level)
					: database.isChunkInCapitolBlockRadius(team, pos, level);
				if (!claimable) continue;
				database.claimChunk(team, pos, level);
				PacketDistributor.sendToPlayersTrackingChunk(level, pos, new S2CChunkData(pos.toLong(), team, java.util.Optional.empty()));
				claimed++;
				currentClaims++;
				hasAnyClaim = true;
				progress = true;
			}
		}

		if (claimed == 0) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.radius.none").withStyle(ChatFormatting.RED));
			return 0;
		}

		int claimedCount = claimed;
		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.radius.success", claimedCount).withStyle(ChatFormatting.GREEN), true);
		if (currentClaims >= effectiveLimit) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.radius.limit").withStyle(ChatFormatting.YELLOW), false);
		}
		return 1;
	}

	private static boolean hasOwnNeighbor(CapitolDatabase database, Team team, ChunkPos pos, Level level) {
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			ChunkPos neighbor = new ChunkPos(pos.x + dir.getStepX(), pos.z + dir.getStepZ());
			Team owner = database.getChunkOwner(neighbor, level);
			if (owner != null && owner.getId().equals(team.getId())) return true;
		}
		return false;
	}

	private static int claimSubLevel(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!Permission.CLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team))) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.no_permission").withStyle(ChatFormatting.RED));
			return 0;
		}

		UUID subLevelId = SableCompat.getPlayerSubLevelId(player);
		if (subLevelId == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_sub_level").withStyle(ChatFormatting.RED));
			return 0;
		}

		Team existingOwner = database.getSubLevelOwner(subLevelId);
		if (existingOwner != null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.sub_level.already_claimed", existingOwner.getName()).withStyle(ChatFormatting.RED));
			return 0;
		}

		database.claimSubLevel(subLevelId, team);
		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.sub_level.success").withStyle(ChatFormatting.GREEN), true);
		return 1;
	}

	private static int auto(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!Permission.CLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team))) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.claim.no_permission").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (AutoClaimEvents.isAutoClaimer(player)) {
			AutoClaimEvents.removeAutoClaimer(player);
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.auto_claiming.stop").withStyle(ChatFormatting.GREEN), true);
		} else {
			AutoClaimEvents.updateAutoClaimer(player);
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.claim.auto_claiming.start").withStyle(ChatFormatting.GREEN), true);
		}
		return 1;
	}
}
