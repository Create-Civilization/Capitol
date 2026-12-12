package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// One chip of a role's five colours; the chosen one is ringed and lifted, like the sub-tab dialog
final class RoleSwatch implements Interactable {
	final CapitolManagerMenu m;

	final int index;
	final S2CTeamDirectory.RoleRow role;
	boolean hovered;

	RoleSwatch(CapitolManagerMenu m, int index, S2CTeamDirectory.RoleRow role) {
		this.m = m;
		this.index = index;
		this.role = role;
	}

	boolean chosen() {
		return ROLE_COLOURS[index] == role.color();
	}

	@Override
	public int getX() {
		return m.leftPos + PAGE_INSET + 1 + index * SWATCH_STEP;
	}

	@Override
	public int getY() {
		return m.topPos + ROLE_SWATCH_Y - (chosen() || hovered ? CAP_LIFT : 0);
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
		int y = m.topPos + ROLE_SWATCH_Y;
		return new BoundingBox(x, y - CAP_LIFT, x + CAP_ART_W, y + CAP_HEIGHT);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		int x = getX();
		int y = getY();
		if (chosen()) {
			guiGraphics.fill(x - 1, y - 1, x + CAP_ART_W + 1, y + CAP_HEIGHT + 1, SEARCH_INK);
		}
		cap(index, CAP_ART_W).renderBlit(guiGraphics, x, y);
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
		m.rolesSection.setRoleColour(role, index);
		return this;
	}

	@Override
	public @Nullable Component tooltip() {
		return Component.translatable("screen.capitol.manager.roles.colour." + index);
	}

	@Override
	public boolean focusable() {
		return true;
	}
}
