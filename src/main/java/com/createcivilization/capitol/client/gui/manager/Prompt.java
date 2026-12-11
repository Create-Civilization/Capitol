package com.createcivilization.capitol.client.gui.manager;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import java.util.Locale;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// What the panel's modal is asking for: a username, a new name, or a confirmation
enum Prompt {
	ADD_PLAYER, RENAME_CLAIM, DELETE_CLAIM, REMOVE_PLAYER;

	// The two prompts that type into a field; the other two only ask once more
	boolean asksForText() {
		return this == ADD_PLAYER || this == RENAME_CLAIM;
	}

	String titleKey() {
		return "screen.capitol.manager.panel." + name().toLowerCase(Locale.ROOT) + "_title";
	}
}
