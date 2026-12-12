package com.createcivilization.capitol.common.modules.database;

import com.createcivilization.capitol.Capitol;
import com.createcivilization.capitol.common.compat.sable.data.ClaimedSubLevel;
import com.createcivilization.capitol.common.data.*;
import com.createcivilization.capitol.common.managers.DatabaseManager;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class CapitolDatabase extends Database {

	private final ConcurrentHashMap<String, Map<Long, Optional<Team>>> chunkOwnerCache = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, Optional<Team>> subLevelOwnerCache = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, Long> teamPermissionsCache = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, Map<UUID, Long>> playerPermCache = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, Map<UUID, Optional<Long>>> individualPermCache = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, Map<Long, List<SubClaim>>> subClaimChunkCache = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<UUID, Integer> unreadMailCache = new ConcurrentHashMap<>();
	// capitol blocks each player runs, so mayor checks never hit SQL
	private final ConcurrentHashMap<UUID, List<CapitolBlockData>> mayorBlocksCache = new ConcurrentHashMap<>();

	public void clearCache() {
		chunkOwnerCache.clear();
		mayorBlocksCache.clear();
		subLevelOwnerCache.clear();
		teamPermissionsCache.clear();
		playerPermCache.clear();
		individualPermCache.clear();
		subClaimChunkCache.clear();
		unreadMailCache.clear();
	}

	/** Clears the per-chunk sub-claim cache; call after any write to the {@code sub_claims} table. */
	public void clearSubClaimCache() {
		subClaimChunkCache.clear();
	}

	/**
	 * Pre-loads chunk ownership from the database into memory.
	 * Call after {@link DatabaseManager#init} on world load.
	 */
	public void warmCache() {
		clearCache();			try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT chunks.dimension, chunks.chunk_x, chunks.chunk_z, " +
					"teams.id, teams.name, teams.color, teams.tag, teams.current_claims, " +
					"teams.max_claims, teams.team_permissions, teams.description, teams.created_at, " +
					"teams.capitol_x, teams.capitol_y, teams.capitol_z, teams.capitol_dimension " +
				"FROM chunks JOIN teams ON teams.id = chunks.team_id")) {
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					String dim = rs.getString("dimension");
					long key = ChunkPos.asLong(rs.getInt("chunk_x"), rs.getInt("chunk_z"));
					chunkOwnerCache.computeIfAbsent(dim, k -> new HashMap<>())
						.put(key, Optional.of(Team.fromResultSet(rs)));
				}
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error warming chunk cache", e);
		}
	}


	public Connection getConnection() {
		return DatabaseManager.getConnection();
	}


	//Updates a team's editable fields (name, tag, colour, description). validate the values first; this just writes them.

	public void updateTeam(Team team, String name, String tag, int color, String description) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE teams SET name = ?, tag = ?, color = ?, description = ? WHERE id = ?")) {
			ps.setString(1, name);
			ps.setString(2, tag);
			ps.setInt(3, color);
			ps.setString(4, description);
			ps.setString(5, team.getId().toString());
			ps.execute();
			invalidateTeamSnapshots(team.getId());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating team in database.", e);
			throw new RuntimeException(e);
		}
	}

	public void setTeamPermissions(Team team, long permissions) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE teams SET team_permissions = ? WHERE id = ?")) {
			ps.setLong(1, permissions);
			ps.setString(2, team.getId().toString());
			ps.execute();
			teamPermissionsCache.put(team.getId(), permissions);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error setting team " + team.getId() + " team permission.", e);
			throw new RuntimeException(e);
		}
	}

	private void invalidateTeamSnapshots(UUID teamId) {
		chunkOwnerCache.values().forEach(dimCache ->
			dimCache.entrySet().removeIf(e -> e.getValue().isPresent() && e.getValue().get().getId().equals(teamId)));
		subLevelOwnerCache.entrySet().removeIf(e -> e.getValue().isPresent() && e.getValue().get().getId().equals(teamId));
	}

	/**
	 * Inserts a new role into the {@code team_roles} table.
	 *
	 * @param team        the team this role belongs to
	 * @param name        the role name (e.g. "owner", "default")
	 * @param permissions the bitfield of {@link Permission} flags
	 */
	public void addRole(Team team, String name, long permissions) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO team_roles (team_id, name, permissions) VALUES (?, ?, ?)")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, name);
			ps.setLong(3, permissions);
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while adding role to database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Retrieves a role by its auto-incremented database ID.
	 *
	 * @param roleId the role's primary key
	 * @return the {@link TeamRole}, or {@code null} if not found
	 */
	public TeamRole getRole(int roleId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM team_roles WHERE id = ?")) {
			ps.setInt(1, roleId);
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return TeamRole.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting role from database.", e);
			throw new RuntimeException(e);
		}
	}

	// Retrieves a role scoped to a team, or null if it belongs to another team.

	@Nullable
	public TeamRole getRole(Team team, int roleId) {
		TeamRole role = getRole(roleId);
		return role != null && role.teamId().equals(team.getId()) ? role : null;
	}


	// Case-insensitive name check within a team, since role names must be unique per team.

	public boolean roleNameExists(Team team, String name) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT 1 FROM team_roles WHERE team_id = ? AND name = ? COLLATE NOCASE")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, name);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while checking role name existence in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Retrieves a role by team and role name.
	 *
	 * @param team     the team to search in
	 * @param roleName the role name to look up (e.g. "owner")
	 * @return the matching {@link TeamRole}, or {@code null} if not found
	 */
	public TeamRole getRoleByName(Team team, String roleName) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM team_roles WHERE team_id = ? AND name = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, roleName);
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) {
					TeamRole role = TeamRole.fromResultSet(rs);
					// owner role always keeps the full current permission set; fix a stale snapshot
					if (role.isOwner() && role.permissions() != TeamRole.ownerPermissions()) {
						updateRolePermissions(team, roleName, TeamRole.ownerPermissions());
						return new TeamRole(role.id(), role.teamId(), role.name(), TeamRole.ownerPermissions(),
							role.color(), role.position(), role.systemKey(), role.flags());
					}
					return role;
				}
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting role by name from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns all roles belonging to a team.
	 *
	 * @param team the team to query
	 * @return list of {@link TeamRole}s (may be empty)
	 */
	public List<TeamRole> getTeamRoles(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM team_roles WHERE team_id = ? ORDER BY position DESC, id ASC")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				List<TeamRole> roles = new ArrayList<>();
				while (rs.next()) roles.add(TeamRole.fromResultSet(rs));
				return roles;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team roles from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Convenience method that returns the "default" role for a team.
	 *
	 * @param team the team to query
	 * @return the default {@link TeamRole}, or {@code null} if not found
	 */
	public TeamRole getDefaultRole(Team team) {
		return getRoleByName(team, TeamRole.DEFAULT_ROLE_NAME);
	}

	/**
	 * Convenience method that returns the "member" role for a team.
	 *
	 * @param team the team to query
	 * @return the default {@link TeamRole}, or {@code null} if not found
	 */
	public TeamRole getMemberRole(Team team) {
		return getRoleByName(team, TeamRole.MEMBER_ROLE_NAME);
	}

	/**
	 * Updates the permission bitfield for a role identified by team and role name.
	 *
	 * @param team        the team the role belongs to
	 * @param roleName    the name of the role to update
	 * @param permissions the new permission bitfield
	 */
	public void updateRolePermissions(Team team, String roleName, long permissions) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE team_roles SET permissions = ? WHERE team_id = ? AND name = ?")) {
			ps.setLong(1, permissions);
			ps.setString(2, team.getId().toString());
			ps.setString(3, roleName);
			ps.execute();
			// All members with this role have stale cached permissions
			playerPermCache.remove(team.getId());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating role permissions in database.", e);
			throw new RuntimeException(e);
		}
	}

	public void updateRoleName(Team team, String roleName, String newName) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE team_roles SET name = ? WHERE team_id = ? AND name = ?")) {
			ps.setString(1, newName);
			ps.setString(2, team.getId().toString());
			ps.setString(3, roleName);
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating role name in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Deletes a role by team and role name.
	 *
	 * @param team     the team the role belongs to
	 * @param roleName the name of the role to delete
	 */
	public void deleteRole(Team team, String roleName) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM team_roles WHERE team_id = ? AND name = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, roleName);
			ps.execute();
			playerPermCache.remove(team.getId());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting role from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>Returns {@code true} if any team owns the chunk at the given position and dimension.</p>
	 */
	@Override
	public boolean hasChunkAt(ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		Map<Long, Optional<Team>> dimCache = chunkOwnerCache.get(dim);
		if (dimCache != null) {
			Optional<Team> cached = dimCache.get(chunkPos.toLong());
			if (cached != null) return cached.isPresent();
		}
		return getChunkOwner(chunkPos, level) != null;
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>Joins {@code chunks} and {@code teams} to return the owning team for a chunk.</p>
	 *
	 * @param chunkPos the chunk position
	 * @param level    the dimension/level the chunk is in
	 * @return the owning {@link Team}, or {@code null} if the chunk is unclaimed
	 */
	@Override
	public Team getChunkOwner(ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		Map<Long, Optional<Team>> dimCache = chunkOwnerCache.get(dim);
		if (dimCache != null) {
			Optional<Team> cached = dimCache.get(chunkPos.toLong());
			if (cached != null) return cached.orElse(null);
		}
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT teams.id, teams.name, teams.color, teams.tag, teams.current_claims, teams.max_claims, teams.team_permissions, teams.description, teams.created_at, teams.capitol_x, teams.capitol_y, teams.capitol_z, teams.capitol_dimension " +
				"FROM chunks " +
				"JOIN teams ON teams.id = chunks.team_id " +
				"WHERE chunks.dimension = ? AND chunks.chunk_x = ? AND chunks.chunk_z = ?")) {
			ps.setString(1, dim);
			ps.setInt(2, chunkPos.x);
			ps.setInt(3, chunkPos.z);
			try (ResultSet rs = ps.executeQuery()) {
				Team team = rs.next() ? Team.fromResultSet(rs) : null;
				chunkOwnerCache.computeIfAbsent(dim, k -> new HashMap<>())
					.put(chunkPos.toLong(), Optional.ofNullable(team));
				return team;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting chunk owner", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Inserts a new team into the {@code teams} table and creates the default
	 * "owner" and "default" roles for it.
	 *
	 * @param name the team to persist
	 */
	public boolean teamNameExists(String name) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT 1 FROM teams WHERE name = ?")) {
			ps.setString(1, name);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while checking team name existence in database.", e);
			throw new RuntimeException(e);
		}
	}

	public void addTeam(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO teams (id, name, tag, current_claims, description, color, created_at, team_permissions) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, team.getName());
			ps.setString(3, team.getTag());
			ps.setInt(4, 0);
			ps.setString(5, team.getDescription());
			ps.setInt(6, team.getColor().getRGB());
			ps.setLong(7, Instant.now().toEpochMilli());
			ps.setLong(8, team.getTeamPermissions());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while inserting team into database.", e);
			throw new RuntimeException(e);
		}

		// system roles are seeded with their hierarchy position and system key
		createRole(team, TeamRole.OWNER_ROLE_NAME, 0xFFFFFF, TeamRole.ownerPermissions(), 1000000, TeamRole.OWNER_SYSTEM_KEY);
		createRole(team, TeamRole.MEMBER_ROLE_NAME, 0xFFFFFF, TeamRole.memberPermissions(), 1, TeamRole.MEMBER_SYSTEM_KEY);
		createRole(team, TeamRole.DEFAULT_ROLE_NAME, 0xFFFFFF, TeamRole.defaultPermissions(), 0, TeamRole.DEFAULT_SYSTEM_KEY);
		// seeded empty and edited per team
		createRole(team, TeamRole.MAYOR_ROLE_NAME, 0xFFFFFF, 0, 0, TeamRole.MAYOR_SYSTEM_KEY);
	}

	/**
	 * Deletes a team from the {@code teams} table. Cascade deletes will remove
	 * all associated members, roles, and claimed chunks.
	 *
	 * @param team the team to remove
	 */
	public void removeTeam(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM teams WHERE id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting team from database.", e);
			throw new RuntimeException(e);
		}
		UUID teamId = team.getId();
		chunkOwnerCache.values().forEach(dimCache ->
			dimCache.entrySet().removeIf(e -> e.getValue().isPresent() && e.getValue().get().getId().equals(teamId)));
		subLevelOwnerCache.entrySet().removeIf(e -> e.getValue().isPresent() && e.getValue().get().getId().equals(teamId));
		teamPermissionsCache.remove(teamId);
		playerPermCache.remove(teamId);
		individualPermCache.remove(teamId);
		clearSubClaimCache();
	}

	/**
	 * Retrieves a team by its UUID.
	 *
	 * @param uuid the team's UUID
	 * @return the {@link Team}, or {@code null} if not found
	 */
	public Team getTeam(UUID uuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM teams WHERE id = ?")) {
			ps.setString(1, uuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return Team.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns the names of every team on the server.
	 */
	public List<String> getAllTeamNames() {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT name FROM teams")) {
			try (ResultSet rs = ps.executeQuery()) {
				List<String> names = new ArrayList<>();
				while (rs.next()) names.add(rs.getString(1));
				return names;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting all team names from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Retrieves a team by its name.
	 *
	 * @param name the team's name
	 * @return the {@link Team}, or {@code null} if not found
	 */
	public Team getTeamByName(String name) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM teams WHERE name = ?")) {
			ps.setString(1, name);
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return Team.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team by name from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Finds the team a player belongs to by joining {@code team_members} and {@code teams}.
	 *
	 * @param player the player entity
	 * @return the player's {@link Team}, or {@code null} if they are not in any team
	 */
	public Team getPlayerTeam(Player player) {
		return getPlayerTeam(player.getUUID());
	}

	/**
	 * Finds the team a player belongs to by UUID.
	 *
	 * @param playerUUID the player's UUID
	 * @return the player's {@link Team}, or {@code null} if they are not in any team
	 */
	public Team getPlayerTeam(UUID playerUUID) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT teams.id, teams.name, teams.color, teams.tag, teams.current_claims, teams.max_claims, teams.team_permissions, teams.description, teams.created_at, teams.capitol_x, teams.capitol_y, teams.capitol_z, teams.capitol_dimension " +
				"FROM team_members " +
				"JOIN teams ON teams.id = team_members.team_id " +
				"WHERE team_members.player_uuid = ?")) {
			ps.setString(1, playerUUID.toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return Team.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting player's team from database.", e);
			throw new RuntimeException(e);
		}
	}



	/**
	 * Adds a player to a team with the specified role.
	 *
	 * @param player the player to add
	 * @param team   the team to join
	 * @param role   the role to assign
	 */
	public void addPlayerToTeam(Player player, Team team, TeamRole role) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO team_members (team_id, player_uuid, role_id) VALUES (?, ?, ?)")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, player.getUUID().toString());
			ps.setInt(3, role.id());
			ps.execute();
			invalidatePlayer(team, player.getUUID());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while adding player to team in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Removes a player from a team.
	 *
	 * @param player the player to remove
	 * @param team   the team to remove them from
	 */
	public void removePlayerFromTeam(Player player, Team team) {
		removePlayerFromTeam(player.getUUID(), team);
	}

	/**
	 * Removes a player from a team by player UUID.
	 *
	 * @param playerUUID the UUID of the player to remove
	 * @param team       the team to remove them from
	 */
	public void removePlayerFromTeam(UUID playerUUID, Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM team_members WHERE team_id = ? AND player_uuid = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			ps.execute();
			Map<UUID, Long> teamCache = playerPermCache.get(team.getId());
			if (teamCache != null) teamCache.remove(playerUUID);
			Map<UUID, Optional<Long>> indivCache = individualPermCache.get(team.getId());
			if (indivCache != null) indivCache.remove(playerUUID);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while removing player from team in database.", e);
			throw new RuntimeException(e);
		}
		// otherwise a rejoin would silently keep their old individual overrides
		removeIndividualPermissions(playerUUID, team);
		transferSubClaimsOnLeave(playerUUID, team);
		resetMayoralBlocks(team, playerUUID);
	}

	// a leaving/kicked mayor's blocks fall back to the team leader
	private void resetMayoralBlocks(Team team, UUID playerUUID) {
		UUID leaderId = getTeamLeader(team);
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE capitol_blocks SET mayor_uuid = ? WHERE team_id = ? AND mayor_uuid = ?")) {
			if (leaderId == null) ps.setNull(1, java.sql.Types.VARCHAR);
			else ps.setString(1, leaderId.toString());
			ps.setString(2, team.getId().toString());
			ps.setString(3, playerUUID.toString());
			ps.executeUpdate();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while resetting mayoral capitol blocks in database.", e);
			throw new RuntimeException(e);
		}
		mayorBlocksCache.clear();
	}

	/**
	 * When a player leaves or is kicked, any sub-claims they own inside the team are
	 * transferred to the team's leader (the player holding the owner role) so they
	 * don't become orphaned. If a transferred sub-claim would collide with a name
	 * the leader already owns, it is renamed to {@code name(n)} where n increments
	 * until the name is free. Runs after the player is removed from {@code team_members}.
	 */
	private void transferSubClaimsOnLeave(UUID departingPlayer, Team team) {
		UUID leaderId = getTeamLeader(team);
		if (leaderId == null || leaderId.equals(departingPlayer)) return;

		// names the leader already owns, plus names assigned during this transfer
		Set<String> takenNames = new HashSet<>();
		for (SubClaim subClaim : getSubClaimsOwnedBy(leaderId)) {
			takenNames.add(subClaim.name());
		}

		for (SubClaim subClaim : getSubClaimsOwnedBy(departingPlayer)) {
			if (!subClaim.teamId().equals(team.getId())) continue;
			updateSubClaimName(subClaim.id(), uniqueSubClaimName(subClaim.name(), takenNames));
			setSubClaimOwner(subClaim.id(), leaderId);
		}
	}

	/**
	 * Transfers a sub-claim to another player, renaming it to 'name' + (n) if the
	 * new owner already owns one with the same name.
	 */
	public void transferSubClaim(UUID subClaimId, UUID newOwnerId) {
		SubClaim subClaim = getSubClaim(subClaimId);
		if (subClaim == null) return;
		Set<String> takenNames = new HashSet<>();
		for (SubClaim owned : getSubClaimsOwnedBy(newOwnerId)) takenNames.add(owned.name());
		String newName = uniqueSubClaimName(subClaim.name(), takenNames);
		if (!newName.equals(subClaim.name())) updateSubClaimName(subClaimId, newName);
		setSubClaimOwner(subClaimId, newOwnerId);
	}

	// appends (1), (2), ... until the name is not in takenNames
	private static String uniqueSubClaimName(String base, Set<String> takenNames) {
		String name = base;
		int n = 1;
		while (!takenNames.add(name)) {
			name = base + "(" + n + ")";
			n++;
		}
		return name;
	}

	private void setSubClaimOwner(UUID subClaimId, UUID ownerId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE sub_claims SET owner_uuid = ? WHERE id = ?")) {
			ps.setString(1, ownerId.toString());
			ps.setString(2, subClaimId.toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while transferring sub-claim in database.", e);
			throw new RuntimeException(e);
		}
		clearSubClaimCache();
	}

	/**
	 * Renames a sub-claim.
	 *
	 * @param subClaimId the sub-claim's UUID
	 * @param newName    the new name
	 */
	public void updateSubClaimName(UUID subClaimId, String newName) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE sub_claims SET name = ? WHERE id = ?")) {
			ps.setString(1, newName);
			ps.setString(2, subClaimId.toString());
			ps.execute();
			clearSubClaimCache();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating sub-claim name in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Changes a player's role within a team.
	 *
	 * @param player  the player whose role is being changed
	 * @param team    the team the player belongs to
	 * @param newRole the new role to assign
	 */
	public void updatePlayerRole(Player player, Team team, TeamRole newRole) {
		updatePlayerRole(player.getUUID(), team, newRole);
	}

	public void updatePlayerRole(UUID playerUUID, Team team, TeamRole newRole) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE team_members SET role_id = ? WHERE team_id = ? AND player_uuid = ?")) {
			ps.setInt(1, newRole.id());
			ps.setString(2, team.getId().toString());
			ps.setString(3, playerUUID.toString());
			ps.execute();
			invalidatePlayer(team, playerUUID);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating player role in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Gets the role a player holds within a specific team.
	 *
	 * @param player the player to look up
	 * @param team   the team to check membership in
	 * @return the player's {@link TeamRole}, or {@code null} if they are not a member
	 */
	public TeamRole getPlayerRole(Player player, Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT team_roles.* FROM team_members " +
				"JOIN team_roles ON team_roles.id = team_members.role_id " +
				"WHERE team_members.team_id = ? AND team_members.player_uuid = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, player.getUUID().toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return TeamRole.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting player role from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Checks whether a player is a member of a team.
	 *
	 * @param player the player to check
	 * @param team   the team to check against
	 * @return {@code true} if the player is a member
	 */
	public boolean isPlayerInTeam(Player player, Team team) {
		return isPlayerInTeam(player.getUUID(), team);
	}

	/**
	 * Checks whether a player is a member of a team by player UUID.
	 *
	 * @param playerUUID the player's UUID
	 * @param team       the team to check against
	 * @return {@code true} if the player is a member
	 */
	public boolean isPlayerInTeam(UUID playerUUID, Team team){
		try (PreparedStatement preparedStatement = getConnection().prepareStatement(
			"SELECT 1 FROM team_members WHERE team_id = ? AND player_uuid = ?"
		)) {
			preparedStatement.setString(1, team.getId().toString());
			preparedStatement.setString(2, playerUUID.toString());
			try (ResultSet rs = preparedStatement.executeQuery()){
				return rs.next();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while checking player membership in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns all members of a team, including their role names.
	 *
	 * @param team the team to query
	 * @return list of {@link TeamMember}s (may be empty)
	 */
	public List<TeamMember> getTeamMembers(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT team_members.*, team_roles.name AS role_name " +
				"FROM team_members " +
				"JOIN team_roles ON team_roles.id = team_members.role_id " +
				"WHERE team_members.team_id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				List<TeamMember> members = new ArrayList<>();
				while (rs.next()) members.add(TeamMember.fromResultSet(rs));
				return members;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team members in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns the permission bitfield for a player within a specific team.
	 *
	 * @param player the player to look up
	 * @param team   the team to check permissions in
	 * @return the permission bitfield, or {@code 0} if the player is not a member
	 */
	public long getPlayerPermission(Player player, Team team) {
		return getPlayerPermission(player.getUUID(), team);
	}

	public long getPlayerPermission(UUID playerUUID, Team team) {
		return getEffectivePermissions(playerUUID, team);
	}

	//Effective permissions = owner (all) or OR of the base role and every extra role, OR with any individual overrides. Non-members fall back to the team's guest role.

	public long getEffectivePermissions(UUID playerUUID, Team team) {
		Map<UUID, Long> teamCache = playerPermCache.get(team.getId());
		if (teamCache != null) {
			Long cached = teamCache.get(playerUUID);
			if (cached != null) return cached;
		}
		long perms = computeEffectivePermissions(playerUUID, team);
		playerPermCache.computeIfAbsent(team.getId(), k -> new HashMap<>())
			.put(playerUUID, perms);
		return perms;
	}

	// drops one player's cached effective permissions; role edits clear the whole team instead
	private void invalidatePlayer(Team team, UUID playerUUID) {
		Map<UUID, Long> teamCache = playerPermCache.get(team.getId());
		if (teamCache != null) teamCache.remove(playerUUID);
	}

	private long computeEffectivePermissions(UUID playerUUID, Team team) {
		MemberRoles roles = getMemberRoles(playerUUID, team);
		long perms;
		if (roles.base() == null) {
			// not a member: the guest/default role decides what outsiders may do
			TeamRole guest = getDefaultRole(team);
			perms = guest != null ? guest.permissions() : 0;
		} else if (roles.isOwner()) {
			// owner always gets the full current permission set, so new perms apply to old teams too
			perms = TeamRole.ownerPermissions();
		} else {
			perms = roles.base().permissions();
			for (TeamRole extra : roles.extra()) perms |= extra.permissions();
		}
		Long individual = getIndividualPermissions(playerUUID, team);
		if (individual != null) perms |= individual;
		return perms;
	}


	// A player's base role (owner/member) plus their extra custom roles.

	public MemberRoles getMemberRoles(UUID playerUUID, Team team) {
		TeamRole base = null;
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT team_roles.* FROM team_members " +
					"JOIN team_roles ON team_roles.id = team_members.role_id " +
					"WHERE team_members.team_id = ? AND team_members.player_uuid = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) base = TeamRole.fromResultSet(rs);
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting a member's base role from database.", e);
			throw new RuntimeException(e);
		}

		List<TeamRole> extra = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT team_roles.* FROM member_roles " +
					"JOIN team_roles ON team_roles.id = member_roles.role_id " +
					"WHERE member_roles.team_id = ? AND member_roles.player_uuid = ? " +
					"ORDER BY team_roles.position DESC")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) extra.add(TeamRole.fromResultSet(rs));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting a member's extra roles from database.", e);
			throw new RuntimeException(e);
		}

		return new MemberRoles(playerUUID, base, extra);
	}

	/**
	 * Highest hierarchy position the player holds in the team (owner is highest).
	 * Returns {@link Integer#MIN_VALUE} for non-members so nothing is below them.
	 */
	public int getHighestPosition(UUID playerUUID, Team team) {
		MemberRoles roles = getMemberRoles(playerUUID, team);
		int highest = Integer.MIN_VALUE;
		if (roles.base() != null) highest = Math.max(highest, roles.base().position());
		for (TeamRole extra : roles.extra()) highest = Math.max(highest, extra.position());
		return highest;
	}

	public void addMemberRole(UUID playerUUID, Team team, int roleId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"INSERT OR IGNORE INTO member_roles (team_id, player_uuid, role_id) VALUES (?, ?, ?)")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			ps.setInt(3, roleId);
			ps.execute();
			invalidatePlayer(team, playerUUID);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while adding a role to a member in database.", e);
			throw new RuntimeException(e);
		}
	}

	public void removeMemberRole(UUID playerUUID, Team team, int roleId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"DELETE FROM member_roles WHERE team_id = ? AND player_uuid = ? AND role_id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			ps.setInt(3, roleId);
			ps.execute();
			invalidatePlayer(team, playerUUID);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while removing a role from a member in database.", e);
			throw new RuntimeException(e);
		}
	}


	// Replaces a player's extra roles in one transaction.

	public void setMemberRoles(UUID playerUUID, Team team, Collection<Integer> roleIds) {
		inTransaction(() -> {
			try (PreparedStatement delete = getConnection().prepareStatement(
					"DELETE FROM member_roles WHERE team_id = ? AND player_uuid = ?")) {
				delete.setString(1, team.getId().toString());
				delete.setString(2, playerUUID.toString());
				delete.execute();
			}
			try (PreparedStatement insert = getConnection().prepareStatement(
					"INSERT OR IGNORE INTO member_roles (team_id, player_uuid, role_id) VALUES (?, ?, ?)")) {
				for (int roleId : roleIds) {
					insert.setString(1, team.getId().toString());
					insert.setString(2, playerUUID.toString());
					insert.setInt(3, roleId);
					insert.addBatch();
				}
				insert.executeBatch();
			}
		});
		invalidatePlayer(team, playerUUID);
	}

	// base-role holders live in team_members, extra-role holders in member_roles
	public List<UUID> getRoleMembers(Team team, int roleId) {
		List<UUID> members = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT player_uuid FROM team_members WHERE team_id = ? AND role_id = ? " +
					"UNION SELECT player_uuid FROM member_roles WHERE team_id = ? AND role_id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setInt(2, roleId);
			ps.setString(3, team.getId().toString());
			ps.setInt(4, roleId);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) members.add(UUID.fromString(rs.getString(1)));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting role members from database.", e);
			throw new RuntimeException(e);
		}
		return members;
	}

	/**
	 * Member counts per role id in one grouped query, so the Manager GUI snapshot doesn't
	 * run a count per role (N+1). A member holding the same role twice counts once.
	 */
	public Map<Integer, Integer> countRoleMembers(Team team) {
		Map<Integer, Integer> counts = new HashMap<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT role_id, COUNT(*) AS member_count FROM (" +
					"SELECT role_id, player_uuid FROM team_members WHERE team_id = ? " +
					"UNION SELECT role_id, player_uuid FROM member_roles WHERE team_id = ?" +
					") GROUP BY role_id")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) counts.put(rs.getInt("role_id"), rs.getInt("member_count"));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while counting role members in database.", e);
			throw new RuntimeException(e);
		}
		return counts;
	}

	//Inserts a role and returns it. Use systemKey = null for a custom role.

	public TeamRole createRole(Team team, String name, int color, long permissions, int position, @Nullable String systemKey) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"INSERT INTO team_roles (team_id, name, permissions, color, position, system_key, flags) VALUES (?, ?, ?, ?, ?, ?, ?)",
				Statement.RETURN_GENERATED_KEYS)) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, name);
			ps.setLong(3, permissions);
			ps.setInt(4, color);
			ps.setInt(5, position);
			ps.setString(6, systemKey);
			ps.setInt(7, TeamRole.FLAG_MAILABLE);
			ps.executeUpdate();
			playerPermCache.remove(team.getId());
			try (ResultSet keys = ps.getGeneratedKeys()) {
				return keys.next() ? getRole(keys.getInt(1)) : null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while creating role in database.", e);
			throw new RuntimeException(e);
		}
	}

	
	// Updates every editable field of a role at once.

	public void updateRole(TeamRole role, String name, int color, long permissions, int position, int flags) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"UPDATE team_roles SET name = ?, color = ?, permissions = ?, position = ?, flags = ? WHERE id = ?")) {
			ps.setString(1, name);
			ps.setInt(2, color);
			ps.setLong(3, permissions);
			ps.setInt(4, position);
			ps.setInt(5, flags);
			ps.setInt(6, role.id());
			ps.execute();
			playerPermCache.remove(role.teamId());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating role in database.", e);
			throw new RuntimeException(e);
		}
	}


	// Deletes a custom role. System roles can't be deleted; assignments cascade.

	public void deleteRole(Team team, int roleId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"DELETE FROM team_roles WHERE id = ? AND team_id = ? AND system_key IS NULL")) {
			ps.setInt(1, roleId);
			ps.setString(2, team.getId().toString());
			ps.execute();
			playerPermCache.remove(team.getId());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting role from database.", e);
			throw new RuntimeException(e);
		}
	}


	// Moves a custom role one step in the hierarchy. +ve delta moves up, -ve away. 
	// Only custom roles are reordered; positions are then reassigned so they stay distinct.

	public void moveRole(Team team, int roleId, int delta) {
		List<TeamRole> custom = new ArrayList<>();
		for (TeamRole role : getTeamRoles(team)) {
			if (!role.isSystem()) custom.add(role);
		}
		custom.sort(Comparator.comparingInt(TeamRole::position));
		int index = -1;
		for (int i = 0; i < custom.size(); i++) {
			if (custom.get(i).id() == roleId) { index = i; break; }
		}
		int target = index + delta;
		if (index < 0 || target < 0 || target >= custom.size()) return;

		Collections.swap(custom, index, target);
		inTransaction(() -> {
			for (int i = 0; i < custom.size(); i++) {
				setRolePosition(custom.get(i).id(), 2 + i);
			}
		});
		playerPermCache.remove(team.getId());
	}

	private void setRolePosition(int roleId, int position) throws SQLException {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"UPDATE team_roles SET position = ? WHERE id = ?")) {
			ps.setInt(1, position);
			ps.setInt(2, roleId);
			ps.execute();
		}
	}

	@FunctionalInterface
	public interface SQLRunnable {
		void run() throws SQLException;
	}


	// Runs several statements as one unit, rolling back on any failure.

	public void inTransaction(SQLRunnable work) {
		try {
			Connection connection = getConnection();
			boolean previousAutoCommit = connection.getAutoCommit();
			connection.setAutoCommit(false);
			try {
				work.run();
				connection.commit();
			} catch (SQLException | RuntimeException e) {
				connection.rollback();
				throw e;
			} finally {
				connection.setAutoCommit(previousAutoCommit);
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while running a database transaction.", e);
			throw new RuntimeException(e);
		}
	}

	public Long getIndividualPermissions(Player player, Team team) {
		return getIndividualPermissions(player.getUUID(), team);
	}

	public Long getIndividualPermissions(UUID playerUUID, Team team) {
		Map<UUID, Optional<Long>> teamCache = individualPermCache.get(team.getId());
		if (teamCache != null) {
			Optional<Long> cached = teamCache.get(playerUUID);
			if (cached != null) return cached.orElse(null);
		}
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT permissions FROM player_permissions WHERE team_id = ? AND player_uuid = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			try (ResultSet rs = ps.executeQuery()) {
				Long perms = rs.next() ? rs.getLong("permissions") : null;
				individualPermCache.computeIfAbsent(team.getId(), k -> new HashMap<>())
					.put(playerUUID, Optional.ofNullable(perms));
				return perms;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting individual permissions from database.", e);
			throw new RuntimeException(e);
		}
	}

	public void setIndividualPermissions(Player player, Team team, long permissions) {
		setIndividualPermissions(player.getUUID(), team, permissions);
	}

	public void setIndividualPermissions(UUID playerUUID, Team team, long permissions) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO player_permissions (team_id, player_uuid, permissions) VALUES (?, ?, ?) " +
				"ON CONFLICT(team_id, player_uuid) DO UPDATE SET permissions = excluded.permissions")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			ps.setLong(3, permissions);
			ps.execute();
			individualPermCache.computeIfAbsent(team.getId(), k -> new HashMap<>())
				.put(playerUUID, Optional.of(permissions));
			invalidatePlayer(team, playerUUID);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while setting individual permissions in database.", e);
			throw new RuntimeException(e);
		}
	}

	public void removeIndividualPermissions(Player player, Team team) {
		removeIndividualPermissions(player.getUUID(), team);
	}

	public void removeIndividualPermissions(UUID playerUUID, Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM player_permissions WHERE team_id = ? AND player_uuid = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, playerUUID.toString());
			ps.execute();
			Map<UUID, Optional<Long>> teamCache = individualPermCache.get(team.getId());
			if (teamCache != null) teamCache.put(playerUUID, Optional.empty());
			invalidatePlayer(team, playerUUID);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while removing individual permissions in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Saves the team's designated Capital position (mirrored in the teams table for
	 * easy reads via {@link Team#getCapitolPos()}). Pass null to clear it, like when
	 * the Capital block gets broken.
	 */
	public void setCapitolPos(Team team, @Nullable BlockPos pos, @Nullable String dimension) {
		String sql = "UPDATE teams SET capitol_x = ?, capitol_y = ?, capitol_z = ?, capitol_dimension = ? WHERE id = ?";
		try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
			if (pos != null && dimension != null) {
				ps.setInt(1, pos.getX());
				ps.setInt(2, pos.getY());
				ps.setInt(3, pos.getZ());
				ps.setString(4, dimension);
			} else {
				ps.setNull(1, java.sql.Types.INTEGER);
				ps.setNull(2, java.sql.Types.INTEGER);
				ps.setNull(3, java.sql.Types.INTEGER);
				ps.setNull(4, java.sql.Types.VARCHAR);
			}
			ps.setString(5, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error setting capitol position for team " + team.getId(), e);
			throw new RuntimeException(e);
		}
	}

	// Finds the team with a capitol block at this position, or null if there isn't one.
	@Nullable
	public Team getTeamByCapitolPos(BlockPos pos, String dimension) {
		String sql = "SELECT teams.* FROM capitol_blocks " +
			"JOIN teams ON teams.id = capitol_blocks.team_id " +
			"WHERE capitol_blocks.dimension = ? AND capitol_blocks.x = ? AND capitol_blocks.y = ? AND capitol_blocks.z = ?";
		try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
			ps.setString(1, dimension);
			ps.setInt(2, pos.getX());
			ps.setInt(3, pos.getY());
			ps.setInt(4, pos.getZ());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return Team.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error looking up team by capitol position", e);
			throw new RuntimeException(e);
		}
	}

	// records a placed block and returns its row id. isCapital makes it the team's
	// Capital (clearing any old one first). extra blocks start at the given tier;
	// the Capital has no tier so pass null. name is globally unique, mayor defaults
	// to the team leader.
	public long addCapitolBlock(Team team, BlockPos pos, String dimension, boolean isCapital, @Nullable CapitolTier tier,
								String name, @Nullable UUID mayorUuid) {
		if (isCapital) {
			try (PreparedStatement ps = getConnection().prepareStatement(
				"UPDATE capitol_blocks SET is_capital = 0 WHERE team_id = ? AND is_capital = 1")) {
				ps.setString(1, team.getId().toString());
				ps.execute();
			} catch (SQLException e) {
				Capitol.LOGGER.error("Error clearing previous capital for team " + team.getId(), e);
				throw new RuntimeException(e);
			}
		}
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO capitol_blocks (team_id, dimension, x, y, z, is_capital, tier, name, mayor_uuid) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
			Statement.RETURN_GENERATED_KEYS)) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, dimension);
			ps.setInt(3, pos.getX());
			ps.setInt(4, pos.getY());
			ps.setInt(5, pos.getZ());
			ps.setInt(6, isCapital ? 1 : 0);
			if (tier == null) {
				ps.setNull(7, java.sql.Types.VARCHAR);
			} else {
				ps.setString(7, tier.name());
			}
			ps.setString(8, name);
			if (mayorUuid == null) {
				ps.setNull(9, java.sql.Types.VARCHAR);
			} else {
				ps.setString(9, mayorUuid.toString());
			}
			ps.executeUpdate();
			try (ResultSet keys = ps.getGeneratedKeys()) {
				if (!keys.next()) {
					throw new RuntimeException("Failed to retrieve generated id for capitol block");
				}
				if (isCapital) {
					setCapitolPos(team, pos, dimension);
				}
				return keys.getLong(1);
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error adding capitol block for team " + team.getId(), e);
			throw new RuntimeException(e);
		}
	}

	// is this name already used by another capitol block (any team)?
	public boolean capitolBlockNameExists(String name) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT 1 FROM capitol_blocks WHERE name = ?")) {
			ps.setString(1, name);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error checking capitol block name", e);
			throw new RuntimeException(e);
		}
	}

	// capitol blocks a player is the mayor of (cached; invalidation on any mayor change)
	public List<CapitolBlockData> getMayorBlocks(UUID playerUuid) {
		return mayorBlocksCache.computeIfAbsent(playerUuid, uuid -> {
			try (PreparedStatement ps = getConnection().prepareStatement(
					"SELECT id, team_id, dimension, x, y, z, is_capital, tier, name, mayor_uuid FROM capitol_blocks " +
						"WHERE mayor_uuid = ?")) {
				ps.setString(1, uuid.toString());
				try (ResultSet rs = ps.executeQuery()) {
					List<CapitolBlockData> blocks = new ArrayList<>();
					while (rs.next()) blocks.add(CapitolBlockData.fromResultSet(rs));
					return blocks;
				}
			} catch (SQLException e) {
				Capitol.LOGGER.error("Error while getting a player's mayoral blocks from database.", e);
				throw new RuntimeException(e);
			}
		});
	}

	/*
	 * The capitol block whose claim area contains {@code chunkPos} and whose mayor is
	 * {@code playerUuid}, or null. Uses the cached mayoral-block list, no SQL on the
	 * hot path beyond the first lookup.
	 */
	@Nullable
	public Long getMayorBlockAt(UUID playerUuid, ChunkPos chunkPos, Level level, Team team) {
		String dim = level.dimension().location().toString();
		for (CapitolBlockData block : getMayorBlocks(playerUuid)) {
			if (!block.dimension().equals(dim)) continue;
			if (!block.teamId().equals(team.getId())) continue;
			ChunkPos blockChunk = new ChunkPos(block.pos());
			int radius = block.claimRadius();
			if (Math.abs(blockChunk.x - chunkPos.x) <= radius && Math.abs(blockChunk.z - chunkPos.z) <= radius) {
				return block.id();
			}
		}
		return null;
	}

	// The team's scoped mayor role, or null if it somehow has none.
	@Nullable
	public TeamRole getMayorRole(Team team) {
		return getRoleByName(team, TeamRole.MAYOR_ROLE_NAME);
	}

	// Drops every cache entry for {@code playerUuid}'s mayoral blocks.
	public void invalidateMayorCache(UUID playerUuid) {
		mayorBlocksCache.remove(playerUuid);
	}

	// sets who runs a block (mayor). pass null to clear.
	public void setCapitolBlockMayor(long capitolBlockId, @Nullable UUID mayorUuid) {
		// the old and new mayor's cached block lists are both stale now
		mayorBlocksCache.clear();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE capitol_blocks SET mayor_uuid = ? WHERE id = ?")) {
			if (mayorUuid == null) {
				ps.setNull(1, java.sql.Types.VARCHAR);
			} else {
				ps.setString(1, mayorUuid.toString());
			}
			ps.setLong(2, capitolBlockId);
			ps.executeUpdate();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error setting mayor for capitol block " + capitolBlockId, e);
			throw new RuntimeException(e);
		}
	}

	// the player that owns the team, found by system key rather than role name
	@Nullable
	public UUID getTeamLeader(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT team_members.player_uuid FROM team_members " +
					"JOIN team_roles ON team_roles.id = team_members.role_id " +
					"WHERE team_members.team_id = ? AND team_roles.system_key = 'owner' LIMIT 1")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? UUID.fromString(rs.getString(1)) : null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team leader from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns the id of the team's Capital capitol block, or null if it has none (not possible?). 
	 */
	@Nullable
	public Long getCapitalBlockId(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT id FROM capitol_blocks WHERE team_id = ? AND is_capital = 1 LIMIT 1")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getLong(1) : null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting capital block from database.", e);
			throw new RuntimeException(e);
		}
	}

	//disband requests / approvals / lock

	public long getDisbandLockUntil(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT disband_lock_until FROM teams WHERE id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getLong(1) : 0L;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while reading disband lock from database.", e);
			throw new RuntimeException(e);
		}
	}

	public void setDisbandLockUntil(Team team, long until) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"UPDATE teams SET disband_lock_until = ? WHERE id = ?")) {
			ps.setLong(1, until);
			ps.setString(2, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while writing disband lock to database.", e);
			throw new RuntimeException(e);
		}
	}

	@Nullable
	public DisbandRequest getDisbandRequest(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT requested_by, requested_at FROM disband_requests WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (!rs.next()) return null;
				return new DisbandRequest(team.getId(), UUID.fromString(rs.getString("requested_by")), rs.getLong("requested_at"));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while reading disband request from database.", e);
			throw new RuntimeException(e);
		}
	}

	public void upsertDisbandRequest(Team team, UUID requestedBy, long requestedAt) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"INSERT INTO disband_requests (team_id, requested_by, requested_at) VALUES (?, ?, ?) " +
					"ON CONFLICT(team_id) DO UPDATE SET requested_by = excluded.requested_by, requested_at = excluded.requested_at")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, requestedBy.toString());
			ps.setLong(3, requestedAt);
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while writing disband request to database.", e);
			throw new RuntimeException(e);
		}
	}

	public void deleteDisbandRequest(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"DELETE FROM disband_requests WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting disband request from database.", e);
			throw new RuntimeException(e);
		}
	}

	// player -> approved (true) / denied (false). Absent = not yet responded.
	public Map<UUID, Boolean> getDisbandApprovals(Team team) {
		Map<UUID, Boolean> approvals = new HashMap<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT player_uuid, approved FROM disband_approvals WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) approvals.put(UUID.fromString(rs.getString("player_uuid")), rs.getBoolean("approved"));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while reading disband approvals from database.", e);
			throw new RuntimeException(e);
		}
		return approvals;
	}

	public void setDisbandApproval(Team team, UUID player, boolean approved) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"INSERT INTO disband_approvals (team_id, player_uuid, approved) VALUES (?, ?, ?) " +
					"ON CONFLICT(team_id, player_uuid) DO UPDATE SET approved = excluded.approved")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, player.toString());
			ps.setBoolean(3, approved);
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while writing disband approval to database.", e);
			throw new RuntimeException(e);
		}
	}

	public void deleteDisbandApproval(Team team, UUID player) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"DELETE FROM disband_approvals WHERE team_id = ? AND player_uuid = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, player.toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting disband approval from database.", e);
			throw new RuntimeException(e);
		}
	}

	public void clearDisbandApprovals(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"DELETE FROM disband_approvals WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while clearing disband approvals from database.", e);
			throw new RuntimeException(e);
		}
	}

	// mail

	//Inserts one mail row plus a recipient row for each player, in a transaction.
	public long insertMail(@Nullable UUID senderUuid, @Nullable UUID senderTeamId, @Nullable UUID targetTeamId,
						   String subject, String body, boolean external, Collection<UUID> recipients) {
		long[] mailId = {-1L};
		long sentAt = System.currentTimeMillis();
		inTransaction(() -> {
			long id;
			try (PreparedStatement ps = getConnection().prepareStatement(
					"INSERT INTO mail (sender_uuid, sender_team_id, target_team_id, subject, body, sent_at, external) VALUES (?, ?, ?, ?, ?, ?, ?)",
					Statement.RETURN_GENERATED_KEYS)) {
				ps.setString(1, senderUuid == null ? null : senderUuid.toString());
				ps.setString(2, senderTeamId == null ? null : senderTeamId.toString());
				ps.setString(3, targetTeamId == null ? null : targetTeamId.toString());
				ps.setString(4, subject);
				ps.setString(5, body);
				ps.setLong(6, sentAt);
				ps.setBoolean(7, external);
				ps.executeUpdate();
				try (ResultSet keys = ps.getGeneratedKeys()) {
					if (!keys.next()) throw new SQLException("No mail id returned");
					id = keys.getLong(1);
				}
			}
			try (PreparedStatement ps = getConnection().prepareStatement(
					"INSERT OR IGNORE INTO mail_recipients (mail_id, recipient_uuid, is_read, deleted) VALUES (?, ?, 0, 0)")) {
				for (UUID recipient : recipients) {
					ps.setLong(1, id);
					ps.setString(2, recipient.toString());
					ps.addBatch();
				}
				ps.executeBatch();
			}
			// keep each inbox inside the number of boxes the Manager GUI can show
			for (UUID recipient : recipients) trimInbox(recipient, MailLimits.INBOX_CAPACITY);
			mailId[0] = id;
		});
		// trimming can drop an unread mail, so let the next read recount instead of guessing
		for (UUID recipient : recipients) unreadMailCache.remove(recipient);
		return mailId[0];
	}

	// Drops a recipient's oldest inbox mails until at most capacity remain
	private void trimInbox(UUID playerUuid, int capacity) {
		try {
			try (PreparedStatement ps = getConnection().prepareStatement(
					"DELETE FROM mail_recipients WHERE recipient_uuid = ? AND deleted = 1")) {
				ps.setString(1, playerUuid.toString());
				ps.executeUpdate();
			}
			int excess = countInboxMail(playerUuid) - Math.max(0, capacity);
			if (excess > 0) {
				try (PreparedStatement ps = getConnection().prepareStatement(
						"DELETE FROM mail_recipients WHERE recipient_uuid = ? AND mail_id IN (" +
							"SELECT mail.id FROM mail JOIN mail_recipients ON mail_recipients.mail_id = mail.id " +
								"WHERE mail_recipients.recipient_uuid = ? AND mail_recipients.deleted = 0 " +
								"ORDER BY mail.sent_at ASC, mail.id ASC LIMIT ?)")) {
					ps.setString(1, playerUuid.toString());
					ps.setString(2, playerUuid.toString());
					ps.setInt(3, excess);
					ps.executeUpdate();
				}
			}
			// only bodies no recipient still holds are removed, so mail to two people survives one eviction
			try (PreparedStatement ps = getConnection().prepareStatement(
					"DELETE FROM mail WHERE id NOT IN (SELECT DISTINCT mail_id FROM mail_recipients)")) {
				ps.execute();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while trimming a mail inbox in database.", e);
			throw new RuntimeException(e);
		}
	}

	public List<MailHeader> getInboxPage(UUID playerUuid, int page, int size) {
		List<MailHeader> headers = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT mail.id, mail.sender_uuid, mail.sender_team_id, mail.target_team_id, mail.subject, mail.sent_at, mail.external, mail_recipients.is_read, " +
					"(SELECT COUNT(*) FROM mail_recipients r WHERE r.mail_id = mail.id AND r.deleted = 0) AS recipients " +
					"FROM mail JOIN mail_recipients ON mail_recipients.mail_id = mail.id " +
					"WHERE mail_recipients.recipient_uuid = ? AND mail_recipients.deleted = 0 " +
					"ORDER BY mail.sent_at DESC LIMIT ? OFFSET ?")) {
			ps.setString(1, playerUuid.toString());
			ps.setInt(2, size);
			ps.setInt(3, Math.max(0, page) * size);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) headers.add(readHeader(rs, rs.getBoolean("is_read")));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while reading mail inbox from database.", e);
			throw new RuntimeException(e);
		}
		return headers;
	}

	public List<MailHeader> getSentPage(UUID playerUuid, int page, int size) {
		List<MailHeader> headers = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT id, sender_uuid, sender_team_id, target_team_id, subject, sent_at, external, " +
					"(SELECT COUNT(*) FROM mail_recipients r WHERE r.mail_id = mail.id AND r.deleted = 0) AS recipients " +
					"FROM mail WHERE sender_uuid = ? ORDER BY sent_at DESC LIMIT ? OFFSET ?")) {
			ps.setString(1, playerUuid.toString());
			ps.setInt(2, size);
			ps.setInt(3, Math.max(0, page) * size);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) headers.add(readHeader(rs, true));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while reading sent mail from database.", e);
			throw new RuntimeException(e);
		}
		return headers;
	}

	private MailHeader readHeader(ResultSet rs, boolean read) throws SQLException {
		return new MailHeader(
			rs.getLong("id"),
			nullableUuid(rs.getString("sender_uuid")),
			nullableUuid(rs.getString("sender_team_id")),
			nullableUuid(rs.getString("target_team_id")),
			rs.getString("subject"),
			rs.getLong("sent_at"),
			read,
			rs.getBoolean("external"),
			rs.getInt("recipients")
		);
	}

	//Body is only returned to the sender or a recipient.
	@Nullable
	public MailBody getMailBody(long mailId, UUID viewer) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT id, sender_uuid, sender_team_id, subject, body, sent_at, external FROM mail " +
					"WHERE id = ? AND (sender_uuid = ? OR EXISTS (" +
					"SELECT 1 FROM mail_recipients WHERE mail_recipients.mail_id = mail.id AND mail_recipients.recipient_uuid = ? AND mail_recipients.deleted = 0))")) {
			ps.setLong(1, mailId);
			ps.setString(2, viewer.toString());
			ps.setString(3, viewer.toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (!rs.next()) return null;
				return new MailBody(
					rs.getLong("id"),
					nullableUuid(rs.getString("sender_uuid")),
					nullableUuid(rs.getString("sender_team_id")),
					rs.getString("subject"),
					rs.getString("body"),
					rs.getLong("sent_at"),
					rs.getBoolean("external")
				);
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while reading mail body from database.", e);
			throw new RuntimeException(e);
		}
	}

	public void markMailRead(long mailId, UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"UPDATE mail_recipients SET is_read = 1 WHERE mail_id = ? AND recipient_uuid = ? AND is_read = 0")) {
			ps.setLong(1, mailId);
			ps.setString(2, playerUuid.toString());
			if (ps.executeUpdate() > 0) unreadMailCache.computeIfPresent(playerUuid, (k, v) -> Math.max(0, v - 1));
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while marking mail read in database.", e);
			throw new RuntimeException(e);
		}
	}

	public void deleteMailFor(long mailId, UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"UPDATE mail_recipients SET deleted = 1 WHERE mail_id = ? AND recipient_uuid = ? AND deleted = 0 AND is_read = 0")) {
			ps.setLong(1, mailId);
			ps.setString(2, playerUuid.toString());
			if (ps.executeUpdate() > 0) unreadMailCache.computeIfPresent(playerUuid, (k, v) -> Math.max(0, v - 1));
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting mail in database.", e);
			throw new RuntimeException(e);
		}
		try (PreparedStatement ps = getConnection().prepareStatement(
				"UPDATE mail_recipients SET deleted = 1 WHERE mail_id = ? AND recipient_uuid = ? AND deleted = 0 AND is_read = 1")) {
			ps.setLong(1, mailId);
			ps.setString(2, playerUuid.toString());
			ps.executeUpdate();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting read mail in database.", e);
			throw new RuntimeException(e);
		}
	}

	public int countUnreadMail(UUID playerUuid) {
		Integer cached = unreadMailCache.get(playerUuid);
		if (cached != null) return cached;
		int unread;
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT COUNT(*) FROM mail_recipients WHERE recipient_uuid = ? AND is_read = 0 AND deleted = 0")) {
			ps.setString(1, playerUuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				unread = rs.next() ? rs.getInt(1) : 0;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while counting unread mail in database.", e);
			throw new RuntimeException(e);
		}
		unreadMailCache.put(playerUuid, unread);
		return unread;
	}

	public int countInboxMail(UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT COUNT(*) FROM mail_recipients WHERE recipient_uuid = ? AND deleted = 0")) {
			ps.setString(1, playerUuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getInt(1) : 0;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while counting inbox mail in database.", e);
			throw new RuntimeException(e);
		}
	}

	// Brings every existing inbox down to capacity
	public void trimAllInboxes(int capacity) {
		List<UUID> recipients = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
				"SELECT DISTINCT recipient_uuid FROM mail_recipients")) {
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) recipients.add(UUID.fromString(rs.getString(1)));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while listing mail inboxes to trim.", e);
			throw new RuntimeException(e);
		}
		if (recipients.isEmpty()) return;
		inTransaction(() -> {
			for (UUID recipient : recipients) trimInbox(recipient, capacity);
		});
		unreadMailCache.clear();
	}

	public void purgeMailOlderThan(long cutoffMillis) {
		try (PreparedStatement ps = getConnection().prepareStatement("DELETE FROM mail WHERE sent_at < ?")) {
			ps.setLong(1, cutoffMillis);
			ps.execute();
			unreadMailCache.clear();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while purging old mail from database.", e);
			throw new RuntimeException(e);
		}
	}

	@Nullable
	private static UUID nullableUuid(@Nullable String value) {
		return value == null || value.isEmpty() ? null : UUID.fromString(value);
	}

	/**
	 * Removes a destroyed capitol block's record. If it was the team's Capital,
	 * the Capital designation is cleared so the next placed capitol block becomes
	 * the new Capital.
	 */
	public void removeCapitolBlock(Team team, BlockPos pos, String dimension) {
		boolean wasCapital = false;
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT is_capital FROM capitol_blocks WHERE team_id = ? AND dimension = ? AND x = ? AND y = ? AND z = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, dimension);
			ps.setInt(3, pos.getX());
			ps.setInt(4, pos.getY());
			ps.setInt(5, pos.getZ());
			try (ResultSet rs = ps.executeQuery()) {
				wasCapital = rs.next() && rs.getInt("is_capital") == 1;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error reading capitol block for team " + team.getId(), e);
			throw new RuntimeException(e);
		}
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM capitol_blocks WHERE team_id = ? AND dimension = ? AND x = ? AND y = ? AND z = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, dimension);
			ps.setInt(3, pos.getX());
			ps.setInt(4, pos.getY());
			ps.setInt(5, pos.getZ());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error removing capitol block for team " + team.getId(), e);
			throw new RuntimeException(e);
		}
		if (wasCapital) {
			setCapitolPos(team, null, null);
		}
		// the block's mayor list is stale now
		mayorBlocksCache.clear();
	}

	/**
	 * Returns true if the team currently has a designated Capital capitol block.
	 */
	public boolean teamHasCapital(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT 1 FROM capitol_blocks WHERE team_id = ? AND is_capital = 1")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error checking for team capital " + team.getId(), e);
			throw new RuntimeException(e);
		}
	}

	// all of a team's capitol blocks in a dimension
	public List<CapitolBlockData> getTeamCapitolBlocks(Team team, String dimension) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT id, team_id, dimension, x, y, z, is_capital, tier, name, mayor_uuid FROM capitol_blocks " +
				"WHERE team_id = ? AND dimension = ?")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, dimension);
			try (ResultSet rs = ps.executeQuery()) {
				List<CapitolBlockData> blocks = new ArrayList<>();
				while (rs.next()) blocks.add(CapitolBlockData.fromResultSet(rs));
				return blocks;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error getting capitol blocks for team " + team.getId(), e);
			throw new RuntimeException(e);
		}
	}

	// gets a capitol block record by position, or null if there isn't one
	@Nullable
	public CapitolBlockData getCapitolBlock(BlockPos pos, String dimension) {
		String sql = "SELECT id, team_id, dimension, x, y, z, is_capital, tier, name, mayor_uuid FROM capitol_blocks " +
			"WHERE dimension = ? AND x = ? AND y = ? AND z = ?";
		try (PreparedStatement ps = getConnection().prepareStatement(sql)) {
			ps.setString(1, dimension);
			ps.setInt(2, pos.getX());
			ps.setInt(3, pos.getY());
			ps.setInt(4, pos.getZ());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return CapitolBlockData.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error looking up capitol block by position", e);
			throw new RuntimeException(e);
		}
	}

	// one capitol block by its row id, or null
	@Nullable
	public CapitolBlockData getCapitolBlockById(long capitolBlockId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT id, team_id, dimension, x, y, z, is_capital, tier, name, mayor_uuid FROM capitol_blocks WHERE id = ?")) {
			ps.setLong(1, capitolBlockId);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? CapitolBlockData.fromResultSet(rs) : null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error looking up capitol block by id " + capitolBlockId, e);
			throw new RuntimeException(e);
		}
	}

	// bumps a block up to the given (higher) tier
	public void setCapitolBlockTier(long capitolBlockId, CapitolTier tier) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE capitol_blocks SET tier = ? WHERE id = ?")) {
			ps.setString(1, tier.name());
			ps.setLong(2, capitolBlockId);
			ps.executeUpdate();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error upgrading capitol block " + capitolBlockId, e);
			throw new RuntimeException(e);
		}
	}

	// re-points every chunk the team owns in a square radius (in chunks) at this
	// block. leaves unclaimed chunks alone. returns the chunks that got moved.
	public List<ChunkPos> transferClaimedChunksToCapitolBlock(Team team, Level level, BlockPos pos, long capitolBlockId, int chunkRadius) {
		String dim = level.dimension().location().toString();
		ChunkPos center = new ChunkPos(pos);
		List<ChunkPos> transferred = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE chunks SET capitol_block_id = ? " +
				"WHERE dimension = ? AND chunk_x = ? AND chunk_z = ? AND team_id = ? " +
				"AND (capitol_block_id IS NULL OR capitol_block_id <> ?)")) {
			for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
				for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
					ChunkPos chunkPos = new ChunkPos(center.x + dx, center.z + dz);
					ps.setLong(1, capitolBlockId);
					ps.setString(2, dim);
					ps.setInt(3, chunkPos.x);
					ps.setInt(4, chunkPos.z);
					ps.setString(5, team.getId().toString());
					ps.setLong(6, capitolBlockId);
					if (ps.executeUpdate() > 0) transferred.add(chunkPos);
				}
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error transferring chunks to capitol block " + capitolBlockId, e);
			throw new RuntimeException(e);
		}
		return transferred;
	}

	// which capitol block a chunk falls under, or null for a plain claim
	@Nullable
	public Long getCapitolBlockIdForChunk(ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT capitol_block_id FROM chunks WHERE dimension = ? AND chunk_x = ? AND chunk_z = ?")) {
			ps.setString(1, dim);
			ps.setInt(2, chunkPos.x);
			ps.setInt(3, chunkPos.z);
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) {
					long id = rs.getLong("capitol_block_id");
					return rs.wasNull() ? null : id;
				}
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error looking up capitol block id for chunk", e);
			throw new RuntimeException(e);
		}
	}

	// Number of chunks a capitol block currently controls in one dimension.
	public int countChunksForCapitolBlock(long capitolBlockId, String dimension) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT COUNT(*) FROM chunks WHERE capitol_block_id = ? AND dimension = ?")) {
			ps.setLong(1, capitolBlockId);
			ps.setString(2, dimension);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getInt(1) : 0;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error counting chunks of capitol block " + capitolBlockId, e);
			throw new RuntimeException(e);
		}
	}

	// unclaims everything this block owns and drops the team's claim count.
	// returns the removed chunk positions so callers can push border updates.
	public List<ChunkPos> unclaimCapitolBlockChunks(Team team, long capitolBlockId, String dimension) {
		List<ChunkPos> removed = new ArrayList<>();
		try (PreparedStatement select = getConnection().prepareStatement(
			"SELECT chunk_x, chunk_z FROM chunks WHERE capitol_block_id = ? AND dimension = ?")) {
			select.setLong(1, capitolBlockId);
			select.setString(2, dimension);
			try (ResultSet rs = select.executeQuery()) {
				while (rs.next()) {
					removed.add(new ChunkPos(rs.getInt("chunk_x"), rs.getInt("chunk_z")));
				}
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error reading chunks of capitol block " + capitolBlockId, e);
			throw new RuntimeException(e);
		}
		if (removed.isEmpty()) return removed;

		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM chunks WHERE capitol_block_id = ? AND dimension = ?")) {
			ps.setLong(1, capitolBlockId);
			ps.setString(2, dimension);
			ps.executeUpdate();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error unclaiming chunks of capitol block " + capitolBlockId, e);
			throw new RuntimeException(e);
		}

		Map<Long, Optional<Team>> dimCache = chunkOwnerCache.get(dimension);
		if (dimCache != null) {
			for (ChunkPos pos : removed) {
				dimCache.put(pos.toLong(), Optional.empty());
			}
		}
		updateCurrentClaims(team, -removed.size());
		return removed;
	}

	/**
	 * Claims a chunk for a team by inserting it into the {@code chunks} table
	 * and incrementing the team's {@code current_claims} counter.
	 *
	 * @param team     the team claiming the chunk
	 * @param chunkPos the chunk position to claim
	 * @param level    the dimension/level the chunk is in
	 */
	public void claimChunk(Team team, ChunkPos chunkPos, Level level) {
		claimChunk(team, chunkPos, level, null);
	}

	// same as above, but ties the chunk to a capitol block (null = plain claim)
	public void claimChunk(Team team, ChunkPos chunkPos, Level level, @Nullable Long capitolBlockId) {
		String dim = level.dimension().location().toString();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO chunks (dimension, chunk_x, chunk_z, team_id, force_loaded, capitol_block_id) VALUES (?, ?, ?, ?, ?, ?)")) {
			ps.setString(1, dim);
			ps.setInt(2, chunkPos.x);
			ps.setInt(3, chunkPos.z);
			ps.setString(4, team.getId().toString());
			ps.setBoolean(5, false);
			if (capitolBlockId == null) {
				ps.setNull(6, java.sql.Types.INTEGER);
			} else {
				ps.setLong(6, capitolBlockId);
			}
			ps.execute();
			chunkOwnerCache.computeIfAbsent(dim, k -> new HashMap<>())
				.put(chunkPos.toLong(), Optional.of(team));
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while inserting chunk into database.", e);
			throw new RuntimeException(e);
		}
		updateCurrentClaims(team, 1);
	}

	// is the chunk inside one of the team's capitol block claim areas?
	public boolean isChunkInCapitolBlockRadius(Team team, ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		for (CapitolBlockData block : getTeamCapitolBlocks(team, dim)) {
			ChunkPos blockChunk = new ChunkPos(block.pos());
			int radius = block.claimRadius();
			if (Math.abs(blockChunk.x - chunkPos.x) <= radius && Math.abs(blockChunk.z - chunkPos.z) <= radius) {
				return true;
			}
		}
		return false;
	}

	// can this team claim here? chunk has to touch one they already own,
	// or (with no claims yet) sit inside a capitol block's claim area
	public boolean isChunkAdjacentToOwnClaim(Team team, ChunkPos chunkPos, Level level) {
		if (team.getCurrentClaims() <= 0) return isChunkInCapitolBlockRadius(team, chunkPos, level);
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			ChunkPos neighbor = new ChunkPos(chunkPos.x + dir.getStepX(), chunkPos.z + dir.getStepZ());
			Team owner = getChunkOwner(neighbor, level);
			if (owner != null && owner.getId().equals(team.getId())) return true;
		}
		return false;
	}

	// would unclaiming chunkPos leave any of the team's other chunks unable to
	// reach a capitol block through same-team chunks? seeds are chunks inside a
	// capitol block radius; with no seeds there is nothing to anchor to so we allow it
	public boolean wouldOrphanClaims(Team team, ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		Set<Long> remaining = new HashSet<>();
		for (ClaimedChunk chunk : getTeamChunks(team)) {
			if (!chunk.dimension().equals(dim)) continue;
			long key = ChunkPos.asLong(chunk.chunkX(), chunk.chunkZ());
			if (key != chunkPos.toLong()) remaining.add(key);
		}
		if (remaining.isEmpty()) return false;

		Deque<Long> queue = new ArrayDeque<>();
		Set<Long> reached = new HashSet<>();
		for (long key : remaining) {
			if (isChunkInCapitolBlockRadius(team, new ChunkPos(key), level) && reached.add(key)) queue.add(key);
		}
		if (reached.isEmpty()) return false;

		while (!queue.isEmpty()) {
			ChunkPos current = new ChunkPos(queue.poll());
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				long neighbor = ChunkPos.asLong(current.x + dir.getStepX(), current.z + dir.getStepZ());
				if (remaining.contains(neighbor) && reached.add(neighbor)) queue.add(neighbor);
			}
		}
		return reached.size() != remaining.size();
	}

	/**
	 * Unclaims a chunk by removing it from the {@code chunks} table
	 * and decrementing the owning team's {@code current_claims} counter.
	 * Any sub-claim that extends into the chunk is deleted as well.
	 *
	 * @param team     the team that owns the chunk
	 * @param chunkPos the chunk position to unclaim
	 * @param level    the dimension/level the chunk is in
	 * @return the sub-claims that were removed because they intersected the chunk
	 */
	public List<SubClaim> unclaimChunk(Team team, ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM chunks WHERE dimension = ? AND chunk_x = ? AND chunk_z = ?")) {
			ps.setString(1, dim);
			ps.setInt(2, chunkPos.x);
			ps.setInt(3, chunkPos.z);
			ps.execute();
			Map<Long, Optional<Team>> dimCache = chunkOwnerCache.get(dim);
			if (dimCache != null) dimCache.put(chunkPos.toLong(), Optional.empty());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting chunk from database.", e);
			throw new RuntimeException(e);
		}
		List<SubClaim> removed = deleteSubClaimsIntersectingChunk(dim, chunkPos.x, chunkPos.z);
		updateCurrentClaims(team, -1);
		return removed;
	}

	/**
	 * Returns all chunks claimed by a team.
	 *
	 * @param team the team to query
	 * @return list of {@link ClaimedChunk}s (may be empty)
	 */
	public List<ClaimedChunk> getTeamChunks(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM chunks WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				List<ClaimedChunk> chunks = new ArrayList<>();
				while (rs.next()) chunks.add(ClaimedChunk.fromResultSet(rs));
				return chunks;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team chunks from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Removes all chunk claims for a team and resets its {@code current_claims} to 0.
	 *
	 * @param team the team whose chunks should be unclaimed
	 */
	public void unclaimAllChunks(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM chunks WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting all chunks for team from database.", e);
			throw new RuntimeException(e);
		}
		// sub-claims can only exist inside the team's own claims, so unclaiming
		// every chunk removes every sub-claim the team had
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM sub_claims WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.execute();
			clearSubClaimCache();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting all sub-claims for team from database.", e);
			throw new RuntimeException(e);
		}
		UUID teamId = team.getId();
		chunkOwnerCache.values().forEach(dimCache ->
			dimCache.entrySet().removeIf(e -> e.getValue().isPresent() && e.getValue().get().getId().equals(teamId)));
		resetCurrentClaims(team);
	}

	public List<ClaimedChunk> getTeamForceloadedChunks(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT dimension, chunk_x, chunk_z FROM chunks WHERE team_id = ? AND force_loaded = 1")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				List<ClaimedChunk> chunks = new ArrayList<>();
				while (rs.next()) chunks.add(ClaimedChunk.fromResultSet(rs));
				return chunks;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error getting forceloaded chunks for team " + team.getId(), e);
			throw new RuntimeException(e);
		}
	}

	public List<ClaimedChunk> getAllForceloadedChunks() {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM chunks WHERE force_loaded = ?")) {
			ps.setBoolean(1, true);
			try (ResultSet rs = ps.executeQuery()) {
				List<ClaimedChunk> chunks = new ArrayList<>();
				while (rs.next()) chunks.add(ClaimedChunk.fromResultSet(rs));
				return chunks;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting force loaded chunks from database.", e);
			throw new RuntimeException(e);
		}
	}

	public boolean isChunkForceloaded(ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT force_loaded FROM chunks WHERE dimension = ? AND chunk_x = ? AND chunk_z = ?")) {
			ps.setString(1, dim);
			ps.setInt(2, chunkPos.x);
			ps.setInt(3, chunkPos.z);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() && rs.getBoolean("force_loaded");
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while checking chunk forceload state from database.", e);
			throw new RuntimeException(e);
		}
	}

	public boolean toggleChunkForceload(Team team, ChunkPos chunkPos, Level level) {
		String dim = level.dimension().location().toString();
		boolean current;
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT force_loaded FROM chunks WHERE dimension = ? AND chunk_x = ? AND chunk_z = ?")) {
			ps.setString(1, dim);
			ps.setInt(2, chunkPos.x);
			ps.setInt(3, chunkPos.z);
			try (ResultSet rs = ps.executeQuery()) {
				if (!rs.next()) return false;
				current = rs.getBoolean("force_loaded");
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while reading chunk forceload state from database.", e);
			throw new RuntimeException(e);
		}
		boolean newState = !current;
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE chunks SET force_loaded = ? WHERE dimension = ? AND chunk_x = ? AND chunk_z = ?")) {
			ps.setBoolean(1, newState);
			ps.setString(2, dim);
			ps.setInt(3, chunkPos.x);
			ps.setInt(4, chunkPos.z);
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating chunk forceload state in database.", e);
			throw new RuntimeException(e);
		}
		return newState;
	}

	public int getTeamForceloadedCount(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT COUNT(*) FROM chunks WHERE team_id = ? AND force_loaded = 1")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getInt(1) : 0;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while counting forceloaded chunks for team from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Checks whether a specific protection is enabled for a team
	 * using the {@code team_permissions} bitfield.
	 */
	public boolean isProtectionEnabled(Team team, TeamProtection protection) {
		Long cached = teamPermissionsCache.get(team.getId());
		if (cached != null) return protection.hasProtection(cached);
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT team_permissions FROM teams WHERE id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) {
					long bits = rs.getLong("team_permissions");
					teamPermissionsCache.put(team.getId(), bits);
					return protection.hasProtection(bits);
				}
				return protection.getConfigDefault();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while checking team protection", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Toggles a protection bit in the {@code team_permissions} bitfield.
	 * Returns the new enabled state.
	 */
	public boolean toggleProtection(Team team, TeamProtection protection) {
		boolean newState;
		try (PreparedStatement select = getConnection().prepareStatement(
			"SELECT team_permissions FROM teams WHERE id = ?")) {
			select.setString(1, team.getId().toString());
			try (ResultSet rs = select.executeQuery()) {
				if (!rs.next()) return protection.getConfigDefault();
				long bits = rs.getLong("team_permissions");
				bits = protection.toggle(bits);
				newState = protection.hasProtection(bits);

				try (PreparedStatement update = getConnection().prepareStatement(
					"UPDATE teams SET team_permissions = ? WHERE id = ?")) {
					update.setLong(1, bits);
					update.setString(2, team.getId().toString());
					update.execute();
				}
				teamPermissionsCache.put(team.getId(), bits);
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while toggling team protection", e);
			throw new RuntimeException(e);
		}
		return newState;
	}

	/**
	 * Retrieves a claimed chunk record by position and dimension.
	 *
	 * @param chunkPos the chunk position
	 * @param level    the dimension/level the chunk is in
	 * @return the {@link ClaimedChunk}, or {@code null} if unclaimed
	 */
	public ClaimedChunk getChunk(ChunkPos chunkPos, Level level) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM chunks WHERE dimension = ? AND chunk_x = ? AND chunk_z = ?")) {
			ps.setString(1, level.dimension().location().toString());
			ps.setInt(2, chunkPos.x);
			ps.setInt(3, chunkPos.z);
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return ClaimedChunk.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting chunk from database.", e);
			throw new RuntimeException(e);
		}
	}

	private void updateCurrentClaims(Team team, int delta) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE teams SET current_claims = current_claims + ? WHERE id = ?")) {
			ps.setInt(1, delta);
			ps.setString(2, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while updating current_claims for team.", e);
			throw new RuntimeException(e);
		}
	}

	private void resetCurrentClaims(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE teams SET current_claims = 0 WHERE id = ?")) {
			ps.setString(1, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while resetting current_claims for team.", e);
			throw new RuntimeException(e);
		}
	}


	// --- War System ---

	/**
	 * Registers a new war between two teams. Does nothing (and returns false)
	 * if the teams are the same or a war between them already exists in
	 * either direction.
	 *
	 * @return {@code true} if the war was created
	 */
	public boolean addWar(Team declaring, Team receiving) {
		if (declaring.getId().equals(receiving.getId())) return false;
		if (warExists(declaring.getId(), receiving.getId())) return false;
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO wars (declaring_team_id, receiving_team_id, time_of_creation) VALUES (?, ?, ?)")) {
			ps.setString(1, declaring.getId().toString());
			ps.setString(2, receiving.getId().toString());
			ps.setLong(3, System.currentTimeMillis() / 1000);
			ps.execute();
			return true;
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while adding war to database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Checks whether a war exists between two teams, in either direction.
	 */
	public boolean warExists(UUID teamA, UUID teamB) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT 1 FROM wars WHERE (declaring_team_id = ? AND receiving_team_id = ?) " +
				"OR (declaring_team_id = ? AND receiving_team_id = ?)")) {
			ps.setString(1, teamA.toString());
			ps.setString(2, teamB.toString());
			ps.setString(3, teamB.toString());
			ps.setString(4, teamA.toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while checking war existence in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Removes a war by its two team ids.
	 */
	public void removeWar(UUID declaringTeamId, UUID receivingTeamId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM wars WHERE declaring_team_id = ? AND receiving_team_id = ?")) {
			ps.setString(1, declaringTeamId.toString());
			ps.setString(2, receivingTeamId.toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while removing war from database.", e);
			throw new RuntimeException(e);
		}
	}

	// all wars, with team names joined in and display stats computed
	public List<War> getAllWars() {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT wars.declaring_team_id, wars.receiving_team_id, wars.time_of_creation, " +
				"declarer.name AS declaring_team_name, receiver.name AS receiving_team_name " +
				"FROM wars " +
				"JOIN teams declarer ON declarer.id = wars.declaring_team_id " +
				"JOIN teams receiver ON receiver.id = wars.receiving_team_id")) {
			try (ResultSet rs = ps.executeQuery()) {
				List<War> wars = new ArrayList<>();
				while (rs.next()) {
					War war = War.fromResultSet(rs);
					wars.add(enrichWar(war));
				}
				return wars;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting all wars from database.", e);
			throw new RuntimeException(e);
		}
	}

	// the war between two teams, if any (in either direction)
	@javax.annotation.Nullable
	public War getWar(UUID teamA, UUID teamB) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT wars.declaring_team_id, wars.receiving_team_id, wars.time_of_creation, " +
				"declarer.name AS declaring_team_name, receiver.name AS receiving_team_name " +
				"FROM wars " +
				"JOIN teams declarer ON declarer.id = wars.declaring_team_id " +
				"JOIN teams receiver ON receiver.id = wars.receiving_team_id " +
				"WHERE (wars.declaring_team_id = ? AND wars.receiving_team_id = ?) " +
				"OR (wars.declaring_team_id = ? AND wars.receiving_team_id = ?)")) {
			ps.setString(1, teamA.toString());
			ps.setString(2, teamB.toString());
			ps.setString(3, teamB.toString());
			ps.setString(4, teamA.toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (!rs.next()) return null;
				return enrichWar(War.fromResultSet(rs));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting war from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * All wars the team is a direct participant in (declaring or receiving).
	 * Ally-participation is included through {@link #getTeamAndAllies}.
	 */
	public List<War> getWarsForTeam(Team team) {
		return getAllWars().stream()
			.filter(war -> war.isParticipant(team.getId()))
			.toList();
	}

	// fills in the participant/chunk/capitol counts used by the war display
	private War enrichWar(War war) {
		Team declaring = getTeam(war.declaringTeamId());
		Team receiving = getTeam(war.receivingTeamId());
		if (declaring == null || receiving == null) return war;

		int declaringSidePlayers = getTeamAndAllies(declaring).stream()
			.mapToInt(team -> getTeamMembers(team).size())
			.sum();
		int receivingSidePlayers = getTeamAndAllies(receiving).stream()
			.mapToInt(team -> getTeamMembers(team).size())
			.sum();

		int receivingChunks = getTeamChunks(receiving).size();
		int receivingCapitols = getTeamCapitolBlockCount(receiving);

		return new War(
			war.declaringTeamId(), war.receivingTeamId(), war.timeOfCreation(),
			war.declaringTeamName(), war.receivingTeamName(),
			declaringSidePlayers, receivingSidePlayers,
			receivingChunks, receivingCapitols
		);
	}

	/**
	 * Returns the team plus all of its allies (both directions).
	 */
	public List<Team> getTeamAndAllies(Team team) {
		List<Team> teams = new ArrayList<>();
		teams.add(team);
		for (Team ally : getAllies(team)) {
			if (!teams.contains(ally)) teams.add(ally);
		}
		return teams;
	}

	/**
	 * All teams that have an ally relationship with the given team (either direction).
	 */
	public List<Team> getAllies(Team team) {
		UUID teamId = team.getId();
		List<UUID> allyIds = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT ally_id FROM allies WHERE team_id = ? UNION SELECT team_id FROM allies WHERE ally_id = ?")) {
			ps.setString(1, teamId.toString());
			ps.setString(2, teamId.toString());
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) allyIds.add(UUID.fromString(rs.getString(1)));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting allies from database.", e);
			throw new RuntimeException(e);
		}
		return allyIds.stream().map(this::getTeam).filter(Objects::nonNull).toList();
	}

	/**
	 * Declares an ally relationship between two teams (directional row; reads are bidirectional).
	 */
	public void addAlly(Team team, Team ally) {
		if (team.getId().equals(ally.getId())) return;
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT OR IGNORE INTO allies (team_id, ally_id) VALUES (?, ?)")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, ally.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while adding ally to database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Removes an ally relationship between two teams (either direction).
	 */
	public void removeAlly(Team team, Team ally) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM allies WHERE (team_id = ? AND ally_id = ?) OR (team_id = ? AND ally_id = ?)")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, ally.getId().toString());
			ps.setString(3, ally.getId().toString());
			ps.setString(4, team.getId().toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while removing ally from database.", e);
			throw new RuntimeException(e);
		}
	}

	// number of capitol blocks a team owns (any dimension)
	public int getTeamCapitolBlockCount(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT COUNT(*) FROM capitol_blocks WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getInt(1) : 0;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while counting capitol blocks for team " + team.getId(), e);
			throw new RuntimeException(e);
		}
	}


	//Sable Stuff

	public ClaimedSubLevel getSubLevel(UUID id) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM sub_levels WHERE id = ?")) {
			ps.setString(1, id.toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return ClaimedSubLevel.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting sub level from database.", e);
			throw new RuntimeException(e);
		}
	}

	public void claimSubLevel(UUID id, Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO sub_levels (id, team_id) VALUES (?,?)")) {
			ps.setString(1, id.toString());
			ps.setString(2, team.getId().toString());
			ps.execute();
			subLevelOwnerCache.put(id, Optional.of(team));
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while adding SubLevel to database.", e);
			throw new RuntimeException(e);
		}
	}

	public void removeSubLevel(UUID id) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM sub_levels WHERE id = ?")) {
			ps.setString(1, id.toString());
			ps.execute();
			subLevelOwnerCache.put(id, Optional.empty());
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting SubLevel from database.", e);
			throw new RuntimeException(e);
		}
	}

	public Team getSubLevelOwner(UUID id) {
		Optional<Team> cached = subLevelOwnerCache.get(id);
		if (cached != null) return cached.orElse(null);
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT teams.id, teams.name, teams.color, teams.tag, teams.current_claims, teams.max_claims, teams.team_permissions, teams.description, teams.created_at, teams.capitol_x, teams.capitol_y, teams.capitol_z, teams.capitol_dimension " +
				"FROM sub_levels " +
				"JOIN teams ON teams.id = sub_levels.team_id " +
				"WHERE sub_levels.id = ?")) {
			ps.setString(1, id.toString());
			try (ResultSet rs = ps.executeQuery()) {
				Team team = rs.next() ? Team.fromResultSet(rs) : null;
				subLevelOwnerCache.put(id, Optional.ofNullable(team));
				return team;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting sub_level owner", e);
			throw new RuntimeException(e);
		}
	}


	//Sub-Claim Stuff
	//Inserts a new sub-claim into the {@code sub_claims} table.
	public void addSubClaim(SubClaim subClaim) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO sub_claims (id, team_id, name, dimension, min_x, min_y, min_z, max_x, max_y, max_z, owner_uuid, permissions, protections) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
			ps.setString(1, subClaim.id().toString());
			ps.setString(2, subClaim.teamId().toString());
			ps.setString(3, subClaim.name());
			ps.setString(4, subClaim.dimension());
			ps.setInt(5, subClaim.minX());
			ps.setInt(6, subClaim.minY());
			ps.setInt(7, subClaim.minZ());
			ps.setInt(8, subClaim.maxX());
			ps.setInt(9, subClaim.maxY());
			ps.setInt(10, subClaim.maxZ());
			ps.setString(11, subClaim.ownerUuid() != null ? subClaim.ownerUuid().toString() : "");
			ps.setLong(12, subClaim.permissions());
			ps.setLong(13, subClaim.protections());
			ps.execute();
			clearSubClaimCache();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while inserting sub-claim into database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Deletes a sub-claim by its UUID.
	 *
	 * @param id the sub-claim's UUID
	 */
	public void removeSubClaim(UUID id) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM sub_claims WHERE id = ?")) {
			ps.setString(1, id.toString());
			ps.execute();
			clearSubClaimCache();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting sub-claim from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Deletes every sub-claim that extends in any way into the given chunk
	 * (a chunk covers a full 16×16 column of blocks, so only x/z matter).
	 *
	 * @param dimension the dimension the chunk is in
	 * @param chunkX    the chunk's x coordinate
	 * @param chunkZ    the chunk's z coordinate
	 * @return the deleted sub-claims
	 */
	public List<SubClaim> deleteSubClaimsIntersectingChunk(String dimension, int chunkX, int chunkZ) {
		int minBlockX = chunkX * 16;
		int minBlockZ = chunkZ * 16;
		int maxBlockX = minBlockX + 15;
		int maxBlockZ = minBlockZ + 15;
		String sql = "SELECT * FROM sub_claims WHERE dimension = ? AND max_x >= ? AND min_x <= ? AND max_z >= ? AND min_z <= ?";
		List<SubClaim> removed = new ArrayList<>();
		try (PreparedStatement select = getConnection().prepareStatement(sql)) {
			select.setString(1, dimension);
			select.setInt(2, minBlockX);
			select.setInt(3, maxBlockX);
			select.setInt(4, minBlockZ);
			select.setInt(5, maxBlockZ);
			try (ResultSet rs = select.executeQuery()) {
				while (rs.next()) removed.add(SubClaim.fromResultSet(rs));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while finding sub-claims intersecting chunk from database.", e);
			throw new RuntimeException(e);
		}
		if (removed.isEmpty()) return removed;
		try (PreparedStatement delete = getConnection().prepareStatement(
			"DELETE FROM sub_claims WHERE dimension = ? AND max_x >= ? AND min_x <= ? AND max_z >= ? AND min_z <= ?")) {
			delete.setString(1, dimension);
			delete.setInt(2, minBlockX);
			delete.setInt(3, maxBlockX);
			delete.setInt(4, minBlockZ);
			delete.setInt(5, maxBlockZ);
			delete.execute();
			clearSubClaimCache();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while deleting sub-claims intersecting chunk from database.", e);
			throw new RuntimeException(e);
		}
		return removed;
	}

	/**
	 * Returns all sub-claims belonging to a team.
	 *
	 * @param team the team to query
	 * @return list of {@link SubClaim}s (may be empty)
	 */
	public List<SubClaim> getTeamSubClaims(Team team) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM sub_claims WHERE team_id = ?")) {
			ps.setString(1, team.getId().toString());
			try (ResultSet rs = ps.executeQuery()) {
				List<SubClaim> subClaims = new ArrayList<>();
				while (rs.next()) subClaims.add(SubClaim.fromResultSet(rs));
				return subClaims;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team sub-claims from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns one player's own custom sub-tabs in a team, oldest first, so the Manager GUI's tab row keeps
	 * its order. The tabs are personal: a team's members never see each other's.
	 *
	 * @param team      the team to query
	 * @param ownerUuid the player whose tabs are wanted
	 * @return list of {@link TeamSubTab}s (may be empty)
	 */
	public List<TeamSubTab> getTeamSubTabs(Team team, UUID ownerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM team_sub_tabs WHERE team_id = ? AND owner_uuid = ? ORDER BY id ASC")) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, ownerUuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				List<TeamSubTab> tabs = new ArrayList<>();
				while (rs.next()) tabs.add(new TeamSubTab(rs.getInt("id"), rs.getString("name"), rs.getInt("color")));
				return tabs;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting team sub-tabs from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Inserts a player's sub-tab and returns it, or null when they are already at
	 * TeamSubTab.MAX_PER_PLAYER tabs or already have one under that name.
	 */
	@Nullable
	public TeamSubTab createTeamSubTab(Team team, UUID ownerUuid, String name, int colour) {
		List<TeamSubTab> existing = getTeamSubTabs(team, ownerUuid);
		if (existing.size() >= TeamSubTab.MAX_PER_PLAYER) return null;
		for (TeamSubTab tab : existing) {
			if (tab.name().equalsIgnoreCase(name)) return null;
		}
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT INTO team_sub_tabs (team_id, owner_uuid, name, color) VALUES (?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
			ps.setString(1, team.getId().toString());
			ps.setString(2, ownerUuid.toString());
			ps.setString(3, name);
			ps.setInt(4, colour);
			ps.executeUpdate();
			try (ResultSet keys = ps.getGeneratedKeys()) {
				return keys.next() ? new TeamSubTab(keys.getInt(1), name, colour) : null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while creating team sub-tab in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Renames (and recolours) one of a player's own sub-tabs, provided it still belongs to them and
	 * no other of their tabs already holds the name.
	 *
	 * @param team      the team the tab must belong to
	 * @param ownerUuid the player the tab must belong to
	 * @param id        the tab's database id
	 * @param name      the new name filter
	 * @param colour    index into the GUI sheet's five colours
	 * @return the updated tab, or {@code null} when it is gone or the name is taken
	 */
	@Nullable
	public TeamSubTab renameTeamSubTab(Team team, UUID ownerUuid, int id, String name, int colour) {
		List<TeamSubTab> existing = getTeamSubTabs(team, ownerUuid);
		boolean found = false;
		for (TeamSubTab tab : existing) {
			if (tab.id() == id) {
				found = true;
			} else if (tab.name().equalsIgnoreCase(name)) {
				return null;
			}
		}
		if (!found) return null;
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE team_sub_tabs SET name = ?, color = ? WHERE id = ? AND owner_uuid = ?")) {
			ps.setString(1, name);
			ps.setInt(2, colour);
			ps.setInt(3, id);
			ps.setString(4, ownerUuid.toString());
			if (ps.executeUpdate() == 0) return null;
			return new TeamSubTab(id, name, colour);
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while renaming team sub-tab in database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * Deletes one of a player's own sub-tabs. Scoped to the team and the player, so a forged id
	 * cannot touch another team's or another player's tab.
	 *
	 * @return whether a row was removed
	 */
	public boolean deleteTeamSubTab(Team team, UUID ownerUuid, int id) {
		for (TeamSubTab tab : getTeamSubTabs(team, ownerUuid)) {
			if (tab.id() != id) continue;
			try (PreparedStatement ps = getConnection().prepareStatement(
				"DELETE FROM team_sub_tabs WHERE id = ? AND owner_uuid = ?")) {
				ps.setInt(1, id);
				ps.setString(2, ownerUuid.toString());
				return ps.executeUpdate() > 0;
			} catch (SQLException e) {
				Capitol.LOGGER.error("Error while deleting team sub-tab in database.", e);
				throw new RuntimeException(e);
			}
		}
		return false;
	}

	/**
	 * Returns the first sub-claim whose volume contains the given position, or null if none.
	 *
	 * @param dimension the dimension the position is in
	 * @param x         the x coordinate
	 * @param y         the y coordinate
	 * @param z         the z coordinate
	 * @return the containing {@link SubClaim}, or {@code null} if none
	 */
	public SubClaim getSubClaimAt(String dimension, int x, int y, int z) {
		int chunkX = Math.floorDiv(x, 16);
		int chunkZ = Math.floorDiv(z, 16);
		for (SubClaim subClaim : getSubClaimsInChunk(dimension, chunkX, chunkZ)) {
			if (subClaim.contains(x, y, z)) return subClaim;
		}
		return null;
	}

	/** Returns every sub-claim overlapping the given chunk in {@code dimension}, cached per chunk. */
	public List<SubClaim> getSubClaimsInChunk(String dimension, int chunkX, int chunkZ) {
		Map<Long, List<SubClaim>> dimCache = subClaimChunkCache.computeIfAbsent(dimension, k -> new ConcurrentHashMap<>());
		long key = ChunkPos.asLong(chunkX, chunkZ);
		List<SubClaim> cached = dimCache.get(key);
		if (cached != null) return cached;

		int minBlockX = chunkX * 16;
		int minBlockZ = chunkZ * 16;
		int maxBlockX = minBlockX + 15;
		int maxBlockZ = minBlockZ + 15;
		List<SubClaim> result = new ArrayList<>();
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM sub_claims WHERE dimension = ? AND max_x >= ? AND min_x <= ? AND max_z >= ? AND min_z <= ?")) {
			ps.setString(1, dimension);
			ps.setInt(2, minBlockX);
			ps.setInt(3, maxBlockX);
			ps.setInt(4, minBlockZ);
			ps.setInt(5, maxBlockZ);
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) result.add(SubClaim.fromResultSet(rs));
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while loading sub-claims for chunk from database.", e);
			throw new RuntimeException(e);
		}
		dimCache.put(key, result);
		return result;
	}

	// one sub-claim by id, or null
	public SubClaim getSubClaim(UUID id) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM sub_claims WHERE id = ?")) {
			ps.setString(1, id.toString());
			try (ResultSet rs = ps.executeQuery()) {
				if (rs.next()) return SubClaim.fromResultSet(rs);
				return null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting sub-claim from database.", e);
			throw new RuntimeException(e);
		}
	}

	/**
	 * One page of a team's sub-claims for the directory, optionally filtered to one
	 * owner and/or a name fragment.
	 *
	 * @param team        the team to list for
	 * @param page        0-based page index
	 * @param size        rows per page
	 * @param ownerFilter only sub-claims owned by this player (null = everyone)
	 * @param nameQuery   case-insensitive name fragment (null/blank = any)
	 */
	public List<SubClaim> getTeamSubClaimsPage(Team team, int page, int size, @Nullable UUID ownerFilter, @Nullable String nameQuery) {
		StringBuilder sql = new StringBuilder("SELECT * FROM sub_claims WHERE team_id = ?");
		if (ownerFilter != null) sql.append(" AND owner_uuid = ?");
		if (nameQuery != null && !nameQuery.isBlank()) sql.append(" AND name LIKE ? COLLATE NOCASE");
		sql.append(" ORDER BY name LIMIT ? OFFSET ?");
		try (PreparedStatement ps = getConnection().prepareStatement(sql.toString())) {
			int index = 1;
			ps.setString(index++, team.getId().toString());
			if (ownerFilter != null) ps.setString(index++, ownerFilter.toString());
			if (nameQuery != null && !nameQuery.isBlank()) ps.setString(index++, "%" + nameQuery + "%");
			ps.setInt(index++, size);
			ps.setInt(index, Math.max(0, page) * size);
			try (ResultSet rs = ps.executeQuery()) {
				List<SubClaim> subClaims = new ArrayList<>();
				while (rs.next()) subClaims.add(SubClaim.fromResultSet(rs));
				return subClaims;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting a page of team sub-claims from database.", e);
			throw new RuntimeException(e);
		}
	}

	// Number of sub-claims a team owns, same filters as the directory page.
	public int countTeamSubClaims(Team team, @Nullable UUID ownerFilter, @Nullable String nameQuery) {
		StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM sub_claims WHERE team_id = ?");
		if (ownerFilter != null) sql.append(" AND owner_uuid = ?");
		if (nameQuery != null && !nameQuery.isBlank()) sql.append(" AND name LIKE ? COLLATE NOCASE");
		try (PreparedStatement ps = getConnection().prepareStatement(sql.toString())) {
			int index = 1;
			ps.setString(index++, team.getId().toString());
			if (ownerFilter != null) ps.setString(index++, ownerFilter.toString());
			if (nameQuery != null && !nameQuery.isBlank()) ps.setString(index++, "%" + nameQuery + "%");
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getInt(1) : 0;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while counting team sub-claims in database.", e);
			throw new RuntimeException(e);
		}
	}

	//Number of sub-claims a player owns.
	public int countSubClaimsOwnedBy(UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT COUNT(*) FROM sub_claims WHERE owner_uuid = ?")) {
			ps.setString(1, playerUuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getInt(1) : 0;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while counting sub-claims owned by player in database.", e);
			throw new RuntimeException(e);
		}
	}

	// all sub-claims owned by a player
	public List<SubClaim> getSubClaimsOwnedBy(UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM sub_claims WHERE owner_uuid = ?")) {
			ps.setString(1, playerUuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				List<SubClaim> subClaims = new ArrayList<>();
				while (rs.next()) subClaims.add(SubClaim.fromResultSet(rs));
				return subClaims;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting sub-claims owned by player from database.", e);
			throw new RuntimeException(e);
		}
	}

	// all sub-claims on the server
	public List<SubClaim> getAllSubClaims() {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT * FROM sub_claims")) {
			try (ResultSet rs = ps.executeQuery()) {
				List<SubClaim> result = new ArrayList<>();
				while (rs.next()) result.add(SubClaim.fromResultSet(rs));
				return result;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting all sub claims", e);
			throw new RuntimeException(e);
		}
	}

	// overwrite the sub-claim's member permission bitfield
	public void setSubClaimPermissions(UUID subClaimId, long permissions) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE sub_claims SET permissions = ? WHERE id = ?")) {
			ps.setLong(1, permissions);
			ps.setString(2, subClaimId.toString());
			ps.execute();
			clearSubClaimCache();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while setting sub-claim permissions in database.", e);
			throw new RuntimeException(e);
		}
	}

	// one player's custom permission bits on a sub-claim, or null when they carry no override
	@Nullable
	public Long getSubClaimPlayerPermission(UUID subClaimId, UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT permissions FROM sub_claim_player_permissions WHERE sub_claim_id = ? AND player_uuid = ?")) {
			ps.setString(1, subClaimId.toString());
			ps.setString(2, playerUuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getLong("permissions") : null;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting a sub-claim player permission from database.", e);
			throw new RuntimeException(e);
		}
	}

	// every per-player override on one sub-claim, keyed by player
	public Map<UUID, Long> getSubClaimPlayerPermissions(UUID subClaimId) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT player_uuid, permissions FROM sub_claim_player_permissions WHERE sub_claim_id = ?")) {
			ps.setString(1, subClaimId.toString());
			try (ResultSet rs = ps.executeQuery()) {
				Map<UUID, Long> overrides = new LinkedHashMap<>();
				while (rs.next()) overrides.put(UUID.fromString(rs.getString("player_uuid")), rs.getLong("permissions"));
				return overrides;
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while getting sub-claim player permissions from database.", e);
			throw new RuntimeException(e);
		}
	}

	// add or overwrite one player's override on a sub-claim
	public void setSubClaimPlayerPermission(UUID subClaimId, UUID playerUuid, long permissions) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"INSERT OR REPLACE INTO sub_claim_player_permissions (sub_claim_id, player_uuid, permissions) VALUES (?, ?, ?)")) {
			ps.setString(1, subClaimId.toString());
			ps.setString(2, playerUuid.toString());
			ps.setLong(3, permissions);
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while setting a sub-claim player permission in database.", e);
			throw new RuntimeException(e);
		}
	}

	// drop one player's override, so they fall back to the sub-claim's shared bits
	public void removeSubClaimPlayerPermission(UUID subClaimId, UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"DELETE FROM sub_claim_player_permissions WHERE sub_claim_id = ? AND player_uuid = ?")) {
			ps.setString(1, subClaimId.toString());
			ps.setString(2, playerUuid.toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while removing a sub-claim player permission from database.", e);
			throw new RuntimeException(e);
		}
	}

	// overwrite the sub-claim's protection bitfield
	public void setSubClaimProtections(UUID subClaimId, long protections) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"UPDATE sub_claims SET protections = ? WHERE id = ?")) {
			ps.setLong(1, protections);
			ps.setString(2, subClaimId.toString());
			ps.execute();
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while setting sub-claim protections in database.", e);
			throw new RuntimeException(e);
		}
	}

	// flip a permission bit; returns the new state
	public boolean toggleSubClaimPermission(UUID subClaimId, Permission permission) {
		boolean newState;
		try (PreparedStatement select = getConnection().prepareStatement(
			"SELECT permissions FROM sub_claims WHERE id = ?")) {
			select.setString(1, subClaimId.toString());
			try (ResultSet rs = select.executeQuery()) {
				if (!rs.next()) return false;
				long bits = rs.getLong("permissions");
				bits = permission.toggle(bits);
				newState = permission.hasPermission(bits);

				try (PreparedStatement update = getConnection().prepareStatement(
					"UPDATE sub_claims SET permissions = ? WHERE id = ?")) {
					update.setLong(1, bits);
					update.setString(2, subClaimId.toString());
					update.execute();
				}
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while toggling sub-claim permission", e);
			throw new RuntimeException(e);
		}
		clearSubClaimCache();
		return newState;
	}

	// does this player own the sub-claim?
	public boolean isSubClaimOwner(UUID subClaimId, UUID playerUuid) {
		try (PreparedStatement ps = getConnection().prepareStatement(
			"SELECT 1 FROM sub_claims WHERE id = ? AND owner_uuid = ?")) {
			ps.setString(1, subClaimId.toString());
			ps.setString(2, playerUuid.toString());
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next();
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while checking sub-claim ownership in database.", e);
			throw new RuntimeException(e);
		}
	}

	// flip a protection bit; returns the new state
	public boolean toggleSubClaimProtection(UUID subClaimId, SubClaimProtection protection) {
		boolean newState;
		try (PreparedStatement select = getConnection().prepareStatement(
			"SELECT protections FROM sub_claims WHERE id = ?")) {
			select.setString(1, subClaimId.toString());
			try (ResultSet rs = select.executeQuery()) {
				if (!rs.next()) return false;
				long bits = rs.getLong("protections");
				bits = protection.toggle(bits);
				newState = protection.hasProtection(bits);

				try (PreparedStatement update = getConnection().prepareStatement(
					"UPDATE sub_claims SET protections = ? WHERE id = ?")) {
					update.setLong(1, bits);
					update.setString(2, subClaimId.toString());
					update.execute();
				}
			}
		} catch (SQLException e) {
			Capitol.LOGGER.error("Error while toggling sub-claim protection", e);
			throw new RuntimeException(e);
		}
		clearSubClaimCache();
		return newState;
	}
}
