package com.createcivilization.capitol.client.gui.manager;

// Small sums for laying the Manager's pages out, so a row is placed relative to the one next to it
// rather than at a number of its own. Knows nothing about Minecraft.
public final class ManagerLayout {

	private ManagerLayout() {}

	// the y just under something at y that is height tall, with a gap after it
	public static int below(int y, int height, int gap) {
		return y + height + gap;
	}

	// the y of something height tall that sits a gap above the line at y
	public static int above(int y, int gap, int height) {
		return y - gap - height;
	}

	// how far in from the container's left edge something width wide sits to be in the middle
	public static int centred(int container, int width) {
		return (container - width) / 2;
	}

	public static boolean inside(int x, int y, int boxX, int boxY, int width, int height) {
		return x >= boxX && x < boxX + width && y >= boxY && y < boxY + height;
	}

	// how many rows of one pitch fit between two lines
	public static int rowsBetween(int topY, int bottomY, int pitch) {
		return Math.max(0, (bottomY - topY) / pitch);
	}
}
