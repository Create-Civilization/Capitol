package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// A small "+" chip that lifts when hovered: the add-tab chip at the end of a corner-tab row, and the add-role chip.
// Its box holds still while the chip itself lifts, so it never flickers under the mouse.
final class PlusChip extends ManagerWidget {
	final CapitolManagerMenu m;
	final IntSupplier x, y;
	final Component label;
	final Runnable action;

	PlusChip(CapitolManagerMenu m, IntSupplier x, IntSupplier y, String labelKey, Runnable action) {
		this.m = m;
		this.x = x;
		this.y = y;
		this.label = Component.translatable(labelKey);
		this.action = action;
	}

	@Override
	public int getX() {
		return x.getAsInt();
	}

	@Override
	public int getY() {
		return y.getAsInt() - (hovered ? CAP_LIFT : 0);
	}

	@Override
	public BoundingBox getBoundingBox() {
		return new BoundingBox(getX(), y.getAsInt() - CAP_LIFT, getX() + PLUS_WIDTH, y.getAsInt() + CAP_HEIGHT);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		int x = getX();
		int y = getY();
		paperBox(guiGraphics, x, y, PLUS_WIDTH, CAP_HEIGHT, SEARCH_FILL);
		// the plus itself: two ink bars crossing at the centre
		int centreX = x + PLUS_WIDTH / 2;
		int centreY = y + CAP_HEIGHT / 2;
		guiGraphics.fill(centreX - 3, centreY, centreX + 4, centreY + 1, SEARCH_INK);
		guiGraphics.fill(centreX, centreY - 3, centreX + 1, centreY + 4, SEARCH_INK);
	}

	@Override
	public void hovered(int x, int y) {
		if (!m.modalOpen()) hovered = true;
	}

	@Override
	public Interactable clickStart(int x, int y) {
		if (m.modalOpen()) return null;
		action.run();
		return this;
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
