package com.createcivilization.capitol.common.managers;

import com.createcivilization.capitol.common.config.CapitolConfig;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.SubClaim;
import com.createcivilization.capitol.common.data.SubClaimPlayerPermission;
import com.createcivilization.capitol.common.data.SubClaimProtection;
import com.createcivilization.capitol.common.data.SubClaimSummary;
import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.modules.database.CapitolDatabase;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimDetail;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimRemove;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Ownership and directory rules for sub-claims. Like RoleManager, both commands and packet handlers call in here so the checks never drift apart.
 * A sub-claim is manageable by its owner, the team owner, or a member holding MANAGE_SUB_CLAIMS_OTHERS; ops bypass everything.
 */
public final class SubClaimManager {

	public static final int PAGE_SIZE = 9;
	private static final int NAME_MAX_LENGTH = 32;

	// the bits a sub-claim may store: only the ones about its own land
	private static final long PERMISSION_MASK = Permission.subClaimMask();
	private static final long PROTECTION_MASK = SubClaimProtection.configDefaults();

	private SubClaimManager() {}

	private static CapitolDatabase db() {
		return DatabaseManager.database;
	}

	// Whether {@code actor} may act on {@code subClaim} (transfer/rename/delete/toggle).
	public static RoleManager.Check canManage(Player actor, Team team, SubClaim subClaim) {
		if (subClaim == null) return RoleManager.Check.deny("commands.capitol.subclaim.not_found");
		if (!subClaim.teamId().equals(team.getId())) return RoleManager.Check.deny("commands.capitol.subclaim.not_in_team");
		if (RoleManager.isOp(actor)) return RoleManager.Check.allow();
		if (actor.getUUID().equals(subClaim.ownerUuid())) return RoleManager.Check.allow();
		if (actor.getUUID().equals(db().getTeamLeader(team))) return RoleManager.Check.allow();
		if (!Permission.MANAGE_SUB_CLAIMS_OTHERS.hasPermission(db().getEffectivePermissions(actor.getUUID(), team)))
			return RoleManager.Check.deny("commands.capitol.subclaim.not_owner");
		return RoleManager.Check.allow();
	}

	// Whether viewer may open a sub-claim's panel
	public static boolean canViewDetail(Player viewer, Team team, SubClaim subClaim) {
		if (subClaim == null || !subClaim.teamId().equals(team.getId())) return false;
		if (viewer.getUUID().equals(subClaim.ownerUuid())) return true;
		return canManage(viewer, team, subClaim).ok() || canViewAll(viewer, team);
	}

	// Creation cap; CLAIM_SUB_CLAIMS itself is checked before the wand opens
	public static RoleManager.Check canCreate(Player actor, Team team) {
		if (!RoleManager.isOp(actor) && !Permission.CLAIM_SUB_CLAIMS.hasPermission(db().getEffectivePermissions(actor.getUUID(), team)))
			return RoleManager.Check.deny("commands.capitol.subclaim.no_permission");
		int max = CapitolConfig.MAX_SUB_CLAIMS_PER_PLAYER.get();
		if (max > 0 && db().countSubClaimsOwnedBy(actor.getUUID()) >= max)
			return RoleManager.Check.deny("commands.capitol.subclaim.limit", max);
		return RoleManager.Check.allow();
	}

	public static RoleManager.Check transfer(Player actor, Team team, SubClaim subClaim, UUID newOwner) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;
		if (newOwner == null || !db().isPlayerInTeam(newOwner, team))
			return RoleManager.Check.deny("commands.capitol.team.member.not_found");
		if (newOwner.equals(subClaim.ownerUuid())) return RoleManager.Check.deny("commands.capitol.subclaim.transfer.same");
		int max = CapitolConfig.MAX_SUB_CLAIMS_PER_PLAYER.get();
		if (max > 0 && db().countSubClaimsOwnedBy(newOwner) >= max)
			return RoleManager.Check.deny("commands.capitol.subclaim.limit", max);

