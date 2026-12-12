package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// The dialog that makes a role: a name, one of five colours, and Add/Cancel over a dimmed page
final class RoleDialog extends ManagerDialog {

	RoleDialog(CapitolManagerMenu m) {
		super(m);
	}

	// Add only goes live once a name is typed
	boolean ready() {
		return m.rolesSection.roleDialogName != null && !m.rolesSection.roleDialogName.getValue().trim().isEmpty();
	}

	@Override
	void onPrimary() {
		m.rolesSection.submitRoleDialog();
	}

	@Override
	void onCancel() {
		m.rolesSection.closeRoleDialog();
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		drawBackdrop(guiGraphics);
		drawTitle(guiGraphics, "screen.capitol.manager.roles.dialog.title");
		if (m.rolesSection.roleDialogName != null) {
			drawFieldRing(guiGraphics, m.rolesSection.roleDialogName.getX(), m.rolesSection.roleDialogName.getY(), DIALOG_WIDTH - 8);
		}
		guiGraphics.drawString(font(),
			Component.translatable("screen.capitol.manager.roles.dialog.colour"), panelX() + 4, panelY() + 40, SEARCH_INK, false);
		drawSwatches(guiGraphics, ROLE_COLOURS.length, m.rolesSection.roleDialogColour);
		drawButtons(guiGraphics, "screen.capitol.manager.dialog.add", ready());
	}

	@Override
	public Interactable clickStart(int x, int y) {
		int colour = swatchAt(x, y, ROLE_COLOURS.length);
		if (colour >= 0) {
			m.rolesSection.roleDialogColour = colour;
			return this;
		}
		return super.clickStart(x, y);
	}
}
