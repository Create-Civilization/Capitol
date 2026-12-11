package com.createcivilization.capitol.client.gui.screen;

import com.createcivilization.capitol.client.gui.manager.CapitolManagerMenu;
import com.createcivilization.capitol.common.CapitolClientHooks;
import net.minecraft.client.Minecraft;

// Swaps in the real Manager GUI opener
public final class ManagerGuiClient {

	public static void register() {
		// the handler lands the snapshot in ClientManagerState before this runs
		CapitolClientHooks.openManagerGui = payload ->
			Minecraft.getInstance().setScreen(new CapitolManagerMenu());
	}

	private ManagerGuiClient() {}
}
