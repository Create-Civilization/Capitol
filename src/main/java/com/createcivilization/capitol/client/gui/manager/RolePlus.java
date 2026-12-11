package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// The chip that adds a role: the sub-tab row's plus, on the Roles page's own top line
final class RolePlus implements Interactable {
	final CapitolManagerMenu m;

	RolePlus(CapitolManagerMenu m) {
		this.m = m;
	}

	boolean hovered;

	@Override
	public int getX() {
		return m.leftPos + PAGE_WIDTH - PAGE_INSET - PLUS_WIDTH;
	}

	@Override
	public int getY() {
		return m.topPos + ROLE_TOP - (hovered ? CAP_LIFT : 0);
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
		int x = getX();
		int y = m.topPos + ROLE_TOP;
		return new BoundingBox(x, y - CAP_LIFT, x + PLUS_WIDTH, y + CAP_HEIGHT);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		int x = getX();
		int y = getY();
		guiGraphics.fill(x, y, x + PLUS_WIDTH, y + CAP_HEIGHT, SEARCH_EDGE);
		guiGraphics.fill(x + 1, y + 1, x + PLUS_WIDTH - 1, y + CAP_HEIGHT - 1, SEARCH_FILL);
		int centreX = x + PLUS_WIDTH / 2;
		int centreY = y + CAP_HEIGHT / 2;
		guiGraphics.fill(centreX - 3, centreY, centreX + 4, centreY + 1, SEARCH_INK);
		guiGraphics.fill(centreX, centreY - 3, centreX + 1, centreY + 4, SEARCH_INK);
	}

	@Override
	public void hovered(int x, int y) {
		hovered = true;
	}

	@Override
	public void hoverLeave(int x, int y) {
		hovered = false;
	}

	@Override
	public Interactable clickStart(int x, int y) {
		if (m.modalOpen()) return null;
		m.rolesSection.openRoleDialog();
		return this;
	}

	@Override
	public @Nullable Component tooltip() {
		return m.modalOpen() ? null : Component.translatable("screen.capitol.manager.roles.add");
	}

	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public @Nullable Component narration() {
		return Component.translatable("screen.capitol.manager.roles.add");
	}
}
