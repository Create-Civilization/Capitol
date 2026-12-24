package com.createcivilization.capitol.client.gui.manager;

import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

// One section of the Manager (team, members, roles, mail, sub-claims) with the state and layout that belong to it.
// The screen keeps the ribbons and the shared bits and asks the open section the same five things, whatever it is:
// add its interactables, draw it, answer a click on its rows, say which list the wheel scrolls, and forget its
// open page. Sections are named <Name>Section, held by the screen as <name>Section, and use <SECTION>_TAB_* for tabs.
abstract class ManagerSection {

	final CapitolManagerMenu m;

	ManagerSection(CapitolManagerMenu m) {
		this.m = m;
	}

	// adds the section's tabs, fields and buttons to the screen
	abstract void addPage();

	// draws what the interactables do not draw themselves
	abstract void render(GuiGraphics guiGraphics, int mouseX, int mouseY);

	// a click on one of the page's own rows; true when it was used
	boolean clickRows(int x, int y) {
		return false;
	}

	// the list the wheel moves at this point, or null
	@Nullable
	Scroll scrollAt(int x, int y) {
		return null;
	}

	// the screen leaves the section, so whatever page it had open closes
	void reset() {}
}
