package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.Asset;
import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// the corner sub-tabs

// one sub tab, lifted while it is open or hovered
final class CornerTab implements Interactable {
	final CapitolManagerMenu m;

	final int index;
	// Where the row this tab belongs to starts; the Sub-Claims row and the panel's own row differ
	final int originX;
	// The screen row the tab sits on, handed in so one class can serve every tab row
	final int y;
	final int colour;
	final Component label;
	final boolean open;
	final Runnable onClick;
	@Nullable
	final Runnable onRightClick;
	boolean hovered;

	CornerTab(CapitolManagerMenu m, int index, int originX, int y, int colour, Component label, boolean open, Runnable onClick,
					  @Nullable Runnable onRightClick) {
		this.m = m;
		this.index = index;
		this.originX = originX;
		this.y = y;
		this.colour = colour;
		this.label = label;
		this.open = open;
		this.onClick = onClick;
		this.onRightClick = onRightClick;
	}

	// the cap's flat end sits against the page, so it only reaches upward
	boolean isLifted() {
		return open || hovered;
	}

	@Override
	public int getX() {
		return originX + index * CAP_STEP;
	}

	@Override
	public int getY() {
		return y;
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

	// tabs overlap by 7px, so the box stops at the lap and no pixel answers for two
	@Override
	public BoundingBox getBoundingBox() {
		int x = getX();
		int y = getY();
		int left = index == 0 ? x : x + (CAP_WIDTH - CAP_STEP);
		return new BoundingBox(left, y - CAP_LIFT, x + CAP_WIDTH, y + CAP_HEIGHT);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		Asset.Blit art = cap(colour, CAP_WIDTH);
		if (isLifted()) art.renderBlit(guiGraphics, getX(), getY() - CAP_LIFT, CAP_WIDTH, CAP_HEIGHT + CAP_LIFT);
		else art.renderBlit(guiGraphics, getX(), getY());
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
		onClick.run();
		return this;
	}

	@Override
	public void rightClickStart(int x, int y) {
		if (m.modalOpen() || onRightClick == null) return;
		onRightClick.run();
	}

	@Override
	public @Nullable Component tooltip() {
		return m.modalOpen() ? null : label;
	}

	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public @Nullable Component narration() {
		return label;
	}
}
