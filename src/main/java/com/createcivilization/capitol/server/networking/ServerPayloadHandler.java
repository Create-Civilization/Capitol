package com.createcivilization.capitol.server.networking;

import com.createcivilization.capitol.common.block.CapitolBlocks;
import com.createcivilization.capitol.common.config.CapitolConfig;
import com.createcivilization.capitol.common.data.CapitolBlockData;
import com.createcivilization.capitol.common.data.CapitolMember;
import com.createcivilization.capitol.common.data.CapitolTier;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.SubClaim;
import com.createcivilization.capitol.common.data.SubClaimProtection;
import com.createcivilization.capitol.common.data.SubClaimSummary;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.data.TeamMember;
import com.createcivilization.capitol.common.data.TeamRole;
import com.createcivilization.capitol.common.item.SubClaimWand;
import com.createcivilization.capitol.common.data.MailTargetKind;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import com.createcivilization.capitol.common.managers.MailManager;
import com.createcivilization.capitol.common.managers.RoleManager;
import com.createcivilization.capitol.common.managers.SubClaimManager;
import com.createcivilization.capitol.common.managers.TeamLifecycleManager;
import com.createcivilization.capitol.common.modules.database.CapitolDatabase;
import com.createcivilization.capitol.common.networking.packets.C2SAssignRole;
import com.createcivilization.capitol.common.networking.packets.C2SChunkRequest;
import com.createcivilization.capitol.common.networking.packets.C2SCreateRole;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteRole;
import com.createcivilization.capitol.common.networking.packets.C2SEditRole;
import com.createcivilization.capitol.common.networking.packets.C2SKickMember;
import com.createcivilization.capitol.common.networking.packets.C2SMoveRole;
import com.createcivilization.capitol.common.networking.packets.C2SSetRolePermissions;
import com.createcivilization.capitol.common.networking.packets.C2STransferLeadership;
import com.createcivilization.capitol.common.networking.packets.C2SLeaveTeam;
import com.createcivilization.capitol.common.networking.packets.C2SRequestDisband;
import com.createcivilization.capitol.common.networking.packets.C2SRespondDisband;
import com.createcivilization.capitol.common.networking.packets.C2SCancelDisband;
import com.createcivilization.capitol.common.networking.packets.C2SCreateSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2STransferSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2SRenameSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2SSetSubClaimPermissions;
import com.createcivilization.capitol.common.networking.packets.C2SSetSubClaimProtections;
import com.createcivilization.capitol.common.networking.packets.C2SRequestSubClaims;
import com.createcivilization.capitol.common.networking.packets.C2SRequestSubClaimDetail;
import com.createcivilization.capitol.common.networking.packets.C2SSetSubClaimPlayerPermission;
import com.createcivilization.capitol.common.networking.packets.C2SAddSubClaimPlayer;
import com.createcivilization.capitol.common.networking.packets.C2SRemoveSubClaimPlayer;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimsPage;
import com.createcivilization.capitol.common.networking.packets.C2SEditTeam;
import com.createcivilization.capitol.common.networking.packets.C2SRequestTeamDirectory;
import com.createcivilization.capitol.common.networking.packets.C2SRevokeInvite;
import com.createcivilization.capitol.common.networking.packets.C2SCreateSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SRenameSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteSubTab;
import com.createcivilization.capitol.common.data.TeamSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SOpenManagerGui;
import com.createcivilization.capitol.common.networking.packets.S2COpenManagerGui;
import com.createcivilization.capitol.common.managers.TeamDirectoryManager;
import com.createcivilization.capitol.common.networking.packets.C2SDamageWand;
import com.createcivilization.capitol.common.networking.packets.C2SClaimChunk;
import com.createcivilization.capitol.common.networking.packets.C2SInvitePlayer;
import com.createcivilization.capitol.common.networking.packets.C2SMailAction;
import com.createcivilization.capitol.common.networking.packets.C2SOpenMail;
import com.createcivilization.capitol.common.networking.packets.C2SRequestInbox;
import com.createcivilization.capitol.common.networking.packets.C2SSendMail;
import com.createcivilization.capitol.common.networking.packets.C2SNameCapitolBlock;
import com.createcivilization.capitol.common.networking.packets.C2SCancelCapitolBlockNaming;
import com.createcivilization.capitol.common.networking.packets.C2SSetCapitolBlockMayor;
import com.createcivilization.capitol.common.networking.packets.C2STeamChat;
import com.createcivilization.capitol.common.networking.packets.C2SUnclaimChunk;
import com.createcivilization.capitol.common.networking.packets.C2SUpgradeCapitolBlock;
import com.createcivilization.capitol.common.networking.packets.S2CActionResult;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimData;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimRemove;
import com.createcivilization.capitol.common.networking.packets.S2CChunkData;
import com.createcivilization.capitol.common.networking.packets.S2CMailBody;
import com.createcivilization.capitol.common.networking.packets.S2CMailUnread;
import com.createcivilization.capitol.common.networking.packets.S2CChunkRemove;
import com.createcivilization.capitol.common.networking.packets.S2COpenCapitolNamingScreen;
import com.createcivilization.capitol.common.networking.packets.S2COpenCapitolScreen;
import com.createcivilization.capitol.common.networking.packets.S2CSyncWars;
import com.createcivilization.capitol.common.networking.packets.C2SDeclareWar;
import com.createcivilization.capitol.common.networking.packets.C2SEndWar;
import com.createcivilization.capitol.common.data.War;
import com.createcivilization.capitol.common.events.WarEvent;
import com.createcivilization.capitol.server.events.WarTakeoverEvents;
import com.createcivilization.capitol.server.invites.InviteHandler;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class ServerPayloadHandler {

	public static void handleChunkRequest(final C2SChunkRequest request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		ChunkPos chunkPos = new ChunkPos(request.packedChunkPos());
		Team team = database.getChunkOwner(chunkPos, context.player().level());
		if (team == null) {
			S2CChunkRemove packet = new S2CChunkRemove(request.packedChunkPos());
			PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) context.player().level(), chunkPos, packet);
			return;
		}
		S2CChunkData packet = new S2CChunkData(
			request.packedChunkPos(),
			team,
			Optional.ofNullable(database.getCapitolBlockIdForChunk(chunkPos, context.player().level()))
		);
		PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) context.player().level(), chunkPos, packet);

		String dimension = context.player().level().dimension().location().toString();
		for (SubClaim subClaim : database.getSubClaimsInChunk(dimension, chunkPos.x, chunkPos.z)) {
			PacketDistributor.sendToPlayer((ServerPlayer) context.player(), new S2CSubClaimData(
				subClaim.id(), subClaim.dimension(),
				subClaim.minX(), subClaim.minY(), subClaim.minZ(),
				subClaim.maxX(), subClaim.maxY(), subClaim.maxZ()
			));
		}
	}

	private static String blockName(CapitolBlockData data) {
		return data.name() == null ? ("block #" + data.id()) : data.name();
	}

	// true when any requested chunk sits inside a block this player runs
	private static boolean isMayorOfAny(Player player, Team team, long[] packedChunks) {
		CapitolDatabase database = DatabaseManager.database;
		for (long packed : packedChunks) {
			if (database.getMayorBlockAt(player.getUUID(), new ChunkPos(packed), player.level(), team) != null) return true;
		}
		return false;
	}

	// optional per-tier cap; off unless enforceCapitolTierClaimLimits is enabled
	private static boolean tierCapReached(CapitolDatabase database, long capitolBlockId, Level level) {
		if (!CapitolConfig.ENFORCE_CAPITOL_TIER_CLAIM_LIMITS.get()) return false;
		CapitolBlockData data = database.getCapitolBlockById(capitolBlockId);
		if (data == null || data.tier() == null) return false;
		int max = data.tier().maxClaims();
		if (max <= 0) return false;
		return database.countChunksForCapitolBlock(capitolBlockId, level.dimension().location().toString()) >= max;
	}

	private static boolean isOutsideClaimRadius(Player player, ChunkPos targetChunk) {
		int claimRadius = CapitolConfig.CLAIM_RADIUS.get();
		if (claimRadius <= 0) return false;
		ChunkPos playerChunk = player.chunkPosition();
		return Math.abs(playerChunk.x - targetChunk.x) > claimRadius
			|| Math.abs(playerChunk.z - targetChunk.z) > claimRadius;
	}

	public static void handleClaimChunk(final C2SClaimChunk request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			player.displayClientMessage(Component.literal("You are not in any team").withStyle(ChatFormatting.RED), false);
			return;
		}

		boolean globalClaim = Permission.CLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team));
		// a mayor may still claim inside their own block's area
		if (!globalClaim && !isMayorOfAny(player, team, request.packedChunkPositions())) {
			player.displayClientMessage(Component.translatable("commands.capitol.claim.no_permission").withStyle(ChatFormatting.RED), false);
			return;
		}

		int serverLimit = CapitolConfig.MAX_TEAM_CLAIMS.get();
		int teamLimit = team.getMaxClaims();
		int effectiveLimit = (teamLimit > 0) ? Math.min(serverLimit, teamLimit) : serverLimit;
		int remaining = Math.max(0, effectiveLimit - team.getCurrentClaims());
		if (remaining <= 0) {
			boolean isServerLimit = (teamLimit <= 0) || (serverLimit <= teamLimit);
			String limitName = isServerLimit ? "server" : "team";
			int limitValue = isServerLimit ? serverLimit : teamLimit;
			player.displayClientMessage(Component.literal("Your team has reached the " + limitName + " claim limit (" + limitValue + ")").withStyle(ChatFormatting.RED), false);
			return;
		}

		int claimed = 0;
		boolean skippedAdjacent = false;
		long[] packed = request.packedChunkPositions();

		// Multi-chunk claims (like a JourneyMap rectangle) count as one connected group:
		// a chunk is claimable if it touches our territory, or another chunk in the
		// selection that does. Teams with no claims yet have to start inside a
		// capitol block's claim area.
		Set<Long> batchChunks = new HashSet<>();
		for (long packedPos : packed) {
			batchChunks.add(packedPos);
		}

		Set<Long> claimable = new HashSet<>();
		Deque<Long> frontier = new ArrayDeque<>();
		for (long packedPos : batchChunks) {
			ChunkPos chunkPos = new ChunkPos(packedPos);
			boolean adjacent;
			if (team.getCurrentClaims() <= 0) {
				adjacent = database.isChunkInCapitolBlockRadius(team, chunkPos, player.level());
			} else {
				adjacent = false;
				for (Direction dir : Direction.Plane.HORIZONTAL) {
					ChunkPos neighbor = new ChunkPos(chunkPos.x + dir.getStepX(), chunkPos.z + dir.getStepZ());
					Team owner = database.getChunkOwner(neighbor, player.level());
					if (owner != null && owner.getId().equals(team.getId())) {
						adjacent = true;
						break;
					}
				}
			}
			if (!adjacent) continue;
			claimable.add(packedPos);
			frontier.add(packedPos);
		}
		while (!frontier.isEmpty()) {
			long packedPos = frontier.poll();
			ChunkPos chunkPos = new ChunkPos(packedPos);
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				long neighborPacked = ChunkPos.asLong(chunkPos.x + dir.getStepX(), chunkPos.z + dir.getStepZ());
				if (batchChunks.contains(neighborPacked) && !claimable.contains(neighborPacked)) {
					claimable.add(neighborPacked);
					frontier.add(neighborPacked);
				}
			}
		}

		for (long packedPos : packed) {
			if (claimed >= remaining) break;

			ChunkPos chunkPos = new ChunkPos(packedPos);
			if (isOutsideClaimRadius(player, chunkPos)) continue;

			// a mayor-claimed chunk belongs to their block
			Long mayorBlock = null;
			if (!globalClaim) {
				mayorBlock = database.getMayorBlockAt(player.getUUID(), chunkPos, player.level(), team);
				if (mayorBlock == null) continue;
				if (tierCapReached(database, mayorBlock, player.level())) continue;
			}

			Team existingOwner = database.getChunkOwner(chunkPos, player.level());
			if (existingOwner != null) continue;

			if (!claimable.contains(packedPos)) {
				skippedAdjacent = true;
				continue;
			}

			database.claimChunk(team, chunkPos, player.level(), mayorBlock);
			S2CChunkData packet = new S2CChunkData(chunkPos.toLong(), team, Optional.ofNullable(mayorBlock));
			PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) player.level(), chunkPos, packet);
			claimed++;
		}

		player.displayClientMessage(Component.literal("Claimed " + claimed + " chunk(s)").withStyle(ChatFormatting.GREEN), false);
		if (claimed == 0 && skippedAdjacent) {
			if (database.getTeamCapitolBlocks(team, player.level().dimension().location().toString()).isEmpty()) {
				player.displayClientMessage(Component.literal("Your team needs a Capitol Block before you can claim chunks").withStyle(ChatFormatting.RED), false);
			} else {
				player.displayClientMessage(Component.translatable("commands.capitol.claim.not_adjacent").withStyle(ChatFormatting.RED), false);
			}
		}
	}

	public static void handleUnclaimChunk(final C2SUnclaimChunk request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			player.displayClientMessage(Component.literal("You are not in any team").withStyle(ChatFormatting.RED), false);
			return;
		}

		boolean globalUnclaim = Permission.UNCLAIM_CHUNKS.hasPermission(database.getPlayerPermission(player, team));

		int unclaimed = 0;
		// de-duplicated across chunks: one sub-claim can touch several unclaimed chunks
		Map<UUID, SubClaim> removedSubClaims = new LinkedHashMap<>();
		long[] packed = request.packedChunkPositions();
		for (long packedPos : packed) {
			ChunkPos chunkPos = new ChunkPos(packedPos);
			if (isOutsideClaimRadius(player, chunkPos)) continue;

			Team existingOwner = database.getChunkOwner(chunkPos, player.level());
			if (existingOwner == null) continue;
			if (!existingOwner.getId().equals(team.getId())) continue;

			// without the global permission a mayor may only unclaim their own block's chunks
			if (!globalUnclaim && database.getMayorBlockAt(player.getUUID(), chunkPos, player.level(), team) == null) {
				continue;
			}

			for (SubClaim subClaim : database.unclaimChunk(team, chunkPos, player.level())) {
				removedSubClaims.putIfAbsent(subClaim.id(), subClaim);
			}
			S2CChunkRemove packet = new S2CChunkRemove(chunkPos.toLong());
			PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) player.level(), chunkPos, packet);
			unclaimed++;
		}

		player.displayClientMessage(Component.literal("Unclaimed " + unclaimed + " chunk(s)").withStyle(ChatFormatting.GREEN), false);

		for (SubClaim subClaim : removedSubClaims.values()) {
			PacketDistributor.sendToAllPlayers(new S2CSubClaimRemove(subClaim.id()));
		}
		if (!removedSubClaims.isEmpty()) {
			player.displayClientMessage(Component.translatable("commands.capitol.sub_claim.removed_on_unclaim", removedSubClaims.size()).withStyle(ChatFormatting.RED), false);
		}
	}

	public static void handleDamageWand(C2SDamageWand packet, IPayloadContext context) {
    context.enqueueWork(() -> {
        ServerPlayer player = (ServerPlayer) context.player();
        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof SubClaimWand) {
            held.hurtAndBreak(1, (ServerLevel) player.level(),
                player, item -> {});
        }
    });
	}

	public static void handleCreateSubClaim(final C2SCreateSubClaim packet, final IPayloadContext context) {
		context.enqueueWork(() -> {
			ServerPlayer player = (ServerPlayer) context.player();
			CapitolDatabase database = DatabaseManager.database;

			Team team = database.getPlayerTeam(player);
			if (team == null) return;

			// permission + per-player cap both live in SubClaimManager
			RoleManager.Check created = SubClaimManager.canCreate(player, team);
			if (!created.ok()) {
				player.displayClientMessage(Component.translatable(created.langKey(), created.args()).withStyle(ChatFormatting.RED), false);
				return;
			}

			if (packet.name().isBlank()) return;

			// the client's naming screen caps input at 32 chars; enforce it server-side too
			if (packet.name().length() > 32) {
				player.displayClientMessage(Component.translatable("commands.capitol.sub_claim.name_too_long", 32).withStyle(ChatFormatting.RED), false);
				return;
			}

			// Normalise corners server-side so min is always <= max
			int minX = Math.min(packet.minX(), packet.maxX());
			int minY = Math.min(packet.minY(), packet.maxY());
			int minZ = Math.min(packet.minZ(), packet.maxZ());
			int maxX = Math.max(packet.minX(), packet.maxX());
			int maxY = Math.max(packet.minY(), packet.maxY());
			int maxZ = Math.max(packet.minZ(), packet.maxZ());

			String dimension = packet.dimension();
			if (!dimension.equals(player.level().dimension().location().toString())) {
				player.displayClientMessage(Component.translatable("commands.capitol.sub_claim.outside_claim").withStyle(ChatFormatting.RED), false);
				return;
			}

			// a player cannot have two sub-claims with the same name
			for (SubClaim owned : database.getSubClaimsOwnedBy(player.getUUID())) {
				if (owned.name().equalsIgnoreCase(packet.name())) {
					player.displayClientMessage(Component.translatable("commands.capitol.sub_claim.name_exists", packet.name()).withStyle(ChatFormatting.RED), false);
					return;
				}
			}

			// every chunk the sub-claim touches must be claimed by the player's team
			int minChunkX = Math.floorDiv(minX, 16);
			int maxChunkX = Math.floorDiv(maxX, 16);
			int minChunkZ = Math.floorDiv(minZ, 16);
			int maxChunkZ = Math.floorDiv(maxZ, 16);
			for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
				for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
					Team chunkOwner = database.getChunkOwner(new ChunkPos(chunkX, chunkZ), player.level());
					if (chunkOwner == null || !chunkOwner.getId().equals(team.getId())) {
						player.displayClientMessage(Component.translatable("commands.capitol.sub_claim.outside_claim").withStyle(ChatFormatting.RED), false);
						return;
					}
				}
			}

			// no sub-claim on the server may overlap this one
			for (SubClaim existing : database.getAllSubClaims()) {
				if (!existing.dimension().equals(dimension)) continue;
				if (existing.minX() <= maxX && existing.maxX() >= minX
					&& existing.minY() <= maxY && existing.maxY() >= minY
					&& existing.minZ() <= maxZ && existing.maxZ() >= minZ) {
					player.displayClientMessage(Component.translatable("commands.capitol.sub_claim.overlaps").withStyle(ChatFormatting.RED), false);
					return;
				}
			}

			SubClaim subClaim = new SubClaim(
				UUID.randomUUID(),
				team.getId(),
				packet.name(),
				dimension,
				minX, minY, minZ,
				maxX, maxY, maxZ,
				player.getUUID(),
				// members start with the baseline member permissions, narrowed to what a sub-claim may grant
				TeamRole.memberPermissions() & Permission.subClaimMask(),
				SubClaimProtection.configDefaults()
			);

			database.addSubClaim(subClaim);

			ItemStack held = player.getMainHandItem();
			if (held.getItem() instanceof SubClaimWand) {
				held.hurtAndBreak(1, (ServerLevel) player.level(), player, item -> {});
			}

			S2CSubClaimData subClaimPacket = new S2CSubClaimData(
				subClaim.id(), subClaim.dimension(),
				subClaim.minX(), subClaim.minY(), subClaim.minZ(),
				subClaim.maxX(), subClaim.maxY(), subClaim.maxZ()
			);
			for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
				for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
					PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) player.level(), new ChunkPos(chunkX, chunkZ), subClaimPacket);
				}
			}

			player.displayClientMessage(Component.translatable("commands.capitol.sub_claim.created", packet.name()), false);
		});
	}

	public static void handleInvitePlayer(final C2SInvitePlayer request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			player.displayClientMessage(Component.translatable("commands.capitol.not_in_team_error").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (!Permission.INVITE_MEMBERS.hasPermission(database.getPlayerPermission(player, team))) {
			player.displayClientMessage(Component.translatable("commands.capitol.team.invite.no_permission").withStyle(ChatFormatting.RED), false);
			return;
		}

		ServerPlayer playerToInvite = player.getServer() == null ? null : player.getServer().getPlayerList().getPlayerByName(request.playerName());
		if (playerToInvite == null) {
			player.displayClientMessage(Component.translatable("commands.capitol.team.invite.invalid_player").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (database.getPlayerTeam(playerToInvite) != null) {
			player.displayClientMessage(Component.translatable("commands.capitol.team.invite.target_in_team").withStyle(ChatFormatting.RED), false);
			return;
		}

		InviteHandler.addInvite(playerToInvite, team);
		player.displayClientMessage(Component.translatable("commands.capitol.team.invite.success",
			Component.literal(playerToInvite.getName().getString()).withStyle(ChatFormatting.WHITE))
			.withStyle(ChatFormatting.GRAY), false);
		TeamDirectoryManager.broadcast(team);
	}

	// the naming screen confirmed: register the block (name is globally unique)
	// and claim/take over its chunks, same as placement used to do
	public static void handleNameCapitolBlock(final C2SNameCapitolBlock request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();
		String dimension = player.level().dimension().location().toString();

		// dont trust the client's pos: it must be a capitol block this player just placed
		if (!PendingCapitolBlock.matches(player.getUUID(), request.pos(), dimension)
			|| !player.level().getBlockState(request.pos()).is(CapitolBlocks.CAPITOL_BLOCK.get())
			|| !player.blockPosition().closerThan(request.pos(), 8.0)) {
			player.displayClientMessage(Component.translatable("commands.capitol.capitol_block.invalid_naming").withStyle(ChatFormatting.RED), false);
			return;
		}

		Team team = database.getPlayerTeam(player);
		if (team == null || !team.getId().equals(request.teamId())) {
			// left the team between placing and naming: drop the block
			removeUnregisteredBlock(player, request.pos());
			PendingCapitolBlock.clear(player.getUUID());
			player.displayClientMessage(Component.literal("You are no longer in that team, block removed").withStyle(ChatFormatting.RED), false);
			return;
		}

		String name = request.name().trim();
		if (name.isBlank() || name.length() > 32) {
			reopenNamingScreen(player, request.pos(), request.teamId());
			return;
		}

		if (database.getCapitolBlock(request.pos(), dimension) != null) {
			// already registered (double confirm or whatever), just show the book
			PendingCapitolBlock.clear(player.getUUID());
			reopenBook(player, request.pos(), dimension);
			return;
		}

		if (database.capitolBlockNameExists(name)) {
			player.displayClientMessage(Component.literal("That name is already taken").withStyle(ChatFormatting.RED), false);
			reopenNamingScreen(player, request.pos(), request.teamId());
			return;
		}

		boolean isCapital = !database.teamHasCapital(team);
		CapitolTier tier = isCapital ? null : CapitolTier.VILLAGE;
		long capitolBlockId = database.addCapitolBlock(
			team, request.pos(), dimension, isCapital, tier, name, database.getTeamLeader(team)
		);

		if (isCapital) {
			// the Capital grabs everything around it on placement
			ChunkPos centerChunk = new ChunkPos(request.pos());
			int claimed = 0;
			for (int dx = -CapitolBlockData.CAPITAL_CLAIM_RADIUS; dx <= CapitolBlockData.CAPITAL_CLAIM_RADIUS; dx++) {
				for (int dz = -CapitolBlockData.CAPITAL_CLAIM_RADIUS; dz <= CapitolBlockData.CAPITAL_CLAIM_RADIUS; dz++) {
					ChunkPos chunkPos = new ChunkPos(centerChunk.x + dx, centerChunk.z + dz);

					// skip if already claimed by anyone
					if (database.getChunkOwner(chunkPos, player.level()) != null) continue;

					database.claimChunk(team, chunkPos, player.level(), capitolBlockId);
					S2CChunkData packet = new S2CChunkData(chunkPos.toLong(), team, Optional.of(capitolBlockId));
					PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) player.level(), chunkPos, packet);
					claimed++;
				}
			}
			player.displayClientMessage(
				Component.literal("Capitol Block '" + name + "' placed! This block is now your team's Capital. Claimed " + claimed + " chunks around it.")
					.withStyle(ChatFormatting.GREEN), false);
		} else {
			// extra blocks don't claim new stuff, they just take over
			// the team's already-claimed chunks in a 5x5 around them
			List<ChunkPos> transferred = database.transferClaimedChunksToCapitolBlock(
				team, player.level(), request.pos(), capitolBlockId, CapitolBlockData.ADDITIONAL_CLAIM_RADIUS
			);
			for (ChunkPos chunkPos : transferred) {
				S2CChunkData packet = new S2CChunkData(chunkPos.toLong(), team, Optional.of(capitolBlockId));
				PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) player.level(), chunkPos, packet);
			}
			player.displayClientMessage(
				Component.literal("Capitol Block '" + name + "' placed! This block is now a Village, controlling " + transferred.size() + " claimed chunk(s).")
					.withStyle(ChatFormatting.GREEN), false);
		}
		PendingCapitolBlock.clear(player.getUUID());
	}

	// the player closed the naming screen without confirming: remove the block + refund it
	public static void handleCancelCapitolBlockNaming(final C2SCancelCapitolBlockNaming request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team team = database.getPlayerTeam(player);
		if (team == null || !team.getId().equals(request.teamId())) return;

		String dimension = player.level().dimension().location().toString();
		// only act on the block this player actually placed and is still naming
		if (!PendingCapitolBlock.matches(player.getUUID(), request.pos(), dimension)) return;

		if (!player.level().getBlockState(request.pos()).is(CapitolBlocks.CAPITOL_BLOCK.get())
			|| database.getCapitolBlock(request.pos(), dimension) != null) {
			PendingCapitolBlock.clear(player.getUUID());
			return;
		}

		removeUnregisteredBlock(player, request.pos());
		PendingCapitolBlock.clear(player.getUUID());
	}

	public static void handleSetCapitolBlockMayor(final C2SSetCapitolBlockMayor request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			player.displayClientMessage(Component.literal("You are not in a team").withStyle(ChatFormatting.RED), false);
			return;
		}

		String dimension = player.level().dimension().location().toString();
		CapitolBlockData data = database.getCapitolBlock(request.pos(), dimension);
		if (data == null) {
			player.displayClientMessage(Component.literal("There is no Capitol Block at that position").withStyle(ChatFormatting.RED), false);
			return;
		}
		if (!data.teamId().equals(team.getId())) {
			player.displayClientMessage(Component.literal("That Capitol Block does not belong to your team").withStyle(ChatFormatting.RED), false);
			return;
		}
		if (data.capital()) {
			player.displayClientMessage(Component.literal("The Capital's mayor is always the team leader").withStyle(ChatFormatting.RED), false);
			return;
		}
		if (!Permission.ASSIGN_MAYORS.hasPermission(database.getPlayerPermission(player, team))) {
			player.displayClientMessage(Component.translatable("commands.capitol.capitol_block.no_assign_mayors").withStyle(ChatFormatting.RED), false);
			return;
		}

		boolean isMember = database.getTeamMembers(team).stream()
			.anyMatch(member -> member.playerUUID().equals(request.mayorUuid()));
		if (!isMember) {
			player.displayClientMessage(Component.literal("That player is not in your team").withStyle(ChatFormatting.RED), false);
			return;
		}

		database.setCapitolBlockMayor(data.id(), request.mayorUuid());
		if (request.mayorUuid() != null) {
			MailManager.sendSystemMail(request.mayorUuid(),
				Component.translatable("commands.capitol.mail.system.mayor.subject").getString(),
				Component.translatable("commands.capitol.mail.system.mayor.body", blockName(data)).getString());
		}
		player.displayClientMessage(Component.literal("Mayor assigned").withStyle(ChatFormatting.GREEN), false);

		// reopen the book so the new mayor shows
		reopenBook(player, request.pos(), dimension);
	}

	public static void handleUpgradeCapitolBlock(final C2SUpgradeCapitolBlock request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			player.displayClientMessage(Component.literal("You are not in a team").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (!Permission.MANAGE_CAPITOL_BLOCKS.hasPermission(database.getPlayerPermission(player, team))) {
			player.displayClientMessage(Component.literal("You do not have permission to upgrade Capitol Blocks").withStyle(ChatFormatting.RED), false);
			return;
		}

		String dimension = player.level().dimension().location().toString();
		CapitolBlockData data = database.getCapitolBlock(request.pos(), dimension);
		if (data == null) {
			player.displayClientMessage(Component.literal("There is no Capitol Block at that position").withStyle(ChatFormatting.RED), false);
			return;
		}
		if (!data.teamId().equals(team.getId())) {
			player.displayClientMessage(Component.literal("That Capitol Block does not belong to your team").withStyle(ChatFormatting.RED), false);
			return;
		}
		if (data.capital()) {
			player.displayClientMessage(Component.literal("The Capital cannot be upgraded").withStyle(ChatFormatting.RED), false);
			return;
		}

		CapitolTier next = data.tier() == null ? null : data.tier().upgraded();
		if (next == null) {
			player.displayClientMessage(Component.literal("This Capitol Block is already at its maximum tier").withStyle(ChatFormatting.RED), false);
			return;
		}

		database.setCapitolBlockTier(data.id(), next);
		player.displayClientMessage(
			Component.literal("Capitol Block upgraded to " + next + "! Max claims: " + next.maxClaims() + ". Upkeep: " + next.upkeep() + ".")
				.withStyle(ChatFormatting.GREEN), false);

		// reopen the book so the new tier shows
		reopenBook(player, request.pos(), dimension);
	}

	public static void handleTeamChat(final C2STeamChat request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team team = database.getPlayerTeam(player);
		if (team == null) {
			player.displayClientMessage(
				Component.literal("You are not in a team").withStyle(ChatFormatting.RED),
				false
			);
			return;
		}

		// getRGB() returns ARGB; mask off the alpha channel so TextColor.fromRgb gets a plain 24-bit RGB value
		int rgb = team.getColor().getRGB() & 0xFFFFFF;

		Component message = Component.empty()
			.append(Component.literal("[" + team.getName() + "] ")
				.withStyle(s -> s.withColor(TextColor.fromRgb(rgb))))
			.append(Component.literal("<" + player.getName().getString() + "> ")
				.withStyle(ChatFormatting.WHITE))
			.append(Component.literal(request.message())
				.withStyle(ChatFormatting.WHITE));

		for (TeamMember member : database.getTeamMembers(team)) {
			ServerPlayer online = context.player().getServer()
				.getPlayerList()
				.getPlayer(member.playerUUID());
			if (online != null) {
				online.sendSystemMessage(message);
			}
		}
	}

	public static void handleDeclareWar(final C2SDeclareWar request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team declaring = database.getPlayerTeam(player);
		if (declaring == null) {
			player.displayClientMessage(Component.literal("You are not in any team").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (!Permission.DECLARE_WAR.hasPermission(database.getPlayerPermission(player, declaring))) {
			player.displayClientMessage(Component.literal("You do not have permission to declare war").withStyle(ChatFormatting.RED), false);
			return;
		}

		Team receiving = database.getTeamByName(request.receivingTeamName());
		if (receiving == null) {
			player.displayClientMessage(Component.literal("There is no team called \"" + request.receivingTeamName() + "\"").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (receiving.getId().equals(declaring.getId())) {
			player.displayClientMessage(Component.literal("You cannot declare war on your own team").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (database.warExists(declaring.getId(), receiving.getId())) {
			player.displayClientMessage(Component.literal("Your team is already at war with \"" + receiving.getName() + "\"").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (!database.addWar(declaring, receiving)) return;

		War war = database.getWar(declaring.getId(), receiving.getId());
		if (war != null) NeoForge.EVENT_BUS.post(new WarEvent.WarCreatedEvent(war));
		broadcastWars();

		player.displayClientMessage(
			Component.literal("Successfully declared war on \"" + receiving.getName() + "\"").withStyle(ChatFormatting.GREEN),
			true
		);
	}

	public static void handleEndWar(final C2SEndWar request, final IPayloadContext context) {
		CapitolDatabase database = DatabaseManager.database;
		Player player = context.player();

		Team declaring = database.getPlayerTeam(player);
		if (declaring == null) {
			player.displayClientMessage(Component.literal("You are not in any team").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (!declaring.getId().equals(request.declaringTeamId())) {
			player.displayClientMessage(Component.literal("Only the declaring team can end this war").withStyle(ChatFormatting.RED), false);
			return;
		}

		if (!Permission.DECLARE_WAR.hasPermission(database.getPlayerPermission(player, declaring))) {
			player.displayClientMessage(Component.literal("You do not have permission to end wars").withStyle(ChatFormatting.RED), false);
			return;
		}

		War war = database.getWar(request.declaringTeamId(), request.receivingTeamId());
		if (war == null) {
			player.displayClientMessage(Component.literal("That war no longer exists").withStyle(ChatFormatting.RED), false);
			return;
		}

		database.removeWar(request.declaringTeamId(), request.receivingTeamId());
		WarTakeoverEvents.clearWarState(war);

		broadcastWars();

		player.displayClientMessage(
			Component.literal("War successfully ended").withStyle(ChatFormatting.GREEN),
			true
		);
	}

	// re-sends the full war list to every connected player
	public static void broadcastWars() {
		PacketDistributor.sendToAllPlayers(new S2CSyncWars(DatabaseManager.database.getAllWars()));
	}
	

	public static void handleCreateRole(final C2SCreateRole request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		RoleManager.Check result = RoleManager.createRole(player, team, request.name(), request.color(), request.permissions());
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleEditRole(final C2SEditRole request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		TeamRole role = DatabaseManager.database.getRole(team, request.roleId());
		RoleManager.Check result = RoleManager.updateRole(player, team, role,
			request.hasName() ? request.name() : null,
			request.hasColor() ? request.color() : null,
			null,
			request.hasFlags() ? request.flags() : null);
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleSetRolePermissions(final C2SSetRolePermissions request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		TeamRole role = DatabaseManager.database.getRole(team, request.roleId());
		RoleManager.Check result = RoleManager.setRolePermissions(player, team, role, request.permissions());
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleDeleteRole(final C2SDeleteRole request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		TeamRole role = DatabaseManager.database.getRole(team, request.roleId());
		RoleManager.Check result = RoleManager.deleteRole(player, team, role);
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleMoveRole(final C2SMoveRole request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		TeamRole role = DatabaseManager.database.getRole(team, request.roleId());
		RoleManager.Check result = RoleManager.moveRole(player, team, role, request.delta());
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleAssignRole(final C2SAssignRole request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		TeamRole role = DatabaseManager.database.getRole(team, request.roleId());
		RoleManager.Check result = request.add()
			? RoleManager.assignRole(player, team, role, request.target())
			: RoleManager.unassignRole(player, team, role, request.target());
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleKickMember(final C2SKickMember request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		RoleManager.Check result = RoleManager.kick(player, team, request.target());
		if (result.ok()) {
			InviteHandler.clearInvites(request.target());
			ServerPlayer online = player.getServer() == null ? null : player.getServer().getPlayerList().getPlayer(request.target());
			if (online != null) {
				online.sendSystemMessage(Component.translatable("commands.capitol.team.kick.notify",
					Component.literal(team.getName()).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.RED));
			}
		}
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	// leadership / disband from the Manager GUI

	public static void handleTransferLeadership(final C2STransferLeadership request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		RoleManager.Check result = TeamLifecycleManager.transferLeadership(player, team, request.target());
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleLeaveTeam(final C2SLeaveTeam request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		RoleManager.Check result = TeamLifecycleManager.leaveTeam(player, team,
			request.hasLeader() ? request.newLeader() : null);
		sendAction(player, result);
	}

	public static void handleRequestDisband(final C2SRequestDisband request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		RoleManager.Check allowed = TeamLifecycleManager.canStartDisband(player, team);
		if (!allowed.ok()) {
			sendAction(player, allowed);
			return;
		}

		if (TeamLifecycleManager.hasApprovers(team, player.getUUID())) {
			TeamLifecycleManager.startDisbandRequest(player, team);
			sendAction(player, RoleManager.Check.allow());
			TeamDirectoryManager.broadcast(team);
			return;
		}

		// no approvers: the GUI must confirm by typing the team name
		if (!request.confirmName().equals(team.getName())) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.team.disband.needs_confirm"));
			return;
		}
		TeamLifecycleManager.finalizeDisband(team);
		sendAction(player, RoleManager.Check.allow());
	}

	public static void handleRespondDisband(final C2SRespondDisband request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		RoleManager.Check result = TeamLifecycleManager.respondDisband(player, team, request.approve());
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	public static void handleCancelDisband(final C2SCancelDisband request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		RoleManager.Check result = TeamLifecycleManager.cancelDisband(player, team);
		sendAction(player, result);
		if (result.ok()) TeamDirectoryManager.broadcast(team);
	}

	// --- mail ---

	public static void handleSendMail(final C2SSendMail request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}

		MailTargetKind kind = MailTargetKind.fromName(request.targetKind());
		UUID externalTeamId = null;
		if (kind == MailTargetKind.EXTERNAL) {
			Team targetTeam = DatabaseManager.database.getTeamByName(request.externalTeamName());
			if (targetTeam == null) {
				sendAction(player, RoleManager.Check.deny("commands.capitol.mail.external_not_found"));
				return;
			}
			externalTeamId = targetTeam.getId();
		}

		MailManager.Target target = new MailManager.Target(
			new HashSet<>(request.recipients()),
			new HashSet<>(request.roleIds()),
			kind == MailTargetKind.WHOLE_TEAM,
			externalTeamId);
		sendAction(player, MailManager.send(player, team, target, request.subject(), request.body()));
	}

	public static void handleRequestInbox(final C2SRequestInbox request, final IPayloadContext context) {
		Player player = context.player();
		if (!RequestThrottle.allow(player.getUUID())) return;
		PacketDistributor.sendToPlayer((ServerPlayer) player, MailManager.buildPage(player, request.box(), request.page()));
	}

	public static void handleOpenMail(final C2SOpenMail request, final IPayloadContext context) {
		Player player = context.player();
		S2CMailBody body = MailManager.open(player, request.id());
		if (body == null) return;
		PacketDistributor.sendToPlayer((ServerPlayer) player, body);
		pushUnread(player);
	}

	public static void handleMailAction(final C2SMailAction request, final IPayloadContext context) {
		Player player = context.player();
		MailManager.applyAction(player, request.id(), request.action());
		pushUnread(player);
	}

	private static void pushUnread(Player player) {
		PacketDistributor.sendToPlayer((ServerPlayer) player,
			new S2CMailUnread(DatabaseManager.database.countUnreadMail(player.getUUID())));
	}

	//sub-claim ownership / directory

	public static void handleTransferSubClaim(final C2STransferSubClaim request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		sendAction(player, SubClaimManager.transfer(player, team, subClaim, request.newOwner()));
	}

	public static void handleDeleteSubClaim(final C2SDeleteSubClaim request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		sendAction(player, SubClaimManager.delete(player, team, subClaim));
	}

	public static void handleRenameSubClaim(final C2SRenameSubClaim request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		sendAction(player, SubClaimManager.rename(player, team, subClaim, request.name()));
	}

	public static void handleSetSubClaimPermissions(final C2SSetSubClaimPermissions request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		RoleManager.Check check = SubClaimManager.setPermissions(player, team, subClaim, request.permissions());
		sendAction(player, check);
		if (check.ok()) pushSubClaimDetail(player, subClaim);
	}

	public static void handleSetSubClaimProtections(final C2SSetSubClaimProtections request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		RoleManager.Check check = SubClaimManager.setProtections(player, team, subClaim, request.protections());
		sendAction(player, check);
		if (check.ok()) pushSubClaimDetail(player, subClaim);
	}

	//sub-claim detail: the shared bits plus every per-player override

	// Sends player a sub-claim's permission state; done on request and after every change.
	private static void pushSubClaimDetail(Player player, @Nullable SubClaim subClaim) {
		if (subClaim == null) return;
		PacketDistributor.sendToPlayer((ServerPlayer) player, SubClaimManager.detail(subClaim));
	}

	public static void handleRequestSubClaimDetail(final C2SRequestSubClaimDetail request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		// the panel only opens on a row the viewer was already sent, but a forged id must not read across teams
		// either, and must not read a sub-claim the viewer has no business seeing the details of
		if (!SubClaimManager.canViewDetail(player, team, subClaim)) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subclaim.not_found"));
			return;
		}
		pushSubClaimDetail(player, subClaim);
	}

	public static void handleSetSubClaimPlayerPermission(final C2SSetSubClaimPlayerPermission request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		RoleManager.Check check = SubClaimManager.setPlayerPermission(player, team, subClaim, request.player(), request.permissions());
		sendAction(player, check);
		if (check.ok()) pushSubClaimDetail(player, subClaim);
	}

	public static void handleAddSubClaimPlayer(final C2SAddSubClaimPlayer request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		RoleManager.Check check = SubClaimManager.addPlayer(player, team, subClaim, request.username());
		sendAction(player, check);
		if (check.ok()) pushSubClaimDetail(player, subClaim);
	}

	public static void handleRemoveSubClaimPlayer(final C2SRemoveSubClaimPlayer request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		SubClaim subClaim = DatabaseManager.database.getSubClaim(request.id());
		RoleManager.Check check = SubClaimManager.removePlayer(player, team, subClaim, request.player());
		sendAction(player, check);
		if (check.ok()) pushSubClaimDetail(player, subClaim);
	}

	public static void handleRequestSubClaims(final C2SRequestSubClaims request, final IPayloadContext context) {
		Player player = context.player();
		if (!RequestThrottle.allow(player.getUUID())) return;
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		UUID ownerFilter = parseUuid(request.ownerFilter());
		List<SubClaimSummary> rows = SubClaimManager.buildPage(player, team, request.page(), request.all(), ownerFilter, request.query());
		int total = SubClaimManager.count(player, team, request.all(), ownerFilter, request.query());
		PacketDistributor.sendToPlayer((ServerPlayer) player,
			new S2CSubClaimsPage(Math.max(0, request.page()), total, request.all(), rows));
	}

	//team/member directory: one read-only snapshot per team, for the team screens

	public static void handleRequestTeamDirectory(final C2SRequestTeamDirectory request, final IPayloadContext context) {
		if (!RequestThrottle.allow(context.player().getUUID())) return;
		TeamDirectoryManager.send(context.player().getUUID());
	}

	// Adds a custom sub-tab to the viewer's team after re-checking the name, colour and cap.
	public static void handleCreateSubTab(final C2SCreateSubTab request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		String name = request.name() == null ? "" : request.name().trim();
		if (name.isEmpty() || name.length() > TeamSubTab.MAX_NAME) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.invalid_name"));
			return;
		}
		if (request.colour() < 0 || request.colour() >= TeamSubTab.COLOURS) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.invalid_colour"));
			return;
		}
		List<TeamSubTab> existing = DatabaseManager.database.getTeamSubTabs(team, player.getUUID());
		if (existing.size() >= TeamSubTab.MAX_PER_PLAYER) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.limit"));
			return;
		}
		for (TeamSubTab tab : existing) {
			if (tab.name().equalsIgnoreCase(name)) {
				sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.duplicate"));
				return;
			}
		}
		if (DatabaseManager.database.createTeamSubTab(team, player.getUUID(), name, request.colour()) == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.limit"));
			return;
		}
		sendAction(player, RoleManager.Check.allow());
		TeamDirectoryManager.broadcast(team);
	}

	// Renames (and recolours) one of the viewer's custom sub-tabs, after the same checks as create.
	public static void handleRenameSubTab(final C2SRenameSubTab request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		String name = request.name() == null ? "" : request.name().trim();
		if (name.isEmpty() || name.length() > TeamSubTab.MAX_NAME) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.invalid_name"));
			return;
		}
		if (request.colour() < 0 || request.colour() >= TeamSubTab.COLOURS) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.invalid_colour"));
			return;
		}
		if (DatabaseManager.database.renameTeamSubTab(team, player.getUUID(), request.id(), name, request.colour()) == null) {
			// either the tab is gone or another one already holds the name
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.rename_failed"));
			return;
		}
		sendAction(player, RoleManager.Check.allow());
		TeamDirectoryManager.broadcast(team);
	}

	// Deletes one of the viewer's custom sub-tabs.
	public static void handleDeleteSubTab(final C2SDeleteSubTab request, final IPayloadContext context) {
		Player player = context.player();
		Team team = DatabaseManager.database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		if (!DatabaseManager.database.deleteTeamSubTab(team, player.getUUID(), request.id())) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.subtab.not_found"));
			return;
		}
		sendAction(player, RoleManager.Check.allow());
		TeamDirectoryManager.broadcast(team);
	}

	public static void handleRevokeInvite(final C2SRevokeInvite request, final IPayloadContext context) {
		Player player = context.player();
		CapitolDatabase database = DatabaseManager.database;
		Team team = database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		if (!Permission.INVITE_MEMBERS.hasPermission(database.getPlayerPermission(player, team))) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.team.invite.no_permission"));
			return;
		}
		InviteHandler.removeInvite(request.target(), team);
		sendAction(player, RoleManager.Check.allow());
		TeamDirectoryManager.broadcast(team);
	}

	public static void handleEditTeam(final C2SEditTeam request, final IPayloadContext context) {
		Player player = context.player();
		CapitolDatabase database = DatabaseManager.database;
		Team team = database.getPlayerTeam(player);
		if (team == null) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.not_in_team_error"));
			return;
		}
		if (!Permission.MANAGE_TEAM.hasPermission(database.getPlayerPermission(player, team))) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.team.edit.no_permission"));
			return;
		}

		String name = request.name() == null ? "" : request.name().trim();
		if (!Team.isValidName(name)) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.team.create.invalid_name"));
			return;
		}
		if (!name.equalsIgnoreCase(team.getName()) && database.teamNameExists(name)) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.team.create.name_exists"));
			return;
		}
		String tag = request.tag() == null ? "" : request.tag().trim();
		if (!Team.isValidTag(tag)) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.team.create.invalid_tag"));
			return;
		}
		String description = request.description() == null ? "" : request.description().trim();
		if (description.length() > 128) {
			sendAction(player, RoleManager.Check.deny("commands.capitol.team.edit.description_long"));
			return;
		}

		// colour arrives as plain RGB; store it opaque to make it match
		database.updateTeam(team, name, tag, 0xFF000000 | (request.color() & 0xFFFFFF), description);
		sendAction(player, RoleManager.Check.allow());
	}

	// per-player Manager GUI: opened by /capitol menu and the open-menu keybind

	public static void handleOpenManagerGui(final C2SOpenManagerGui request, final IPayloadContext context) {
		Player player = context.player();
		if (!RequestThrottle.allow(player.getUUID())) return;
		PacketDistributor.sendToPlayer((ServerPlayer) player, managerGuiFor(player));
	}

	// The Manager GUI's whole opening snapshot
	public static S2COpenManagerGui managerGuiFor(Player player) {
		Team team = DatabaseManager.database.getPlayerTeam(player);
		long permissions = team == null ? 0L : DatabaseManager.database.getPlayerPermission(player, team);
		return new S2COpenManagerGui(team, permissions,
			CapitolConfig.MAIL_ENABLED.get(), CapitolConfig.MAIL_ALLOW_EXTERNAL.get(),
			CapitolConfig.MAIL_SUBJECT_MAX.get(), CapitolConfig.MAIL_BODY_MAX.get());
	}

	@Nullable
	private static UUID parseUuid(String raw) {
		if (raw == null || raw.isBlank()) return null;
		try {
			return UUID.fromString(raw);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	// the GUI shows failures as a toast; successes are silent
	private static void sendAction(Player player, RoleManager.Check result) {
		List<String> args = new ArrayList<>();
		for (Object arg : result.args()) args.add(String.valueOf(arg));
		PacketDistributor.sendToPlayer((ServerPlayer) player, new S2CActionResult(result.ok(), result.langKey(), args));
	}


	// builds the book-open packet with everything the book page needs
	public static S2COpenCapitolScreen openCapitolScreenFor(Team team, CapitolBlockData data, Player player) {
		CapitolDatabase database = DatabaseManager.database;
		long perms = database.getPlayerPermission(player, team);
		boolean canUpgrade = !data.capital()
			&& data.tier() != null
			&& data.tier().upgraded() != null
			&& Permission.MANAGE_CAPITOL_BLOCKS.hasPermission(perms);
		boolean canAssignMayor = !data.capital()
			&& Permission.ASSIGN_MAYORS.hasPermission(perms);

		List<CapitolMember> members = new ArrayList<>();
		for (TeamMember member : database.getTeamMembers(team)) {
			members.add(new CapitolMember(member.playerUUID(), playerName(player, member.playerUUID())));
		}

		int claimsUsed = database.countChunksForCapitolBlock(data.id(), data.dimension());
		int claimsMax = data.tier() == null ? 0 : data.tier().maxClaims();
		boolean isMayor = player.getUUID().equals(data.mayorUuid());

		return new S2COpenCapitolScreen(
			team,
			data.pos(),
			data.capital(),
			data.tier(),
			canUpgrade,
			data.name(),
			data.mayorUuid() == null ? null : playerName(player, data.mayorUuid()),
			members,
			canAssignMayor,
			perms,
			claimsUsed,
			claimsMax,
			isMayor
		);
	}

	private static void reopenBook(Player player, BlockPos pos, String dimension) {
		CapitolDatabase database = DatabaseManager.database;
		Team team = database.getPlayerTeam(player);
		CapitolBlockData data = database.getCapitolBlock(pos, dimension);
		if (team == null || data == null) return;
		PacketDistributor.sendToPlayer((ServerPlayer) player, openCapitolScreenFor(team, data, player));
	}

	private static void reopenNamingScreen(Player player, BlockPos pos, UUID teamId) {
		CapitolDatabase database = DatabaseManager.database;
		Team team = database.getTeam(teamId);
		if (team == null) return;
		boolean isCapital = !database.teamHasCapital(team);
		PacketDistributor.sendToPlayer((ServerPlayer) player, new S2COpenCapitolNamingScreen(pos, teamId, isCapital, isCapital ? null : CapitolTier.VILLAGE));
	}

	private static void removeUnregisteredBlock(Player player, BlockPos pos) {
		var level = player.level();
		if (level.getBlockState(pos).is(CapitolBlocks.CAPITOL_BLOCK.get())) {
			level.removeBlock(pos, false);
			player.addItem(new ItemStack(CapitolBlocks.CAPITOL_BLOCK.get()));
		}
	}

	// display name for a player, works for offline ones too via the profile cache
	private static String playerName(Player requester, UUID uuid) {
		ServerPlayer online = requester.getServer().getPlayerList().getPlayer(uuid);
		if (online != null) return online.getName().getString();
		var profile = requester.getServer().getProfileCache().get(uuid);
		return profile.map(gameProfile -> gameProfile.getName()).orElse("Unknown");
	}
}