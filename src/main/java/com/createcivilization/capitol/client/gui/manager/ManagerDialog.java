package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;

// What every popup of the Manager has in common: it dims the page, takes every click while it is up,
// and a click off its panel cancels it. A dialog only says what is inside the panel and what its buttons do.
abstract class ManagerDialog implements Interactable {

	final CapitolManagerMenu m;

	ManagerDialog(CapitolManagerMenu m) {
		this.m = m;
	}

	// what the left button does, and what the cancel button (or a click off the panel) does
	abstract void onPrimary();

	abstract void onCancel();

	int dialogHeight() {
		return DIALOG_HEIGHT;
	}

	int panelX() {
		return m.leftPos + ManagerLayout.centred(PAGE_WIDTH, DIALOG_WIDTH);
	}

	int panelY() {
		return m.topPos + DIALOG_TOP;
	}

	int buttonWidth() {
		return (DIALOG_WIDTH - 12) / 2;
	}

	int buttonY() {
		return panelY() + 80;
	}

	int swatchX(int colour) {
		return panelX() + 4 + colour * SWATCH_STEP;
	}

	int swatchY() {
		return panelY() + 52;
	}

	// the dimmed page behind the panel, then the panel itself
	void drawBackdrop(GuiGraphics guiGraphics) {
		guiGraphics.fill(m.leftPos, m.topPos, m.leftPos + PAGE_WIDTH, m.topPos + PAGE_HEIGHT, DIALOG_DIM);
		int x = panelX();
		int y = panelY();
		guiGraphics.fill(x, y, x + DIALOG_WIDTH, y + dialogHeight(), SEARCH_EDGE);
		guiGraphics.fill(x + 1, y + 1, x + DIALOG_WIDTH - 1, y + dialogHeight() - 1, SEARCH_FILL);
	}

	// a line of the panel's own ink, centred across it
	void drawCentred(GuiGraphics guiGraphics, Component text, int y) {
		guiGraphics.drawString(font(), text,
			panelX() + (DIALOG_WIDTH - font().width(text)) / 2, y, SEARCH_INK, false);
	}

	void drawTitle(GuiGraphics guiGraphics, String key) {
		drawCentred(guiGraphics, Component.translatable(key), panelY() + 6);
	}

	// the 1px ink ring that frames a field (the field paints its own face)
	void drawFieldRing(GuiGraphics guiGraphics, int x, int y, int width) {
		guiGraphics.fill(x - 1, y - 1, x + width + 1, y + BAR_HEIGHT + 1, SEARCH_EDGE);
	}

	// the row of colour caps; the chosen one is ringed and lifted so it reads as the live one
	void drawSwatches(GuiGraphics guiGraphics, int count, int chosen) {
		for (int colour = 0; colour < count; colour++) {
			int chipX = swatchX(colour);
			int chipY = swatchY();
			int top = colour == chosen ? chipY - CAP_LIFT : chipY;
			if (colour == chosen) guiGraphics.fill(chipX - 1, top - 1, chipX + CAP_ART_W + 1, chipY + CAP_HEIGHT + 1, SEARCH_INK);
			cap(colour, CAP_ART_W).renderBlit(guiGraphics, chipX, top);
		}
	}

	// which colour cap is under the click, or -1
	int swatchAt(int x, int y, int count) {
		for (int colour = 0; colour < count; colour++) {
			if (x >= swatchX(colour) && x < swatchX(colour) + CAP_ART_W
				&& y >= swatchY() - CAP_LIFT && y < swatchY() + CAP_HEIGHT) return colour;
		}
		return -1;
	}

	// the two buttons on the panel's bottom line
	void drawButtons(GuiGraphics guiGraphics, String primaryKey, boolean primaryLive) {
		m.drawDialogButton(guiGraphics, panelX() + 4, buttonY(), buttonWidth(),
			Component.translatable(primaryKey), primaryLive);
		m.drawDialogButton(guiGraphics, panelX() + 8 + buttonWidth(), buttonY(), buttonWidth(),
			Component.translatable("screen.capitol.manager.dialog.cancel"), true);
	}

	// a click off the panel cancels; the two buttons answer; anything else on the panel is kept by the dialog
	@Override
	public Interactable clickStart(int x, int y) {
		int px = panelX();
		int py = panelY();
		if (x < px || x >= px + DIALOG_WIDTH || y < py || y >= py + dialogHeight()) {
			onCancel();
		} else if (ManagerLayout.inside(x, y, px + 4, buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
			onPrimary();
		} else if (ManagerLayout.inside(x, y, px + 8 + buttonWidth(), buttonY(), buttonWidth(), BUTTON_HEIGHT)) {
			onCancel();
		}
		return this;
	}

	// the whole page, so a click that misses the panel is a click off the dialog
	@Override
	public BoundingBox getBoundingBox() {
		return new BoundingBox(m.leftPos, m.topPos, m.leftPos + PAGE_WIDTH, m.topPos + PAGE_HEIGHT);
	}

	@Override
	public int getX() {
		return m.leftPos;
	}

	@Override
	public int getY() {
		return m.topPos;
	}

	@Override
	public void setX(int x) {}

	@Override
	public void setY(int y) {}

	// a dialog comes and goes with its flag on the screen, so it is never hidden
	@Override
	public void hide() {}

	@Override
	public void show() {}

	@Override
	public boolean isHidden() {
		return false;
	}
}
