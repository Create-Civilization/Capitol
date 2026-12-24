package com.createcivilization.capitol.client.gui.manager;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;

// The one "are you sure?" popup for every action that cannot be taken back: a title, a few lines saying what will
// happen, an optional field to type into (to confirm by name), and a primary button that runs the action.
final class ConfirmDialog extends ManagerDialog {

	final String titleKey;
	final Component body;
	@Nullable
	final PaperField field;
	final String primaryKey;
	final Runnable action;
	final BooleanSupplier ready;

	ConfirmDialog(CapitolManagerMenu m, String titleKey, Component body, @Nullable PaperField field,
				  String primaryKey, BooleanSupplier ready, Runnable action) {
		super(m);
		this.titleKey = titleKey;
		this.body = body;
		this.field = field;
		this.primaryKey = primaryKey;
		this.ready = ready;
		this.action = action;
	}

	@Override
	void onPrimary() {
		if (!ready.getAsBoolean()) return;
		m.closeConfirm();
		action.run();
	}

	@Override
	void onCancel() {
		m.closeConfirm();
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		drawBackdrop(guiGraphics);
		drawTitle(guiGraphics, titleKey);
		List<String> lines = wrap(body.getString(), DIALOG_WIDTH - 10);
		int y = panelY() + 20;
		for (String line : lines) {
			guiGraphics.drawString(font(), line, panelX() + 5, y, SEARCH_INK, false);
			y += PROMPT_LINE_PITCH;
		}
		if (field != null) drawFieldRing(guiGraphics, field.getX(), field.getY(), DIALOG_WIDTH - 8);
		drawButtons(guiGraphics, primaryKey, ready.getAsBoolean());
	}
}
