package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.jetbrains.annotations.Nullable;

// The keyboard's way into a scrolling list. Tab lands on it, Up and Down walk the rows (scrolling as needed, and
// handing focus on at either end), and Enter or Space presses the row like a click on it. It has no box of its own,
// so the mouse never meets it; the row it sits on is drawn by the list itself through Scroll.shown.
final class ListCursor implements Interactable {

	final CapitolManagerMenu m;
	final String id;
	final Scrollbar bar;
	final int rowX, rowHeight;

	ListCursor(CapitolManagerMenu m, String id, Scrollbar bar, int rowX, int rowHeight) {
		this.m = m;
		this.id = id;
		this.bar = bar;
		this.rowX = rowX;
		this.rowHeight = rowHeight;
	}

	Scroll window() {
		return bar.scroll;
	}

	int total() {
		return bar.totalRows.getAsInt();
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		Scroll scroll = window();
		int total = total();
		scroll.showCursor = total > 0 && m.isFocusedItem(this);
		if (!scroll.showCursor) return;
		scroll.clamp(total, bar.visible());
		// landing on the list starts at its top visible row
		if (scroll.cursor < 0 || scroll.cursor >= total) scroll.cursor = Math.min(scroll.offset, total - 1);
		reveal();
	}

	// Scrolls just far enough to keep the cursor row on the page
	void reveal() {
		Scroll scroll = window();
		int visible = bar.visible();
		if (scroll.cursor < scroll.offset) scroll.offset = scroll.cursor;
		else if (scroll.cursor >= scroll.offset + visible) scroll.offset = scroll.cursor - visible + 1;
	}

	@Override
	public boolean keyFocused(int keyCode, int modifiers) {
		Scroll scroll = window();
		int total = total();
		if (total == 0) return false;
		int at = scroll.cursor < 0 ? 0 : scroll.cursor;
		if (keyCode == GLFW.GLFW_KEY_DOWN && at < total - 1) scroll.cursor = at + 1;
		else if (keyCode == GLFW.GLFW_KEY_UP && at > 0) scroll.cursor = at - 1;
		else return false;
		reveal();
		return true;
	}

	// A click on the middle of the cursor row, which the screen answers like any other click on it
	@Override
	public void activate() {
		Scroll scroll = window();
		if (scroll.cursor < 0 || scroll.cursor >= total()) return;
		reveal();
		int y = bar.trackTop + (scroll.cursor - scroll.offset) * bar.pitch + rowHeight / 2;
		// the click may rebuild the page, so the screen hands focus back to the list that comes after it
		m.refocusList = id;
		m.clickPageRows(rowX + 2, y);
	}

	@Override
	public @Nullable Component narration() {
		return Component.translatable("screen.capitol.manager.list.row", window().cursor + 1, total());
	}

	@Override
	public boolean focusable() {
		return total() > 0;
	}

	@Override
	public boolean outlined() {
		return false;
	}

	@Override
	public BoundingBox getBoundingBox() {
		return new BoundingBox(-1, -1, -2, -2);
	}

	@Override
	public int getX() {
		return rowX;
	}

	@Override
	public int getY() {
		return bar.trackTop;
	}

	@Override
	public void setX(int x) {
	}

	@Override
	public void setY(int y) {
	}

	@Override
	public void hide() {
	}

	@Override
	public void show() {
	}

	@Override
	public boolean isHidden() {
		return false;
	}
}