		db().transferSubClaim(subClaim.id(), newOwner);
		MailManager.sendSystemMail(newOwner,
			net.minecraft.network.chat.Component.translatable("commands.capitol.mail.system.subclaim.subject").getString(),
			net.minecraft.network.chat.Component.translatable("commands.capitol.mail.system.subclaim.body", subClaim.name()).getString());
		return RoleManager.Check.allow();
	}

	public static RoleManager.Check rename(Player actor, Team team, SubClaim subClaim, String newName) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;

		String trimmed = newName == null ? "" : newName.trim();
		if (trimmed.isEmpty()) return RoleManager.Check.deny("commands.capitol.subclaim.name.empty");
		if (trimmed.length() > NAME_MAX_LENGTH) return RoleManager.Check.deny("commands.capitol.sub_claim.name_too_long", NAME_MAX_LENGTH);
		// names only have to stay unique per owner
		for (SubClaim owned : db().getSubClaimsOwnedBy(subClaim.ownerUuid())) {
			if (!owned.id().equals(subClaim.id()) && owned.name().equalsIgnoreCase(trimmed))
				return RoleManager.Check.deny("commands.capitol.sub_claim.name_exists", trimmed);
		}

		db().updateSubClaimName(subClaim.id(), trimmed);
		notifyOwner(subClaim.ownerUuid(), "commands.capitol.mail.system.subclaim.renamed", subClaim.name(), trimmed);
		return RoleManager.Check.allow();
	}

	public static RoleManager.Check delete(Player actor, Team team, SubClaim subClaim) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;
		db().removeSubClaim(subClaim.id());
		PacketDistributor.sendToAllPlayers(new S2CSubClaimRemove(subClaim.id()));
		notifyOwner(subClaim.ownerUuid(), "commands.capitol.mail.system.subclaim.deleted", subClaim.name());
		return RoleManager.Check.allow();
	}

	public static RoleManager.Check setPermissions(Player actor, Team team, SubClaim subClaim, long permissions) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;
		// only real permission bits may be stored, and the owner's own bits stay intact
		db().setSubClaimPermissions(subClaim.id(), permissions & PERMISSION_MASK);
		return RoleManager.Check.allow();
	}

	public static RoleManager.Check setProtections(Player actor, Team team, SubClaim subClaim, long protections) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;
		db().setSubClaimProtections(subClaim.id(), protections & PROTECTION_MASK);
		return RoleManager.Check.allow();
	}

	// The sub-claim's editable state for the detail panel: the bits its team-mates share + every player whose own set overrides them.

	public static S2CSubClaimDetail detail(SubClaim subClaim) {
		List<SubClaimPlayerPermission> players = new ArrayList<>();
		for (Map.Entry<UUID, Long> entry : db().getSubClaimPlayerPermissions(subClaim.id()).entrySet()) {
			players.add(new SubClaimPlayerPermission(entry.getKey(), nameOr(entry.getKey()), entry.getValue()));
		}
		players.sort(Comparator.comparing(row -> row.name().toLowerCase(Locale.ROOT)));
		// masked on the way out too, so bits stored before the mask existed are never offered back
		return new S2CSubClaimDetail(subClaim.id(), subClaim.permissions() & PERMISSION_MASK, players);
	}

	// Overwrites one player's custom set on a sub-claim.

	public static RoleManager.Check setPlayerPermission(Player actor, Team team, SubClaim subClaim,
													  @Nullable UUID target, long permissions) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;
		if (target == null || db().getSubClaimPlayerPermission(subClaim.id(), target) == null)
			return RoleManager.Check.deny("commands.capitol.subclaim.player_not_found");
		db().setSubClaimPlayerPermission(subClaim.id(), target, permissions & PERMISSION_MASK);
		return RoleManager.Check.allow();
	}

	// Adds a player to a sub-claim's override list by name
	public static RoleManager.Check addPlayer(Player actor, Team team, SubClaim subClaim, @Nullable String username) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;
		String name = username == null ? "" : username.trim();
		if (name.isEmpty()) return RoleManager.Check.deny("commands.capitol.subclaim.player_not_found");
		UUID target = lookupUuid(name);
		if (target == null) return RoleManager.Check.deny("commands.capitol.subclaim.player_unknown", name);
		if (target.equals(subClaim.ownerUuid())) return RoleManager.Check.deny("commands.capitol.subclaim.player_is_owner");
		if (db().getSubClaimPlayerPermission(subClaim.id(), target) != null)
			return RoleManager.Check.deny("commands.capitol.subclaim.player_exists", name);
		db().setSubClaimPlayerPermission(subClaim.id(), target, subClaim.permissions() & PERMISSION_MASK);
		return RoleManager.Check.allow();
	}

	// Drops a player's override, so they fall back to the sub-claim's shared bits
	public static RoleManager.Check removePlayer(Player actor, Team team, SubClaim subClaim, @Nullable UUID target) {
		RoleManager.Check allowed = canManage(actor, team, subClaim);
		if (!allowed.ok()) return allowed;
		if (target == null || db().getSubClaimPlayerPermission(subClaim.id(), target) == null)
			return RoleManager.Check.deny("commands.capitol.subclaim.player_not_found");
		db().removeSubClaimPlayerPermission(subClaim.id(), target);
		return RoleManager.Check.allow();
	}

	// One page of the directory
	public static List<SubClaimSummary> buildPage(Player viewer, Team team, int page, boolean all,
												  @Nullable UUID ownerFilter, @Nullable String query) {
		UUID scopedOwner = all ? ownerFilter : viewer.getUUID();

		List<SubClaimSummary> rows = new ArrayList<>();
		for (SubClaim subClaim : db().getTeamSubClaimsPage(team, Math.max(0, page), PAGE_SIZE, scopedOwner, query)) {
			rows.add(SubClaimSummary.of(subClaim, playerName(subClaim.ownerUuid())));
		}
		return rows;
	}

	public static int count(Player viewer, Team team, boolean all, @Nullable UUID ownerFilter, @Nullable String query) {
		return db().countTeamSubClaims(team, all ? ownerFilter : viewer.getUUID(), query);
	}

	// Whether the viewer may read the details of every sub-claim in the team, not only their own
	public static boolean canViewAll(Player viewer, Team team) {
		if (RoleManager.isOp(viewer)) return true;
		if (viewer.getUUID().equals(db().getTeamLeader(team))) return true;
		return Permission.VIEW_ALL_SUB_CLAIMS.hasPermission(db().getEffectivePermissions(viewer.getUUID(), team));
	}

	@Nullable
	private static String playerName(@Nullable UUID uuid) {
		if (uuid == null) return null;
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null) return null;
		ServerPlayer online = server.getPlayerList().getPlayer(uuid);
		if (online != null) return online.getName().getString();
		return server.getProfileCache().get(uuid).map(GameProfile::getName).orElse(null);
	}

	// A player's name for the lists falling back to a dash when the server has never seen them.
	private static String nameOr(UUID uuid) {
		String name = playerName(uuid);
		return name == null ? "?" : name;
	}

	// Resolves a typed username to a UUID, from the player list first and the profile cache after.
	@Nullable
	private static UUID lookupUuid(String username) {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null) return null;
		ServerPlayer online = server.getPlayerList().getPlayerByName(username);
		if (online != null) return online.getUUID();
		return server.getProfileCache().get(username).map(GameProfile::getId).orElse(null);
	}

	private static void notifyOwner(@Nullable UUID owner, String key, Object... args) {
		if (owner == null) return;
		MailManager.sendSystemMail(owner,
			net.minecraft.network.chat.Component.translatable("commands.capitol.mail.system.subclaim.subject").getString(),
			net.minecraft.network.chat.Component.translatable(key, args).getString());
	}
}
