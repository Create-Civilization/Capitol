package com.createcivilization.capitol.client.gui.manager;

// The one way the Manager walks a scrolling list: the window of rows its Scroll has parked on the page.
// Drawing a list and finding the row under the mouse both go through here, so they can never disagree.
final class RowList {

	private RowList() {}

	interface Row {
		void at(int index, int y);
	}

	// Calls row for each visible row, top first, with the row's index and its top y
	static void visit(Scroll scroll, int total, int visible, int topY, int pitch, Row row) {
		scroll.clamp(total, visible);
		int y = topY;
		for (int i = 0; i < visible && scroll.offset + i < total; i++, y += pitch) row.at(scroll.offset + i, y);
	}

	// The index of the visible row whose box holds mouseY, or -1 when it is in a gap or past the list
	static int hit(Scroll scroll, int total, int visible, int topY, int pitch, int height, double mouseY) {
		scroll.clamp(total, visible);
		int y = topY;
		for (int i = 0; i < visible && scroll.offset + i < total; i++, y += pitch) {
			if (mouseY >= y && mouseY < y + height) return scroll.offset + i;
		}
		return -1;
	}
}
