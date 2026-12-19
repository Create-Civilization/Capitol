package com.createcivilization.capitol.client.gui.base;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public abstract class SmartScreen extends Screen {

	int leftPos;

	private List<Interactable> interactableList = new ArrayList<>();

	public List<Interactable> getInteractableList() {
		return interactableList;
	}

	public void setInteractableList(List<Interactable> interactableList) {
		this.interactableList = interactableList;
	}

	protected SmartScreen(Component title) {
		super(title);
	}

	protected void addInteractable(Interactable interactable) {
		interactableList.add(interactable);
	}

	// How much smaller than the screen's GUI scale the page is drawn; 1 draws it as is. The screen that
	// returns less than 1 scales its own drawing, and mouse positions it is handed are mapped back here.
	protected float uiScale() {
		return 1f;
	}

	protected Asset.Blit getBackgroundBlit() {
		return null;
	}

	protected int getBackgroundX() {
		return (this.width - getBackgroundBlit().getBlitWidth()) / 2;
	}

	protected int getBackgroundY() {
		return (this.height - getBackgroundBlit().getBlitHeight()) / 2;
	}

	@Override
	protected void init() {
		super.init();
		interactableList.forEach(interactable -> interactable.init(this));
	}

	public Interactable hovering;

	// the interactable Tab has landed on, drawn with an outline; only used when keyboardNavigation() is on
	@Nullable
	private Interactable focused;

	// Screens opt in to Tab / Shift+Tab to move between their buttons and Enter or Space to press one
	protected boolean keyboardNavigation() {
		return false;
	}

	// A screen can switch navigation off for a moment, say while a popup is covering the page
	protected boolean canNavigate() {
		return true;
	}

	public boolean isFocusedItem(Interactable interactable) {
		return focused == interactable;
	}

	// Puts keyboard focus on an item the screen holds
	public void focusItem(Interactable interactable) {
		if (interactableList.contains(interactable)) focused = interactable;
	}

	private List<Interactable> focusOrder() {
		return interactableList.stream().filter(i -> i.focusable() && !i.isHidden()).toList();
	}

	private boolean navigate(int keyCode, int modifiers) {
		if (focused != null && lastClick == null && interactableList.contains(focused) && focused.keyFocused(keyCode, modifiers)) return true;
		boolean tab = keyCode == GLFW.GLFW_KEY_TAB;
		boolean forward = keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_DOWN;
		boolean backward = keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_UP;
		// the arrows do the same as Tab, for when Tab is bound to something else; they leave a typing field alone
		if (tab || ((forward || backward) && lastClick == null)) {
			// Tab always leaves a text field, so it can't trap the keyboard
			if (tab) lastClick = null;
			List<Interactable> order = focusOrder();
			if (order.isEmpty()) return false;
			int step = backward || (tab && (modifiers & GLFW.GLFW_MOD_SHIFT) != 0) ? -1 : 1;
			int at = focused == null ? -1 : order.indexOf(focused);
			int next = at < 0 ? (step > 0 ? 0 : order.size() - 1) : Math.floorMod(at + step, order.size());
			focused = order.get(next);
			return true;
		}
		boolean press = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE;
		if (press && focused != null && lastClick == null && interactableList.contains(focused) && !focused.isHidden()) {
			focused.activate();
			return true;
		}
		return false;
	}

	@Override
	protected void updateNarratedWidget(@NotNull NarrationElementOutput output) {
		super.updateNarratedWidget(output);
		Interactable spoken = focused != null && interactableList.contains(focused) ? focused : hovering;
		if (spoken != null && spoken.narration() instanceof Component text) {
			output.add(NarratedElementType.TITLE, text);
		}
	}

	@Override
	public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		super.render(guiGraphics, mouseX, mouseY, partialTick);
		if (getBackgroundBlit() instanceof Asset.Blit backgroundBlit) backgroundBlit.renderBlit(guiGraphics, getBackgroundX(), getBackgroundY());
		interactableList.forEach(interactable -> interactable.render(guiGraphics));
		Interactable currentHover = null;
		for (Interactable interactable : getInteractableList()) {
			if (!interactable.getBoundingBox().isPositionInside(mouseX, mouseY)) continue;
			interactable.hovered(mouseX, mouseY);
			currentHover = interactable;
		}

		if (currentHover == null && hovering != null) {
			hovering.hoverLeave(mouseX, mouseY);
			hovering = null;
		} else if (currentHover != null && currentHover != hovering) {
			if (hovering != null) hovering.hoverLeave(mouseX, mouseY);
			hovering = currentHover;
		}

		if (focused != null) {
			if (!interactableList.contains(focused) || focused.isHidden()) focused = null;
			else if (focused.outlined()) {
				BoundingBox box = focused.getBoundingBox();
				guiGraphics.renderOutline(box.startX - 1, box.startY - 1, box.endX - box.startX + 2, box.endY - box.startY + 2, 0xFFFFFFFF);
			}
		}

		if (hovering != null && hovering.tooltip() instanceof Component tooltip) {
			guiGraphics.renderTooltip(Minecraft.getInstance().font, tooltip, mouseX, mouseY);
		}
	}

	public Interactable lastClick;

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		mouseX /= uiScale();
		mouseY /= uiScale();
		Interactable currentClick = null;
		if (button == 0) {
			// a click can rebuild the list under (a ribbon swaps the page it shows)
			//the live list may be cleared and refilled while the loop is still running
			for (Interactable interactable : List.copyOf(interactableList)) {
				if (!interactable.getBoundingBox().isPositionInside((int) mouseX, (int) mouseY)) continue;
				Interactable v = interactable.clickStart((int) mouseX, (int) mouseY);
				currentClick = v == null ? currentClick : v;
			}
			lastClick = currentClick;
		} else if (button == 1) {
			// a right click answers through the same way
			for (Interactable interactable : List.copyOf(interactableList)) {
				if (!interactable.getBoundingBox().isPositionInside((int) mouseX, (int) mouseY)) continue;
				interactable.rightClickStart((int) mouseX, (int) mouseY);
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		mouseX /= uiScale();
		mouseY /= uiScale();
		if (button == 0 && lastClick != null) {
			lastClick.clickRelease((int) mouseX, (int) mouseY);
		}
		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		mouseX /= uiScale();
		mouseY /= uiScale();
		// a held press keeps its own widget, so a bar can follow the cursor it was grabbed by
		if (button == 0 && lastClick != null) lastClick.drag((int) mouseX, (int) mouseY);
		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyboardNavigation() && canNavigate() && navigate(keyCode, modifiers)) return true;
		interactableList.forEach(interactable -> interactable.input(keyCode, scanCode, modifiers));
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean charTyped(char character, int modifiers) {
		// vanilla hands us the finished character, which is the only reliable way to get spaces and symbols
		interactableList.forEach(interactable -> interactable.charTyped(character, modifiers));
		return super.charTyped(character, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		mouseX /= uiScale();
		mouseY /= uiScale();
		for (Interactable interactable : interactableList) {
			if (interactable.getBoundingBox().isPositionInside((int) mouseX, (int) mouseY)) interactable.scroll();
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}
}
