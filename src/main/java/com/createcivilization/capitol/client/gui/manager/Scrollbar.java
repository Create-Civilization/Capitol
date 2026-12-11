package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import java.util.function.IntSupplier;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// A list's scroll bar: a recessed track with a thumb that rides it
final class Scrollbar implements Interactable {
	final CapitolManagerMenu m;

	final Scroll scroll;
	final IntSupplier totalRows;
	final int trackX, trackTop, trackBottom, pitch;
	boolean dragging;

	Scrollbar(CapitolManagerMenu m, Scroll scroll, IntSupplier totalRows, int trackX, int trackTop, int trackBottom, int pitch) {
		this.m = m;
		this.scroll = scroll;
		this.totalRows = totalRows;
		this.trackX = trackX;
		this.trackTop = trackTop;
		this.trackBottom = trackBottom;
		this.pitch = pitch;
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

	@Override
	public BoundingBox getBoundingBox() {
		if (!needed()) return new BoundingBox(0, 0, 0, 0);
		// the whole track answers, so a press anywhere on it parks the thumb under the cursor
		return new BoundingBox(trackX - 1, trackTop, trackX + SCROLLBAR_WIDTH + 1, trackBottom);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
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
}
