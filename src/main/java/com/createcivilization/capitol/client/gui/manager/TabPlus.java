package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// the add chip at the row's end; it opens the add-sub-tab dialog
final class TabPlus implements Interactable {
	final CapitolManagerMenu m;

	final int index;
	boolean hovered;

	TabPlus(CapitolManagerMenu m, int index) {
		this.m = m;
		this.index = index;
	}

	@Override
	public int getX() {
		return m.rowLeft() + index * CAP_STEP + PLUS_GAP;
	}

	@Override
	public int getY() {
		return m.topPos + m.subTabY() + (hovered ? -CAP_LIFT : 0);
	}

	@Override
	public void setX(int x) {
	}

	@Override
	public void setY(int y) {
	}

	// the row is rebuilt, never hidden, so there is no hidden state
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

	// the box holds still while the chip lifts
	@Override
	public BoundingBox getBoundingBox() {
		int x = getX();
		int y = m.topPos + m.subTabY();
		return new BoundingBox(x, y - CAP_LIFT, x + PLUS_WIDTH, y + CAP_HEIGHT);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		int x = getX();
		int y = getY();
		guiGraphics.fill(x, y, x + PLUS_WIDTH, y + CAP_HEIGHT, SEARCH_EDGE);
		guiGraphics.fill(x + 1, y + 1, x + PLUS_WIDTH - 1, y + CAP_HEIGHT - 1, SEARCH_FILL);
		// the plus itself: two ink bars crossing at the centre
		int centreX = x + PLUS_WIDTH / 2;
		int centreY = y + CAP_HEIGHT / 2;
		guiGraphics.fill(centreX - 3, centreY, centreX + 4, centreY + 1, SEARCH_INK);
		guiGraphics.fill(centreX, centreY - 3, centreX + 1, centreY + 4, SEARCH_INK);
	}

	@Override
	public void hovered(int x, int y) {
		if (m.modalOpen()) return;
		hovered = true;
	}

	@Override
	public void hoverLeave(int x, int y) {
		hovered = false;
	}

	@Override
	public Interactable clickStart(int x, int y) {
		if (m.modalOpen()) return null;
		m.openDialog();
		return this;
	}

	@Override
	public @Nullable Component tooltip() {
		return m.modalOpen() ? null : Component.translatable("screen.capitol.manager.subtab.add");
	}

	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public @Nullable Component narration() {
		return Component.translatable("screen.capitol.manager.subtab.add");
	}
}
