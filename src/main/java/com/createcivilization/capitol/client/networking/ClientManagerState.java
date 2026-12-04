package com.createcivilization.capitol.client.networking;

import com.createcivilization.capitol.common.data.Team;
import com.createcivilization.capitol.common.networking.packets.S2COpenManagerGui;
import org.jetbrains.annotations.Nullable;

// The last Manager GUI snapshot the server sent
public final class ClientManagerState {

	@Nullable
	private static Team team;
	private static long permissions = 0L;
	private static boolean mailEnabled;
	private static boolean mailExternal;
	private static int mailSubjectMax;
	private static int mailBodyMax;

	private ClientManagerState() {}

	public static void apply(S2COpenManagerGui payload) {
		team = payload.team();
		permissions = payload.playerPermissions();
		mailEnabled = payload.mailEnabled();
		mailExternal = payload.mailExternal();
		mailSubjectMax = payload.mailSubjectMax();
		mailBodyMax = payload.mailBodyMax();
	}

	public static boolean hasTeam() {
		return team != null;
	}

	@Nullable
	public static Team team() {
		return team;
	}

	public static long permissions() {
		return permissions;
	}

	public static boolean mailEnabled() {
		return mailEnabled;
	}

	public static boolean mailExternal() {
		return mailExternal;
	}

	public static int mailSubjectMax() {
		return mailSubjectMax;
	}

	public static int mailBodyMax() {
		return mailBodyMax;
	}

	public static void clear() {
		team = null;
		permissions = 0L;
		mailEnabled = false;
		mailExternal = false;
		mailSubjectMax = 0;
		mailBodyMax = 0;
	}
}
