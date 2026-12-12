package com.createcivilization.capitol.server.commands.claim;

import com.createcivilization.capitol.common.compat.sable.SableCompat;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.SubClaim;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import com.createcivilization.capitol.common.modules.database.CapitolDatabase;
import com.createcivilization.capitol.common.networking.packets.S2CChunkRemove;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimRemove;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class UnclaimCommand {

	public static LiteralArgumentBuilder<CommandSourceStack> register() {
		LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal("unclaim")
			.then(Commands.literal("chunk")
				.executes(UnclaimCommand::unclaimChunk))
			.then(Commands.literal("radius")
				.then(Commands.argument("radius", IntegerArgumentType.integer(1, 8))
					.executes(UnclaimCommand::unclaimRadius)));

		if (SableCompat.LOADED) {
			builder.then(Commands.literal("sub_level")
				.executes(UnclaimCommand::unclaimSubLevel));
		}

		return builder;
	}

	private static int unclaimChunk(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!Permission.UNCLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team))) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.no_permission").withStyle(ChatFormatting.RED));
			return 0;
		}

		ChunkPos chunkPos = player.chunkPosition();
		Team owner = database.getChunkOwner(chunkPos, player.level());
		if (owner == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.not_claimed").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!owner.getId().equals(team.getId())) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.not_owner").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (database.wouldOrphanClaims(team, chunkPos, player.level())) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.would_orphan").withStyle(ChatFormatting.RED));
			return 0;
		}

		List<SubClaim> removedSubClaims = database.unclaimChunk(team, chunkPos, player.level());
		S2CChunkRemove packet = new S2CChunkRemove(chunkPos.toLong());
		PacketDistributor.sendToPlayersTrackingChunk(context.getSource().getLevel(), chunkPos, packet);

		for (SubClaim subClaim : removedSubClaims) {
			PacketDistributor.sendToAllPlayers(new S2CSubClaimRemove(subClaim.id()));
		}

		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.unclaim.success",
			Component.literal(team.getName()).withStyle(ChatFormatting.GOLD))
			.withStyle(ChatFormatting.GRAY), true);
		if (!removedSubClaims.isEmpty()) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.sub_claim.removed_on_unclaim", removedSubClaims.size())
				.withStyle(ChatFormatting.RED), true);
		}
		return 1;
	}

	private static int unclaimRadius(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!Permission.UNCLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team))) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.no_permission").withStyle(ChatFormatting.RED));
			return 0;
		}

		int radius = IntegerArgumentType.getInteger(context, "radius");
		ServerLevel level = context.getSource().getLevel();
		ChunkPos center = player.chunkPosition();
		List<ChunkPos> owned = new ArrayList<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				ChunkPos pos = new ChunkPos(center.x + dx, center.z + dz);
				Team owner = database.getChunkOwner(pos, level);
				if (owner != null && owner.getId().equals(team.getId())) owned.add(pos);
			}
		}

		if (owned.isEmpty()) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.radius.none").withStyle(ChatFormatting.RED));
			return 0;
		}

		Set<Long> done = new HashSet<>();
		int removed = 0;
		int removedSubClaims = 0;
		boolean progress = true;
		while (progress) {
			progress = false;
			for (ChunkPos pos : owned) {
				if (done.contains(pos.toLong())) continue;
				if (database.wouldOrphanClaims(team, pos, level)) continue;
				List<SubClaim> subClaims = database.unclaimChunk(team, pos, level);
				PacketDistributor.sendToPlayersTrackingChunk(level, pos, new S2CChunkRemove(pos.toLong()));
				for (SubClaim subClaim : subClaims) {
					PacketDistributor.sendToAllPlayers(new S2CSubClaimRemove(subClaim.id()));
				}
				removedSubClaims += subClaims.size();
				done.add(pos.toLong());
				removed++;
				progress = true;
			}
		}

		int removedCount = removed;
		int keptCount = owned.size() - removed;
		int subClaimCount = removedSubClaims;
		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.unclaim.radius.success", removedCount)
			.withStyle(ChatFormatting.GRAY), true);
		if (keptCount > 0) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.unclaim.radius.blocked", keptCount)
				.withStyle(ChatFormatting.YELLOW), false);
		}
		if (subClaimCount > 0) {
			context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.sub_claim.removed_on_unclaim", subClaimCount)
				.withStyle(ChatFormatting.RED), false);
		}
		return 1;
	}

	private static int unclaimSubLevel(CommandContext<CommandSourceStack> context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.getSource().getPlayer();
		if (player == null) return 0;

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!Permission.UNCLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team))) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.no_permission").withStyle(ChatFormatting.RED));
			return 0;
		}

		UUID subLevelId = SableCompat.getPlayerSubLevelId(player);
		if (subLevelId == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.not_in_sub_level").withStyle(ChatFormatting.RED));
			return 0;
		}

		Team owner = database.getSubLevelOwner(subLevelId);
		if (owner == null) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.sub_level.not_claimed").withStyle(ChatFormatting.RED));
			return 0;
		}

		if (!owner.getId().equals(team.getId())) {
			context.getSource().sendFailure(Component.translatable("commands.capitol.unclaim.sub_level.not_owner").withStyle(ChatFormatting.RED));
			return 0;
		}

		database.removeSubLevel(subLevelId);
		context.getSource().sendSuccess(() -> Component.translatable("commands.capitol.unclaim.sub_level.success",
			Component.literal(team.getName()).withStyle(ChatFormatting.GOLD))
			.withStyle(ChatFormatting.GRAY), true);
		return 1;
	}
}
