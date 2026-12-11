package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import java.util.function.BooleanSupplier;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// A paper chip anywhere in the panel: hover warms its fill and a click runs its action
final class PanelChip implements Interactable {
	final CapitolManagerMenu m;

	final int x, y, width;
	final Component label;
	final Runnable action;
	// A chip that is not ready draws pale and ignores a click, so it cannot ask for the impossible
	final BooleanSupplier ready;
	boolean hovered;

	PanelChip(CapitolManagerMenu m, int x, int y, int width, String labelKey, Runnable action) {
		this(m, x, y, width, labelKey, action, () -> true);
	}

	PanelChip(CapitolManagerMenu m, int x, int y, int width, String labelKey, Runnable action, BooleanSupplier ready) {
		this.m = m;
		this.x = x;
		this.y = y;
		this.width = width;
		this.label = Component.translatable(labelKey);
		this.action = action;
		this.ready = ready;
	}

	@Override
	public int getX() {
		return x;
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
		return new BoundingBox(x, y, x + width, y + CONTROL_HEIGHT);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		boolean live = ready.getAsBoolean();
		guiGraphics.fill(x, y, x + width, y + CONTROL_HEIGHT, SEARCH_EDGE);
		guiGraphics.fill(x + 1, y + 1, x + width - 1, y + CONTROL_HEIGHT - 1,
			!live ? 0xFFE4D9BE : hovered ? 0xFFFFF6DD : SEARCH_FILL);
		String text = fit(label.getString(), width - 6);
		guiGraphics.drawString(font(), text, x + (width - font().width(text)) / 2,
			y + (CONTROL_HEIGHT - font().lineHeight) / 2 + 1, live ? SEARCH_INK : MUTED_INK, false);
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
		if (ready.getAsBoolean()) action.run();
		return this;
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
