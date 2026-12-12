package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.Asset;
import com.createcivilization.capitol.client.gui.base.BoundingBox;
import com.createcivilization.capitol.client.gui.base.Interactable;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;

// the ribbons

// One ribbon of the row. Small when its section is closed, large when open
final class RibbonTab implements Interactable.BlitInteractable {
	final CapitolManagerMenu m;

	final Section section;
	boolean hovered;
	boolean hidden;

	RibbonTab(CapitolManagerMenu m, Section section) {
		this.m = m;
		this.section = section;
	}

	// the open section is already pulled out, so it needs no tooltip
	boolean isLarge() {
		return section == m.selected;
	}

	boolean isLowered() {
		return hovered && !isLarge();
	}

	@Override
	public int getX() {
		return m.leftPos + m.rowInset() + section.column() * RIBBON_PITCH;
	}

	@Override
	public int getY() {
		return m.topPos;
	}

	@Override
	public void setX(int x) {}

	@Override
	public void setY(int y) {}

	@Override
	public Asset.Blit getBlit() {
		return ribbon(section.colour(), isLarge());
	}

	// the box never moves, so hovering the ribbon or its extra 3px cannot flicker it
	@Override
	public BoundingBox getBoundingBox() {
		int x = getX();
		int height = isLarge() ? LARGE_H : SMALL_H + HOVER_DROP;
		return new BoundingBox(x, m.topPos, x + RIBBON_WIDTH, m.topPos + height);
	}

	@Override
	public void render(GuiGraphics guiGraphics) {
		if (isHidden()) return;
		Asset.Blit blit = getBlit();
		if (isLowered()) {
			// the ribbon keeps its top and grows the 3px downward instead
			blit.renderBlit(guiGraphics, getX(), m.topPos, RIBBON_WIDTH, blit.getBlitHeight() + HOVER_DROP);
		} else {
			blit.renderBlit(guiGraphics, getX(), m.topPos);
		}
		if (isLarge()) renderLabel(guiGraphics);
	}

	// the section's name, rotated to run bottom to top
	void renderLabel(GuiGraphics guiGraphics) {
		Component label = section.title();
		int width = font().width(label);

		guiGraphics.pose().pushPose();
		guiGraphics.pose().translate(getX() + RIBBON_WIDTH / 2f, m.topPos + LARGE_H / 2f, 0f);
		guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(-90f));
		guiGraphics.drawString(font(), label, -width / 2, -font().lineHeight / 2, LABEL_INK, true);
		guiGraphics.pose().popPose();
	}

	@Override
	public void hovered(int x, int y) {
		if (isHidden()) return;
		hovered = true;
	}

	@Override
	public void hoverLeave(int x, int y) {
		hovered = false;
	}

	@Override
	public Interactable clickStart(int x, int y) {
		if (isHidden()) return null;
		// a dialog or the panel's prompt covers the page, so a ribbon behind one must not swap sections
		if (m.modalOpen()) return null;
		m.select(section);
		return this;
	}

	@Override
	public @Nullable Component tooltip() {
		return isLarge() || m.modalOpen() ? null : section.title();
	}

	@Override
	public boolean isHidden() {
		return hidden;
	}

	@Override
	public void show() {
		hidden = false;
	}

	@Override
	public void hide() {
		hidden = true;
	}

	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public @Nullable Component narration() {
		return section.title();
	}
}
