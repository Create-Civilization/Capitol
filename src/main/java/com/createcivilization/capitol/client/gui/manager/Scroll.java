package com.createcivilization.capitol.client.gui.manager;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// scrolling

// One list's window: how many of its rows are parked above what the page shows
final class Scroll {

	int offset;

	// The row the keyboard sits on, and whether a list's cursor currently has focus
	int cursor = -1;
	boolean showCursor;

	// The row to highlight: the keyboard's while the list has focus, else the one under the mouse
	int shown(int mouseRow) {
		return showCursor && cursor >= 0 ? cursor : mouseRow;
	}

	// Parks the window inside the list once its length or the window's own size has moved
	void clamp(int total, int visible) {
		offset = Math.max(0, Math.min(offset, Math.max(0, total - visible)));
	}
}
