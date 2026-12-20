package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.Interactable;

// The common footing of the Manager's own widgets: placed by the screen each frame rather than moved or hidden
// by it, and each only needs to know whether the mouse is resting on it.
abstract class ManagerWidget implements Interactable {

	boolean hovered;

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

	// most of the Manager's widgets are buttons; the bar and the fields are not
	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public void hovered(int x, int y) {
		hovered = true;
	}

	@Override
	public void hoverLeave(int x, int y) {
		hovered = false;
	}
}
