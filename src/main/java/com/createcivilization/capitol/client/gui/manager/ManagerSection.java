package com.createcivilization.capitol.client.gui.manager;

// One part of the Manager (mail, roles, the sub-claim panel) with the state and layout that belong to it.
// The screen keeps the ribbons and the shared bits; it hands each section what it needs through m.
abstract class ManagerSection {

	final CapitolManagerMenu m;

	ManagerSection(CapitolManagerMenu m) {
		this.m = m;
	}
}
