package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.gui.base.Asset;
import com.createcivilization.capitol.client.networking.ClientManagerState;
import com.createcivilization.capitol.client.networking.ClientSubClaimCache;
import com.createcivilization.capitol.common.data.Permission;
import com.createcivilization.capitol.common.data.SubClaimPlayerPermission;
import com.createcivilization.capitol.common.data.SubClaimSummary;
import com.createcivilization.capitol.common.networking.packets.C2SAddSubClaimPlayer;
import com.createcivilization.capitol.common.networking.packets.C2SDeleteSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2SRenameSubClaim;
import com.createcivilization.capitol.common.networking.packets.C2SRemoveSubClaimPlayer;
import com.createcivilization.capitol.common.networking.packets.C2SRequestSubClaimDetail;
import com.createcivilization.capitol.common.networking.packets.C2SSetSubClaimPermissions;
import com.createcivilization.capitol.common.networking.packets.C2SSetSubClaimPlayerPermission;
import com.createcivilization.capitol.common.networking.packets.C2STransferSubClaim;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimDetail;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class SubClaimsSection extends ManagerSection {

	SubClaimsSection(CapitolManagerMenu m) {
		super(m);
	}

	// the open sub-claim's detail panel

	// The sub-claim the panel is open on, or null while the page shows its list alone
	@Nullable
	SubClaimSummary openSubClaim;
	// The panel's copy of that sub-claim's bits, remembered so a fresh one can raise a rebuild
	@Nullable
	S2CSubClaimDetail detailShown;
	// Which of the panel's own three tabs is open
	int detailTab = DETAIL_TAB_PERMISSIONS;
	// The player whose own set the Players tab has opened, or null while it lists them
	@Nullable
	UUID detailPlayer;
	// Which face the Other tab shows: its three buttons, or the member picker it swaps in
	int otherStep = OTHER_BUTTONS;
	// The modal the panel has raised, or null while none is up
	@Nullable
	Prompt prompt;
	// The field that modal types into, for the two prompts that ask for text
	@Nullable
	PaperField promptField;
	final Scroll detailScroll = new Scroll();

	// The panel's own controls, all that answers a click
	@Override
	void addPage() {
		if (prompt != null) {
			// the modal covers the panel, so nothing behind it takes a click and its field stands alone
			m.addInteractable(new DetailDialog(m, prompt));
			if (promptField != null) {
				promptField.init(m);
				m.addInteractable(promptField);
			}
			return;
		}

		// a viewer who may not read m sub-claim gets its gated panel
		if (!canViewOpenSubClaim()) return;

		List<CornerTab> tabs = new ArrayList<>();
		tabs.add(m.panelTab(DETAIL_TAB_PERMISSIONS, "screen.capitol.manager.panel.permissions",
			detailTab == DETAIL_TAB_PERMISSIONS, () -> selectDetailTab(DETAIL_TAB_PERMISSIONS)));
		tabs.add(m.panelTab(DETAIL_TAB_PLAYERS, "screen.capitol.manager.panel.players",
			detailTab == DETAIL_TAB_PLAYERS, () -> selectDetailTab(DETAIL_TAB_PLAYERS)));
		if (canManageOpenSubClaim()) {
			tabs.add(m.panelTab(DETAIL_TAB_OTHER, "screen.capitol.manager.panel.other",
				detailTab == DETAIL_TAB_OTHER, () -> selectDetailTab(DETAIL_TAB_OTHER)));
		}
		m.addTabRow(tabs);

		int controlX = m.leftPos + DETAIL_LEFT + 2;
		int controlY = m.topPos + CONTROL_Y;
		// Back is navigation, so a read-only view keeps it
		boolean mayManage = canManageOpenSubClaim();
		if (detailTab == DETAIL_TAB_PLAYERS) {
			if (detailPlayer == null) {
				if (mayManage) m.addInteractable(m.control(controlX, controlY, "screen.capitol.manager.panel.add", this::openAddPlayer));
			} else {
				int back = controlX + m.chipWidth("screen.capitol.manager.panel.back");
				m.addInteractable(m.control(controlX, controlY, "screen.capitol.manager.panel.back", () -> selectPlayer(null)));
				if (mayManage) m.addInteractable(m.control(back + 3, controlY, "screen.capitol.manager.panel.remove", this::openRemovePlayer));
			}
		} else if (mayManage && detailTab == DETAIL_TAB_OTHER) {
			addOtherTab();
		}

		// the bar draws itself only when the tab's rows outgrow the panel, so it is always handed over
		m.addList("panel", new Scrollbar(m, detailScroll, this::detailRowCount,
			m.leftPos + DETAIL_RIGHT - SCROLLBAR_WIDTH - 1,
			m.topPos + detailListY(), m.topPos + PAGE_HEIGHT - PAGE_INSET, detailPitch()),
			m.leftPos + DETAIL_LEFT + 1, detailRowHeight());
	}

	// Whether the viewer may read the open sub-claim's details at all
	boolean canViewOpenSubClaim() {
		SubClaimSummary row = openSubClaim;
		UUID self = selfUuid();
		if (row == null || self == null) return false;
		if (self.equals(row.ownerUuid())) return true;
		if (m.isTeamOwner(self)) return true;
		long permissions = ClientManagerState.permissions();
		return Permission.VIEW_ALL_SUB_CLAIMS.hasPermission(permissions)
			|| Permission.MANAGE_SUB_CLAIMS_OTHERS.hasPermission(permissions);
	}

	// The Other tab: its three chips stacked in the panel, or the member picker the Transfer chip swaps in
	void addOtherTab() {
		if (otherStep == OTHER_TRANSFER) {
			m.addInteractable(m.control(m.leftPos + DETAIL_LEFT + 2, m.topPos + CONTROL_Y,
				"screen.capitol.manager.panel.back", this::closeTransfer));
			return;
		}
		int x = m.leftPos + DETAIL_LEFT + 2;
		int width = DETAIL_RIGHT - DETAIL_LEFT - SCROLLBAR_WIDTH - 6;
		int y = m.topPos + detailListY() + 2;
		m.addInteractable(new PanelChip(m, x, y, width, "screen.capitol.manager.panel.delete_claim", this::openDeleteClaim));
		m.addInteractable(new PanelChip(m, x, y + CONTROL_HEIGHT + 4, width, "screen.capitol.manager.panel.transfer_claim", this::openTransfer));
		m.addInteractable(new PanelChip(m, x, y + 2 * (CONTROL_HEIGHT + 4), width, "screen.capitol.manager.panel.rename_claim", this::openRenameClaim));
	}

	// Where the panel's rows start; a control line above them pushes them a line down
	int detailListY() {
		return DETAIL_LIST_Y + (panelHasControls() ? CONTROL_HEIGHT + 2 : 0);
	}

	// Whether the panel's open tab draws a control line above its rows
	boolean panelHasControls() {
		return detailTab == DETAIL_TAB_PLAYERS || (detailTab == DETAIL_TAB_OTHER && otherStep == OTHER_TRANSFER);
	}

	// the Players tab

	// Opens or closes one player's own set inside the Players tab; null returns to the list
	void selectPlayer(@Nullable UUID player) {
		detailPlayer = player;
		detailScroll.offset = 0;
		m.rebuild();
	}

	void openAddPlayer() {
		openPrompt(Prompt.ADD_PLAYER);
	}

	void openRemovePlayer() {
		openPrompt(Prompt.REMOVE_PLAYER);
	}

	// the Other tab

	void openDeleteClaim() {
		openPrompt(Prompt.DELETE_CLAIM);
	}

	void openRenameClaim() {
		openPrompt(Prompt.RENAME_CLAIM);
	}

	// Swaps the Other tab's three chips for the team's member list, the same rows the Team tab draws
	void openTransfer() {
		otherStep = OTHER_TRANSFER;
		detailScroll.offset = 0;
		m.rebuild();
	}

	void closeTransfer() {
		otherStep = OTHER_BUTTONS;
		detailScroll.offset = 0;
		m.rebuild();
	}

	// Hands the open sub-claim to one team-mate, which the picker's rows are for
	void handOver(UUID newOwner) {
		if (openSubClaim == null) return;
		PacketDistributor.sendToServer(new C2STransferSubClaim(openSubClaim.id(), newOwner));
		closeDetail();
		refreshSubClaims();
		m.rebuild();
	}

	// the panel's one modal

	// Raises the panel's modal, prefilled where it repeats something already known
	void openPrompt(Prompt which) {
		prompt = which;
		detailScroll.offset = 0;
		promptField = switch (which) {
			case ADD_PLAYER -> {
				// a name can be typed and sent in one go: Enter answers the prompt like its Add chip
				PaperField field = m.dialogField("screen.capitol.manager.panel.add_name", PLAYER_NAME_MAX);
				field.onEnter(this::submitPrompt);
				yield field;
			}
			case RENAME_CLAIM -> {
				PaperField field = m.dialogField("screen.capitol.manager.panel.rename_name", SUB_CLAIM_NAME_MAX);
				field.setValue(openSubClaim == null ? "" : openSubClaim.name());
				field.onEnter(this::submitPrompt);
				yield field;
			}
			default -> null;
		};
		m.rebuild();
		m.pendingFocus = promptField;
	}

	void closePrompt() {
		prompt = null;
		promptField = null;
		m.lastClick = null;
		m.pendingFocus = null;
		m.rebuild();
	}

	// Sends whatever the modal was asking for; the server re-checks every one of these
	void submitPrompt() {
		Prompt asking = prompt;
		if (asking == null || openSubClaim == null) return;
		String text = promptField == null ? "" : promptField.getValue().trim();
		if (asking.asksForText() && text.isEmpty()) return;

		UUID id = openSubClaim.id();
		switch (asking) {
			case ADD_PLAYER -> PacketDistributor.sendToServer(new C2SAddSubClaimPlayer(id, text));
			case RENAME_CLAIM -> {
				PacketDistributor.sendToServer(new C2SRenameSubClaim(id, text));
				refreshSubClaims();
			}
			case REMOVE_PLAYER -> {
				if (detailPlayer != null) PacketDistributor.sendToServer(new C2SRemoveSubClaimPlayer(id, detailPlayer));
			}
			case DELETE_CLAIM -> PacketDistributor.sendToServer(new C2SDeleteSubClaim(id));
		}

		closePrompt();
		if (asking == Prompt.DELETE_CLAIM) {
			// the row is gone, so the panel goes with it and the list is asked for again
			closeDetail();
			refreshSubClaims();
			m.rebuild();
		} else if (asking == Prompt.REMOVE_PLAYER) {
			selectPlayer(null);
		}
	}

	// Forgets the list it last asked for, so the server's fresh page is fetched again
	void refreshSubClaims() {
		m.requestedSubClaimList = null;
		m.requestSubClaims();
	}

	// Re-points the open panel at the list's fresh copy of its row, or closes it when it is gone
	void syncOpenSubClaim() {
		if (openSubClaim == null) return;
		for (SubClaimSummary row : m.subClaims()) {
			if (row.id().equals(openSubClaim.id())) {
				openSubClaim = row;
				return;
			}
		}
		closeDetail();
	}

	// leaving the section closes the panel, which belongs to the list it was opened from
	@Override
	void reset() {
		closeDetail();
		detailScroll.offset = 0;
	}

	// a click on the open panel's rows, or on a row of the list beside it
	@Override
	boolean clickRows(int x, int y) {
		if (openSubClaim != null && canViewOpenSubClaim() && overPanelList(x, y)) {
			int row = panelRowAt(x, y);
			if (row >= 0) {
				Long bits = toggleBits();
				if (bits != null) {
					togglePermission(PERMISSIONS.get(row), bits);
					return true;
				}
				if (detailTab == DETAIL_TAB_PLAYERS && row < detailPlayers().size()) {
					selectPlayer(detailPlayers().get(row).uuid());
					return true;
				}
				if (detailTab == DETAIL_TAB_OTHER && otherStep == OTHER_TRANSFER && row < m.teamSection.members().size()) {
					handOver(m.teamSection.members().get(row).uuid());
					return true;
				}
			}
		}
		int rail = m.rowAt(x, y);
		if (rail >= 0 && rail < m.subClaims().size()) {
			toggleDetail(m.subClaims().get(rail));
			return true;
		}
		return false;
	}

	@Override
	@Nullable
	Scroll scrollAt(int x, int y) {
		if (canViewOpenSubClaim() && overPanelList(x, y)) return detailScroll;
		return m.overList(x, y) ? m.subClaimScroll : null;
	}

	// Closes the panel and forgets the sub-claim it was showing
	void closeDetail() {
		openSubClaim = null;
	}

	// Opens the panel on one of the listed sub-claims
	void toggleDetail(SubClaimSummary row) {
		if (openSubClaim != null && openSubClaim.id().equals(row.id())) {
			closeDetail();
			m.rebuild();
			return;
		}
		openSubClaim = row;
		detailTab = DETAIL_TAB_PERMISSIONS;
		detailScroll.offset = 0;
		// the row's own bits show until the server's copy lands, so the panel is never blank
		if (canViewOpenSubClaim()) PacketDistributor.sendToServer(new C2SRequestSubClaimDetail(row.id()));
		m.rebuild();
	}

	// Switches the panel's own tab, which also drops the list the last one was showing
	void selectDetailTab(int index) {
		if (detailTab == index) return;
		detailTab = index;
		detailScroll.offset = 0;
		m.rebuild();
	}

	// Whether the viewer may act on the open sub-claim: its owner, the team's, or a sub-claim editor
	boolean canManageOpenSubClaim() {
		SubClaimSummary row = openSubClaim;
		UUID self = selfUuid();
		if (row == null || self == null) return false;
		if (self.equals(row.ownerUuid())) return true;
		if (m.isTeamOwner(self)) return true;
		return Permission.MANAGE_SUB_CLAIMS_OTHERS.hasPermission(ClientManagerState.permissions());
	}

	// Whether the open sub-claim belongs to the viewer, which is what its plain header is for
	boolean isOwnSubClaim(SubClaimSummary row) {
		UUID self = selfUuid();
		return self != null && self.equals(row.ownerUuid());
	}

	// The sub-claim's shared bits: the panel's own copy once it lands, the row's until then
	long currentPermissions() {
		if (openSubClaim == null) return 0L;
		S2CSubClaimDetail detail = ClientSubClaimCache.lastDetail();
		if (detail != null && detail.id().equals(openSubClaim.id())) return detail.permissions();
		return openSubClaim.permissions();
	}

	// The players holding their own permission set on the open sub-claim
	List<SubClaimPlayerPermission> detailPlayers() {
		if (openSubClaim == null) return List.of();
		S2CSubClaimDetail detail = ClientSubClaimCache.lastDetail();
		if (detail == null || !detail.id().equals(openSubClaim.id())) return List.of();
		return detail.players();
	}

	// The bits the open tab's switches act on: the sub-claim's shared set on the Permissions tab
	@Nullable
	Long toggleBits() {
		if (detailTab == DETAIL_TAB_PERMISSIONS) return currentPermissions();
		if (detailTab != DETAIL_TAB_PLAYERS || detailPlayer == null) return null;
		for (SubClaimPlayerPermission row : detailPlayers()) {
			if (row.uuid().equals(detailPlayer)) return row.permissions();
		}
		return null;
	}

	// How many rows the panel's open tab lists, which is what its wheel and scroll bar walk
	int detailRowCount() {
		if (detailTab == DETAIL_TAB_PERMISSIONS) return PERMISSIONS.size();
		if (detailTab == DETAIL_TAB_PLAYERS) {
			return detailPlayer == null ? detailPlayers().size() : PERMISSIONS.size();
		}
		if (detailTab == DETAIL_TAB_OTHER && otherStep == OTHER_TRANSFER)
			return canManageOpenSubClaim() ? m.teamSection.members().size() : 0;
		return 0;
	}

	// The name of the player the Players tab has open, for the confirmation that asks about them
	String detailPlayerName() {
		for (SubClaimPlayerPermission row : detailPlayers()) {
			if (row.uuid().equals(detailPlayer)) return row.name();
		}
		return "?";
	}

	// Every permission a sub-claim may grant, in declaration order
	static final List<Permission> PERMISSIONS = Permission.subClaimPermissions();

	// True once, when the server's copy of the open sub-claim's own bits has just landed
	boolean detailArrived() {
		if (openSubClaim == null) return false;
		S2CSubClaimDetail detail = ClientSubClaimCache.lastDetail();
		if (detail == null || !detail.id().equals(openSubClaim.id()) || detail == detailShown) return false;
		detailShown = detail;
		return true;
	}

	// Whether the mouse is over the panel's own list, where its wheel scrolls and its rows answer
	boolean overPanelList(int x, int y) {
		return openSubClaim != null && x >= m.leftPos + DETAIL_LEFT && x < m.leftPos + DETAIL_RIGHT
			&& y >= m.topPos + detailListY() && y < m.topPos + PAGE_HEIGHT - PAGE_INSET;
	}

	// The row of the panel's list the mouse is on, or -1 while the panel shows no rows
	int panelRowAt(double mouseX, double mouseY) {
		int total = detailRowCount();
		int pitch = detailPitch();
		int height = detailRowHeight();
		if (total == 0 || !overPanelList((int) mouseX, (int) mouseY)) return -1;
		int visible = m.visibleRows(detailListY(), pitch);
		return RowList.hit(detailScroll, total, visible, m.topPos + detailListY(), pitch, height, mouseY);
	}

	// Whether the panel's open tab lists switches, which are drawn at their own tighter pitch
	boolean detailShowsToggles() {
		if (detailTab == DETAIL_TAB_PERMISSIONS) return true;
		// one player's own set is the same switches, over that player's bits
		return detailTab == DETAIL_TAB_PLAYERS && detailPlayer != null;
	}

	int detailPitch() {
		return detailShowsToggles() ? TOGGLE_PITCH : BAR_PITCH;
	}

	int detailRowHeight() {
		return detailShowsToggles() ? TOGGLE_HEIGHT : BAR_HEIGHT;
	}

	// the open sub-claim's panel

	// The panel: its ink frame, then either the header with the open tab's rows, or
	@Override
	void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		// the list is refreshed now and then, so the panel re-reads its own row before drawing it
		syncOpenSubClaim();
		SubClaimSummary row = openSubClaim;
		if (row == null) return;

		int left = m.leftPos + DETAIL_LEFT;
		int right = m.leftPos + DETAIL_RIGHT;
		int top = m.topPos + DETAIL_TOP - 2;
		int bottom = m.topPos + PAGE_HEIGHT - PAGE_INSET;
		// a thin ink frame, set wide enough to clear the panel's own row of tabs
		inkFrame(guiGraphics, left - 2, top, right, bottom);

		if (!canViewOpenSubClaim()) {
			renderGatedPanel(guiGraphics, left, right, top);
			return;
		}
		renderPanelHeader(guiGraphics, row, left, m.topPos + DETAIL_TOP + 3);
		renderPanelRows(guiGraphics, mouseX, mouseY);
	}

	// What a viewer who may not read a team-mate's sub-claim gets
	void renderGatedPanel(GuiGraphics guiGraphics, int left, int right, int top) {
		roundRibbon(CAP_YELLOW).renderBlit(guiGraphics, (left + right - ROUND_WIDTH) / 2, top + 24);
		Component note = Component.translatable("screen.capitol.manager.panel.gated");
		int lineY = top + 24 + ROUND_HEIGHT + 10;
		for (String line : wrap(note.getString(), right - left - 10)) {
			guiGraphics.drawString(font(), line,
				left + (right - left - font().width(line)) / 2, lineY, SEARCH_INK, false);
			lineY += PROMPT_LINE_PITCH;
		}
	}

	// The header: whoever owns the sub-claim, its name, and how many blocks it covers
	void renderPanelHeader(GuiGraphics guiGraphics, SubClaimSummary row, int left, int top) {
		boolean own = isOwnSubClaim(row);
		int textX = left + 2;
		if (!own) {
			// another player's sub-claim leads with their face on a round ribbon
			roundRibbon(CAP_YELLOW).renderBlit(guiGraphics, left, top - 2);
			m.renderFace(guiGraphics, row.ownerUuid(),
				left + (ROUND_WIDTH - OWNER_FACE) / 2, top - 2 + (ROUND_HEIGHT - OWNER_FACE) / 2, OWNER_FACE);
			textX = left + ROUND_WIDTH + 4;
		}

		int room = m.leftPos + DETAIL_RIGHT - textX - 3;
		Component name = Component.translatable("screen.capitol.manager.panel.name", row.name());
		guiGraphics.drawString(font(), fit(name.getString(), room), textX, top, SEARCH_INK, false);

		int lineY = top + 10;
		if (!own) {
			Component owner = Component.translatable("screen.capitol.manager.panel.owner",
				row.ownerName() == null ? "?" : row.ownerName());
			guiGraphics.drawString(font(), fit(owner.getString(), room), textX, lineY, SEARCH_INK, false);
			lineY += 10;
		}
		guiGraphics.drawString(font(), fit(sizeLine(row), room), textX, lineY, SEARCH_INK, false);
	}

	// A sub-claim's size in blocks: its length along x, its depth along z and its height
	static String sizeLine(SubClaimSummary row) {
		return Component.translatable("screen.capitol.manager.panel.size",
			row.maxX() - row.minX() + 1, row.maxZ() - row.minZ() + 1, row.maxY() - row.minY() + 1).getString();
	}

	// The open tab's rows, scrolled to the window its own bar has parked them at
	void renderPanelRows(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		int total = detailRowCount();
		if (total == 0) return;

		boolean toggles = detailShowsToggles();
		boolean editable = canManageOpenSubClaim();
		Long bits = toggleBits();
		List<SubClaimPlayerPermission> players = toggles || detailTab != DETAIL_TAB_PLAYERS ? List.of() : detailPlayers();
		List<S2CTeamDirectory.MemberRow> team = detailTab == DETAIL_TAB_OTHER && canManageOpenSubClaim()
			? m.teamSection.members() : List.of();
		int left = m.leftPos + DETAIL_LEFT + 1;
		int right = m.leftPos + DETAIL_RIGHT - SCROLLBAR_WIDTH - 3;
		int pitch = detailPitch();
		int hovered = detailScroll.shown(panelRowAt(mouseX, mouseY));
		int visible = m.visibleRows(detailListY(), pitch);
		RowList.visit(detailScroll, total, visible, m.topPos + detailListY(), pitch, (index, y) -> {
			boolean hover = index == hovered;
			if (toggles) {
				renderToggleRow(guiGraphics, PERMISSIONS.get(index), bits == null ? 0L : bits, editable, hover, y, left, right);
			} else if (detailTab == DETAIL_TAB_PLAYERS) {
				SubClaimPlayerPermission player = players.get(index);
				renderPanelRow(guiGraphics, player.uuid(), player.name(), hover, y, left, right - left);
			} else {
				S2CTeamDirectory.MemberRow member = team.get(index);
				renderPanelRow(guiGraphics, member.uuid(), member.name(), hover, y, left, right - left);
			}
		});
	}

	// One switch row: the permission's name, and the switch at the row's end that reads red or green
	void renderToggleRow(GuiGraphics guiGraphics, Permission permission, long bits, boolean editable,
								 boolean hovered, int y, int left, int right) {
		if (hovered) guiGraphics.fill(left, y, right, y + TOGGLE_HEIGHT, 0x22000000);
		String text = fit(permissionLabel(permission).getString(),
			right - left - SWITCH_WIDTH - 8);
		guiGraphics.drawString(font(), text, left + 2,
			y + (TOGGLE_HEIGHT - font().lineHeight) / 2 + 1, editable ? SEARCH_INK : MUTED_INK, false);

		boolean on = permission.hasPermission(bits);
		int switchX = right - SWITCH_WIDTH - 2;
		int switchY = y + (TOGGLE_HEIGHT - SWITCH_HEIGHT) / 2;
		guiGraphics.fill(switchX, switchY, switchX + SWITCH_WIDTH, switchY + SWITCH_HEIGHT,
			editable ? SEARCH_EDGE : MUTED_INK);
		guiGraphics.fill(switchX + 1, switchY + 1, switchX + SWITCH_WIDTH - 1, switchY + SWITCH_HEIGHT - 1,
			on ? SWITCH_ON : SWITCH_OFF);
		// the knob sits at the end the switch is set to, so its state reads without the colour alone
		int knobX = on ? switchX + SWITCH_WIDTH - 4 : switchX + 2;
		guiGraphics.fill(knobX, switchY + 1, knobX + 2, switchY + SWITCH_HEIGHT - 1, 0xFFFFFFFF);
	}

	// One face row of the panel: the same bar art the lists use, stretched to the panel's width
	void renderPanelRow(GuiGraphics guiGraphics, @Nullable UUID player, String name, boolean hovered,
								int y, int x, int width) {
		Asset.Blit bar = panelBar(width);
		if (hovered) bar.renderBlit(guiGraphics, x, y, width + HOVER_DROP, BAR_HEIGHT);
		else bar.renderBlit(guiGraphics, x, y);
		m.renderFaceRow(guiGraphics, player, name, x, y, width);
	}

	// The bar art at the panel's width: its own colour is fixed, so only the width ever moves
	static Asset.Blit panelBar(int width) {
		return SHEET.blit(BAR_U, BAR_V + BAR_PITCH * CAP_YELLOW, BAR_WIDTH, BAR_HEIGHT)
			.stretchedTo(width, BAR_HEIGHT);
	}

	// Flips one bit of whatever set the open tab shows
	void togglePermission(Permission permission, long bits) {
		if (openSubClaim == null || !canManageOpenSubClaim()) return;
		long next = permission.toggle(bits);
		if (detailTab == DETAIL_TAB_PLAYERS && detailPlayer != null) {
			PacketDistributor.sendToServer(new C2SSetSubClaimPlayerPermission(openSubClaim.id(), detailPlayer, next));
		} else {
			PacketDistributor.sendToServer(new C2SSetSubClaimPermissions(openSubClaim.id(), next));
		}
	}
}
