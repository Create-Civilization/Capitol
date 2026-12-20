package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import java.util.function.IntSupplier;

// A list's scroll bar: a recessed track with a thumb that rides it. For a list of rows it is also the keyboard's
// way in: Tab lands on it, Up and Down walk the rows (handing focus on at either end), and Enter or Space presses
// the row like a click on it. The cursor row is drawn by the list itself through Scroll.shown.
final class Scrollbar extends ManagerWidget {
	final CapitolManagerMenu m;

	final Scroll scroll;
	final IntSupplier totalRows;
	final int trackX, trackTop, trackBottom, pitch;
	boolean dragging;
	// set by rows(): which list this is, where its rows start and how tall each is
	@Nullable String id;
	int rowX, rowHeight;

	Scrollbar(CapitolManagerMenu m, Scroll scroll, IntSupplier totalRows, int trackX, int trackTop, int trackBottom, int pitch) {
		this.m = m;
		this.scroll = scroll;
		this.totalRows = totalRows;
		this.trackX = trackX;
		this.trackTop = trackTop;
		this.trackBottom = trackBottom;
		this.pitch = pitch;
	}

	Scrollbar rows(String id, int rowX, int rowHeight) {
		this.id = id;
		this.rowX = rowX;
		this.rowHeight = rowHeight;
		return this;
	}

	int visible() {
		return Math.max(1, (trackBottom - trackTop) / pitch);
	}

	// A bar with nothing to scroll is not drawn and takes no clicks, so lists stay untouched
	boolean needed() {
		return totalRows.getAsInt() > visible();
	}

	int thumbHeight() {
		int span = trackBottom - trackTop;
		return Math.max(6, (int) ((long) span * visible() / Math.max(1, totalRows.getAsInt())));
	}

	int thumbY() {
		// the offset is clamped here as well, so the very first frame can never overrun the track
		scroll.clamp(totalRows.getAsInt(), visible());
		int travel = (trackBottom - trackTop) - thumbHeight();
		int maxOffset = Math.max(1, totalRows.getAsInt() - visible());
		return trackTop + (int) ((long) travel * scroll.offset / maxOffset);
	}

	@Override
	public int getX() {
		return trackX;
	}

	@Override
	public int getY() {
		return trackTop;
	}

	@Override
	public BoundingBox getBoundingBox() {
		if (!needed()) return new BoundingBox(0, 0, 0, 0);
		// the whole track answers, so a press anywhere on it parks the thumb under the cursor
		return new BoundingBox(trackX - 1, trackTop, trackX + SCROLLBAR_WIDTH + 1, trackBottom);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		updateCursor();
		if (!needed()) return;
		guiGraphics.fill(trackX, trackTop, trackX + SCROLLBAR_WIDTH, trackBottom, SEARCH_EDGE);
		guiGraphics.fill(trackX + 1, trackTop + 1, trackX + SCROLLBAR_WIDTH - 1, trackBottom - 1, SEARCH_FILL);
		int thumb = thumbHeight();
		guiGraphics.fill(trackX, thumbY(), trackX + SCROLLBAR_WIDTH, thumbY() + thumb, SEARCH_INK);
	}

	@Override
	public Interactable clickStart(int x, int y) {
		if (!needed()) return null;
		dragging = true;
		drag(x, y);
		return this;
	}

	@Override
	public void drag(int x, int y) {
		if (!dragging) return;
		int travel = (trackBottom - trackTop) - thumbHeight();
		int maxOffset = Math.max(0, totalRows.getAsInt() - visible());
		if (travel <= 0 || maxOffset <= 0) {
			scroll.offset = 0;
			return;
		}
		int parked = Math.min(travel, Math.max(0, y - trackTop - thumbHeight() / 2));
		scroll.offset = (int) Math.round((double) parked * maxOffset / travel);
	}

	@Override
	public void clickRelease(int x, int y) {
		dragging = false;
	}

	// Tracks whether the keyboard is on this list, and keeps its row on the page
	void updateCursor() {
		int total = totalRows.getAsInt();
		scroll.showCursor = id != null && total > 0 && m.isFocusedItem(this);
		if (!scroll.showCursor) return;
		scroll.clamp(total, visible());
		// landing on the list starts at its top visible row
		if (scroll.cursor < 0 || scroll.cursor >= total) scroll.cursor = Math.min(scroll.offset, total - 1);
		reveal();
	}

	// Scrolls just far enough to keep the cursor row on the page
	void reveal() {
		if (scroll.cursor < scroll.offset) scroll.offset = scroll.cursor;
		else if (scroll.cursor >= scroll.offset + visible()) scroll.offset = scroll.cursor - visible() + 1;
	}

	@Override
	public boolean keyFocused(int keyCode, int modifiers) {
		int total = totalRows.getAsInt();
		if (id == null || total == 0) return false;
		int at = Math.max(0, scroll.cursor);
		if (keyCode == GLFW.GLFW_KEY_DOWN && at < total - 1) scroll.cursor = at + 1;
		else if (keyCode == GLFW.GLFW_KEY_UP && at > 0) scroll.cursor = at - 1;
		else return false;
		reveal();
		return true;
	}

	// A click on the middle of the cursor row, which the screen answers like any other click on it
	@Override
	public void activate() {
		if (id == null || scroll.cursor < 0 || scroll.cursor >= totalRows.getAsInt()) return;
		reveal();
		// the click may rebuild the page, so the screen hands focus back to the list that comes after it
		m.refocusList = id;
		m.clickPageRows(rowX + 2, trackTop + (scroll.cursor - scroll.offset) * pitch + rowHeight / 2);
	}

	@Override
	public boolean focusable() {
		return id != null && totalRows.getAsInt() > 0;
	}

	// a list draws its own cursor row instead
	@Override
	public boolean outlined() {
		return false;
	}

	@Override
	public @Nullable Component narration() {
		return Component.translatable("screen.capitol.manager.list.row", scroll.cursor + 1, totalRows.getAsInt());
	}
}
