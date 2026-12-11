package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.common.data.Permission;
import net.minecraft.network.chat.Component;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

//the sections

/**
 * One hanging ribbon. Declaration order is the column order, which puts the "Team" in the middle
 * with "Members" and "Roles" to its left. {@code needed} is what the viewer must hold to see all 
 * ribbons, so nobody sees a section they cannot use.
 */
enum Section {

	MEMBERS("members", 0, Permission.KICK_MEMBERS, Permission.ASSIGN_ROLES, Permission.MANAGE_ROLES, Permission.INVITE_MEMBERS),
	ROLES("roles", 2, Permission.MANAGE_ROLES),
	TEAM("team", 1),
	MAIL("mail", 3),
	SUBCLAIMS("subclaims", 4);

	final String id;
	final int colour;
	final Permission[] needed;

	Section(String id, int colour, Permission... needed) {
		this.id = id;
		this.colour = colour;
		this.needed = needed;
	}

	int colour() {
		return colour;
	}

	// The column this section owns. Fixed, so hiding a gated ribbon cannot shuffle the row
	int column() {
		return ordinal();
	}

	// Ungated sections are for everyone in the team; the rest need certain permissions.
	boolean visible(long permissions) {
		if (needed.length == 0) return true;
		for (Permission permission : needed) {
			if (permission.hasPermission(permissions)) return true;
		}
		return false;
	}

	Component title() {
		return Component.translatable("screen.capitol.manager.tab." + id);
	}
}
