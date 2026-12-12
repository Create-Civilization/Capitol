package com.createcivilization.capitol.client.gui.manager;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import java.util.List;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// The panel's one modal: a title, at most one field, and its two buttons over a dimmed page
final class DetailDialog extends ManagerDialog {

	final Prompt asking;

	DetailDialog(CapitolManagerMenu m, Prompt asking) {
		super(m);
		this.asking = asking;
	}

	// The panel is as tall as what it holds: a title, the field or the wrapped question, and the buttons
	@Override
	int dialogHeight() {
		return buttonY() - panelY() + BUTTON_HEIGHT + PROMPT_BOTTOM_PAD;
	}

	@Override
	int buttonY() {
		if (asking.asksForText()) return panelY() + PROMPT_ROW_Y + BAR_HEIGHT + PROMPT_BUTTON_GAP;
		return panelY() + PROMPT_ROW_Y + confirmLines().size() * PROMPT_LINE_PITCH + PROMPT_BUTTON_GAP;
	}

	// The question a confirmation asks, wrapped into lines that fit the panel
	List<String> confirmLines() {
		boolean deleting = asking == Prompt.DELETE_CLAIM;
		Component ask = Component.translatable(
			"screen.capitol.manager.panel." + (deleting ? "delete_ask" : "remove_ask"),
			deleting ? (m.claimPanel.openSubClaim == null ? "" : m.claimPanel.openSubClaim.name()) : m.claimPanel.detailPlayerName());
		return wrap(ask.getString(), DIALOG_WIDTH - 8);
	}

	String primaryKey() {
		return switch (asking) {
			case ADD_PLAYER -> "screen.capitol.manager.dialog.add";
			case RENAME_CLAIM -> "screen.capitol.manager.dialog.save";
			case DELETE_CLAIM -> "screen.capitol.manager.dialog.delete";
			case REMOVE_PLAYER -> "screen.capitol.manager.dialog.remove";
		};
	}

	// The primary chip is live as soon as there is something to send
	boolean ready() {
		return !asking.asksForText() || (m.claimPanel.promptField != null && !m.claimPanel.promptField.getValue().trim().isEmpty());
	}

	@Override
	void onPrimary() {
		m.claimPanel.submitPrompt();
	}

	@Override
	void onCancel() {
		m.claimPanel.closePrompt();
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		drawBackdrop(guiGraphics);
		drawTitle(guiGraphics, asking.titleKey());
		PaperField field = m.claimPanel.promptField;
		if (asking.asksForText() && field != null) {
			drawFieldRing(guiGraphics, field.getX(), field.getY(), field.getBlit().getBlitWidth());
		} else {
			// the question is wrapped and centred, so a long sub-claim name cannot run off the panel
			int lineY = panelY() + PROMPT_ROW_Y;
			for (String line : confirmLines()) {
				drawCentred(guiGraphics, Component.literal(line), lineY);
				lineY += PROMPT_LINE_PITCH;
			}
		}
		drawButtons(guiGraphics, primaryKey(), ready());
	}
}
