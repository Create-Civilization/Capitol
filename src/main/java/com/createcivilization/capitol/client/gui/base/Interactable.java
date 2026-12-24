package com.createcivilization.capitol.client.gui.base;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public interface Interactable {
	int getX();
	int getY();
	void setX(int x);
	void setY(int y);

	default void init(SmartScreen smartScreen) {}
	void render(GuiGraphics guiGraphics);

	BoundingBox getBoundingBox();

	default Interactable clickStart(int x, int y) {
		if (isHidden()) return null;
		return this;
	}
	// A secondary (right) click on the interactable; most ignore it.
	default void rightClickStart(int x, int y) {
		if (isHidden()) return;
	}
	default void clickRelease(int x, int y) {
		if (isHidden()) return;
	}
	// A left button held after a press here moved to (x, y); only widgets that track a drag need it
	default void drag(int x, int y) {
		if (isHidden()) return;
	}
	default void hovered(int x, int y) {
		if (isHidden()) return;
	}
	default void hoverLeave(int x, int y) {
		if (isHidden()) return;
	}
	default void input(int keyCode, int scanCode, int modifiers) {
		if (isHidden()) return;
	}
	default void charTyped(char character, int modifiers) {
		if (isHidden()) return;
	}
	default void scroll() {
		if (isHidden()) return;
	}

	// What the screen shows next to the cursor while the mouse rests here, or null for nothing.
	default @Nullable Component tooltip() {
		return null;
	}

	// Whether Tab can land on this, for screens that turn keyboard navigation on
	default boolean focusable() {
		return false;
	}

	// Lets the focused item take a key before the screen moves focus; true means it was used
	default boolean keyFocused(int keyCode, int modifiers) {
		return false;
	}

	// Whether the screen outlines this box while it has focus (a list draws its own cursor instead)
	default boolean outlined() {
		return true;
	}

	// What a screen reader is told while this has focus
	default @Nullable Component narration() {
		return tooltip();
	}

	// Presses this from the keyboard: the same press and release a click at its middle would make
	default void activate() {
		BoundingBox box = getBoundingBox();
		int x = (box.startX + box.endX) / 2;
		int y = (box.startY + box.endY) / 2;
		clickStart(x, y);
		clickRelease(x, y);
	}

	void hide();
	void show();

	boolean isHidden();

	interface BlitInteractable extends Interactable {

		Asset.Blit getBlit();

		@Override
		default void render(GuiGraphics guiGraphics) {
			if (isHidden()) return;
			getBlit().renderBlit(guiGraphics, getX(), getY());
		}

		@Override
		default BoundingBox getBoundingBox() {
			int x = getX();
			int y = getY();
			return new BoundingBox(x, y, x + getBlit().getBlitWidth(), y + getBlit().getBlitHeight());
		}
	}

	class TextInteractable implements Interactable {

		boolean isHidden = false;
		int x, y;
		Component title;
		int color;
		boolean dropShadow;

		public TextInteractable(Component title, int x, int y, @Nullable Color color, @Nullable Boolean dropShadow) {
			this.title = title;
			this.color = color == null ? Color.WHITE.getRGB() : color.getRGB();
			this.dropShadow = dropShadow == null || dropShadow;
			this.x = x;
			this.y = y;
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
			this.x = x;
		}

		@Override
		public void setY(int y) {
			this.y = y;
		}

		@Override
		public void render(GuiGraphics guiGraphics) {
			if (isHidden()) return;
			guiGraphics.drawString(Minecraft.getInstance().font, this.title, this.x, this.y, this.color, this.dropShadow);
		}

		@Override
		public BoundingBox getBoundingBox() {
			return new BoundingBox(this.x, this.y, this.x + Minecraft.getInstance().font.width(this.title.getString()), this.y + Minecraft.getInstance().font.lineHeight);
		}

		@Override
		public void hide() {
			isHidden = true;
		}

		@Override
		public void show() {
			isHidden = false;
		}

		@Override
		public boolean isHidden() {
			return isHidden;
		}
	}

	abstract class InteractableBundle implements Interactable {

		public List<Interactable> interactableList = new ArrayList<>();
		private boolean isHidden;

		@Override
		public boolean isHidden() {
			return isHidden;
		}

		@Override
		public void show() {
			isHidden = false;
			getInteractableList().forEach(Interactable::show);
		}

		@Override
		public void hide() {
			isHidden = true;
			getInteractableList().forEach(Interactable::hide);
		}

		@Override
		public BoundingBox getBoundingBox() {
			List<Interactable> list = getInteractableList();
			if (list.isEmpty()) return new BoundingBox(0, 0, 0, 0);
			BoundingBox firstBoundingBox = list.getFirst().getBoundingBox();
			int startX = firstBoundingBox.startX;
			int startY = firstBoundingBox.startY;
			int endX = firstBoundingBox.endX;
			int endY = firstBoundingBox.endY;

			for (Interactable interactable : list) {
				BoundingBox boundingBox = interactable.getBoundingBox();
				startX = Math.min(boundingBox.startX, startX);
				startY = Math.min(boundingBox.startY, startY);
				endX = Math.max(boundingBox.endX, endX);
				endY = Math.max(boundingBox.endY, endY);
			}

			return new BoundingBox(startX, startY, endX, endY);
		}

		public BoundingBox boundingBox;
		public List<Interactable> getInteractableList() {
			return this.interactableList;
		}

		public void setInteractableList(List<Interactable> interactableList) {
			this.interactableList = interactableList;
		}

		public void init(SmartScreen smartScreen) {
			getInteractableList().forEach(interactable -> {
				interactable.init(smartScreen);
				interactable.setX(interactable.getX() + getX());
				interactable.setY(interactable.getY() + getY());
			});
		}

		public void render(GuiGraphics guiGraphics) {
			if (isHidden()) return;
			getInteractableList().forEach(interactable -> interactable.render(guiGraphics));
		}

		Interactable lastClick;

		@Override
		public Interactable clickStart(int x, int y) {
			if (isHidden()) return null;
			for (Interactable interactable : getInteractableList()) {
				if (!interactable.getBoundingBox().isPositionInside(x, y)) continue;
				return interactable.clickStart(x, y);
			}
			return null;
		}

		@Override
		public void rightClickStart(int x, int y) {
			if (isHidden()) return;
			for (Interactable interactable : getInteractableList()) {
				if (!interactable.getBoundingBox().isPositionInside(x, y)) continue;
				interactable.rightClickStart(x, y);
			}
		}

		@Override
		public void clickRelease(int x, int y) {
			if (lastClick == null) return;
			lastClick.clickRelease(x, y);
			lastClick = null;
		}

		@Override
		public void drag(int x, int y) {
			if (lastClick == null) return;
			lastClick.drag(x, y);
		}

		Interactable lastHover;

		@Override
		public void hovered(int x, int y) {
			getInteractableList().forEach(interactable -> {
				if (interactable.isHidden() || !interactable.getBoundingBox().isPositionInside(x, y)) return;
				if (lastHover != null) lastHover.hoverLeave(x, y);
				lastHover = interactable;
				interactable.hovered(x, y);
			});
		}

		@Override
		public void hoverLeave(int x, int y) {
			if (lastHover == null) return;
			lastHover.hoverLeave(x, y);
			lastHover = null;
		}

		@Override
		public void input(int keyCode, int scanCode, int modifiers) {
			Interactable.super.input(keyCode, scanCode, modifiers);
			getInteractableList().forEach(interactable -> interactable.input(keyCode, scanCode, modifiers));
		}

		@Override
		public void charTyped(char character, int modifiers) {
			Interactable.super.charTyped(character, modifiers);
			getInteractableList().forEach(interactable -> interactable.charTyped(character, modifiers));
		}

		@Override
		public void scroll() {
			Interactable.super.scroll();
		}
	}
}
