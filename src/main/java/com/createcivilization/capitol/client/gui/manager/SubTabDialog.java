package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.Interactable;
import com.createcivilization.capitol.common.data.TeamSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteSubTab;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

//the "add-sub-tab" dialog

// the add-sub-tab dialog; while it is up it covers the page and takes every click
final class SubTabDialog extends ManagerDialog {

	SubTabDialog(CapitolManagerMenu m) {
		super(m);
	}

	// A tab is being edited
	boolean editing() {
		return m.dialogTab != null;
	}

	@Override
	int dialogHeight() {
		return editing() ? DIALOG_HEIGHT_EDIT : DIALOG_HEIGHT;
	}

	int fieldX() {
		return panelX() + 4;
	}

	int fieldY() {
		return panelY() + 20;
	}

	int fieldWidth() {
		return DIALOG_WIDTH - 8;
	}

	// Delete
	int dangerY() {
		return panelY() + 100;
	}

	// Add only goes live once a name is typed
	boolean ready() {
		return m.dialogName != null && !m.dialogName.getValue().trim().isEmpty();
	}

	@Override
	void onPrimary() {
		if (m.deleteConfirm) deleteSubTab();
		else m.submitDialog();
	}

	@Override
	void onCancel() {
		m.closeDialog();
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		drawBackdrop(guiGraphics);
		if (m.deleteConfirm) {
			renderDeleteConfirm(guiGraphics);
			return;
		}
		drawTitle(guiGraphics, editing()
			? "screen.capitol.manager.subtab.dialog.edit_title"
			: "screen.capitol.manager.subtab.dialog.title");
		drawFieldRing(guiGraphics, fieldX(), fieldY(), fieldWidth());
		guiGraphics.drawString(font(),
			Component.translatable("screen.capitol.manager.subtab.dialog.colour"), panelX() + 4, panelY() + 40, SEARCH_INK, false);
		drawSwatches(guiGraphics, TeamSubTab.COLOURS, m.dialogColour);
		drawButtons(guiGraphics, editing() ? "screen.capitol.manager.dialog.save" : "screen.capitol.manager.dialog.add", ready());
		if (editing()) {
			m.drawDialogButton(guiGraphics, panelX() + 4, dangerY(), DIALOG_WIDTH - 8,
				Component.translatable("screen.capitol.manager.dialog.delete"), true);
		}
	}

	// The Delete step: the panel keeps its size but asks once more before the tab is removed
	void renderDeleteConfirm(GuiGraphics guiGraphics) {
		drawTitle(guiGraphics, "screen.capitol.manager.subtab.dialog.delete_title");
		drawCentred(guiGraphics, Component.translatable("screen.capitol.manager.subtab.dialog.delete_confirm",
			m.dialogTab == null ? "" : m.dialogTab.name()), panelY() + 30);
		drawButtons(guiGraphics, "screen.capitol.manager.dialog.delete", true);
	}

	@Override
	public Interactable clickStart(int x, int y) {
		if (m.deleteConfirm) return super.clickStart(x, y);
		int colour = swatchAt(x, y, TeamSubTab.COLOURS);
		if (colour >= 0) {
			m.dialogColour = colour;
			return this;
		}
		if (editing() && ManagerLayout.inside(x, y, panelX() + 4, dangerY(), DIALOG_WIDTH - 8, BUTTON_HEIGHT)) {
			// the first press only asks; the confirmation's own Delete sends the request. The rebuild
			// takes the name field out so the confirmation reads as a panel of its own.
			m.deleteConfirm = true;
			m.rebuild();
			return this;
		}
		return super.clickStart(x, y);
	}

	void deleteSubTab() {
		if (m.dialogTab == null) return;
		PacketDistributor.sendToServer(new C2SDeleteSubTab(m.dialogTab.id()));
		m.closeDialog();
	}
}
