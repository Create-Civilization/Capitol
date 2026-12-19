package com.createcivilization.capitol.client.gui.manager;

import com.createcivilization.capitol.client.CapitolKeyBindings;
import com.createcivilization.capitol.client.gui.base.Asset;
import com.createcivilization.capitol.client.gui.base.Interactable;
import com.createcivilization.capitol.client.gui.base.SmartScreen;
import com.createcivilization.capitol.client.gui.interactables.TextInputInteractable;
import com.createcivilization.capitol.client.networking.ClientManagerState;
import com.createcivilization.capitol.client.networking.ClientMailCache;
import com.createcivilization.capitol.client.networking.ClientSubClaimCache;
import com.createcivilization.capitol.client.networking.ClientTeamDirectoryCache;
import com.createcivilization.capitol.common.data.SubClaimSummary;
import com.createcivilization.capitol.common.data.TeamSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SCreateSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SRenameSubTab;
import com.createcivilization.capitol.common.networking.packets.C2SRequestSubClaims;
import com.createcivilization.capitol.common.networking.packets.C2SRequestTeamDirectory;
import com.createcivilization.capitol.common.networking.packets.S2CInboxPage;
import com.createcivilization.capitol.common.networking.packets.S2CSubClaimsPage;
import com.createcivilization.capitol.common.networking.packets.S2CTeamDirectory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import static com.createcivilization.capitol.client.gui.manager.ManagerLayout.*;

import static com.createcivilization.capitol.client.gui.manager.ManagerSheet.*;
import static com.createcivilization.capitol.client.gui.manager.ManagerText.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.IntSupplier;

// The per-player Manager GUI, opened by '/capitol menu' and the open-menu keybind rather than by a capitol block.
// This is the screen itself: the page, the ribbons along its top edge, the Team section and whatever is shared.
// Mail, Roles and the sub-claim panel each have their own section class, the art is in ManagerSheet,
// the sums for placing things in ManagerLayout and the word handling in ManagerText.
public class CapitolManagerMenu extends SmartScreen {

	// a held key repeats, so the key that opened the screen can't close it again in the first moments
	private static final long OPEN_GRACE_MILLIS = 300;
	private final long openedAt = System.currentTimeMillis();

	// Tab moves between the ribbons, tabs and buttons, but not under a popup, which has its own keys
	@Override
	protected boolean keyboardNavigation() {
		return true;
	}

	@Override
	protected boolean canNavigate() {
		return !modalOpen();
	}

	// the sections reach the screen's own list from outside its class
	@Override
	public void addInteractable(Interactable interactable) {
		super.addInteractable(interactable);
	}

	// A page taller or wider than the screen (a large GUI scale on a small window) is drawn smaller to fit
	@Override
	protected float uiScale() {
		float fitHeight = (this.height - 2 * SCREEN_MARGIN) / (float) PAGE_HEIGHT;
		float fitWidth = (this.width - 2 * SCREEN_MARGIN) / (float) PAGE_WIDTH;
		return Math.max(0.25f, Math.min(1f, Math.min(fitHeight, fitWidth)));
	}

	// The page's top-left corner, centred on the screen as the sheet's own size
	int leftPos, topPos;

	// in screen coordinates of the horizontal ribbons and the search field.
	int rowLeft() {
		return this.leftPos + ROW_LEFT;
	}

	// The section the Manager GUI reopens on, kept as the section so hiding a ribbon can't pick the wrong one
	static Section lastOpen = Section.TEAM;

	final List<Section> sections;
	final PaperField search = new PaperField(this, "screen.capitol.manager.search", 64,
		this::rowLeft, () -> topPos + searchY(), ROW_WIDTH);
	final PaperField subClaimSearch = new PaperField(this, "screen.capitol.manager.search_subclaims", 64,
		this::rowLeft, () -> topPos + searchY(), ROW_WIDTH);
	Section selected;
	boolean membersRequested;
	int openSubTab = -1; //which sub-tab is open, or -1 for member list. 0 is team's sub-claims, 1 is player's own, and 2 upwards are custom tabs.
	/**
	 * The list the open tab last asked the server for, as "who|name filter": the team's list and the
	 * player's own are two different reads, and a custom tab narrows the team's by its name. Will change later.
	 */
	@Nullable
	String requestedSubClaimList;
	// How many custom tabs the row was built for, so one arriving from the server can add itself.
	int builtTabCount = -1;
	boolean dialogOpen;
	int dialogColour = CAP_BLACK;
	/** The custom tab the dialog edits, or null while it is making a new one. */
	@Nullable
	TeamSubTab dialogTab;
	/** True once the dialog has been asked to delete, so its buttons become the confirmation. */
	boolean deleteConfirm;
	@Nullable
	PaperField dialogName;
	// The field to focus once the click that opened its dialog has finished handing itself over
	@Nullable
	Interactable pendingFocus;
	// each list's scroll position

	final Scroll subClaimScroll = new Scroll();

	final TeamSection teamSection = new TeamSection(this);
	final MailSection mailSection = new MailSection(this);
	final RolesSection rolesSection = new RolesSection(this);
	final SubClaimPanel claimPanel = new SubClaimPanel(this);

	public CapitolManagerMenu() {
		super(Component.translatable("screen.capitol.manager.title"));
		long permissions = ClientManagerState.permissions();
		this.sections = ClientManagerState.hasTeam()
			? Arrays.stream(Section.values())
				.filter(section -> section.visible(permissions))
				// mail is a server switch: with it off the section would only offer refusals
				.filter(section -> section != Section.MAIL || ClientManagerState.mailEnabled())
				.toList()
			: List.of();
		this.selected = sections.contains(lastOpen) ? lastOpen : sections.isEmpty() ? null : sections.getFirst();
		// the sub-claim section opens on the team's own list, so it is never a bare page on the first open
		if (this.selected == Section.SUBCLAIMS) this.openSubTab = SUBTAB_ALL;
	}

	/*
	 * Where the row starts, measured over every section rather than the visible ones: the row
	 * stays centred on the page and a hidden ribbon leaves its column empty.
	 */
	int rowInset() {
		int count = Section.values().length;
		int rowWidth = count * RIBBON_WIDTH + (count - 1) * (RIBBON_PITCH - RIBBON_WIDTH);
		return (PAGE_WIDTH - rowWidth) / 2;
	}

	@Override
	protected Asset.Blit getBackgroundBlit() {
		return PAGE;
	}

	@Override
	protected void init() {
		this.leftPos = (int) (this.width / uiScale() - PAGE_WIDTH) / 2;
		this.topPos = (int) (this.height / uiScale() - PAGE_HEIGHT) / 2;
		super.init();
		// a fresh screen asks for the member snapshot it draws; a resize reuses the one it has
		if (ClientManagerState.hasTeam() && !membersRequested) {
			membersRequested = true;
			PacketDistributor.sendToServer(new C2SRequestTeamDirectory());
		}
		rebuild();
	}

	// Keeps the interactables in step with the open section: the rows of tabs, plus the search field.
	void rebuild() {
		getInteractableList().clear();
		for (Section section : sections) addInteractable(new RibbonTab(this, section));

		if (selected == Section.MAIL) {
			mailSection.addMailTabs();
			mailSection.addMailPage();
			return;
		}

		if (selected == Section.SUBCLAIMS) {
			builtTabCount = subTabs().size();
			addSubTabs();
			requestSubClaims();
			if (dialogOpen) {
				// the dialog is modal while it is up, so nothing else on the page takes a click. The field
				// steps out for the delete confirmation, where only the two buttons belong.
				addInteractable(new SubTabDialog(this));
				if (dialogName != null && !deleteConfirm) {
					dialogName.init(this);
					addInteractable(dialogName);
				}
				return;
			}
			// an open sub-claim takes over the right of the page
			if (claimPanel.openSubClaim != null) {
				claimPanel.addPanel();
				return;
			}
			addList("subs", railScrollbar(subClaimScroll, () -> subClaims().size()), rowLeft(), BAR_HEIGHT);
		} else if (selected == Section.ROLES) {
			rolesSection.addRolePage();
			return;
		} else if (selected == Section.TEAM) {
			if (!teamSection.addPage()) return;
		} else {
			return;
		}

		addField(searchField());
	}

	// One chip of the panel's control line, as wide as its own label needs
	PanelChip control(int x, int y, String labelKey, Runnable action) {
		return new PanelChip(this, x, y, chipWidth(labelKey), labelKey, action);
	}

	int chipWidth(String labelKey) {
		return this.font.width(Component.translatable(labelKey)) + 8;
	}

	// One ink-ringed paper chip with a centred label; a chip out of season is left pale
	void drawDialogButton(GuiGraphics guiGraphics, int x, int y, int width, Component label, boolean live) {
		paperBox(guiGraphics, x, y, width, BUTTON_HEIGHT, live ? SEARCH_FILL : PAPER_DIM);
		guiGraphics.drawString(font, label, x + (width - font.width(label)) / 2,
			y + (BUTTON_HEIGHT - font.lineHeight) / 2 + 1, live ? SEARCH_INK : MUTED_INK, false);
	}

	// Whether a dialog or the panel's own prompt is covering the page, which makes the page modal
	boolean modalOpen() {
		return dialogOpen || rolesSection.roleDialogOpen || claimPanel.prompt != null;
	}

	// Whether the viewer leads the team, which the snapshot's own member rows carry
	boolean isTeamOwner(UUID self) {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		if (directory == null) return false;
		for (S2CTeamDirectory.MemberRow member : directory.members()) {
			if (member.uuid().equals(self)) return member.owner();
		}
		return false;
	}

	// How many rows of a list that starts at listY fit before the page's bottom edge
	int visibleRows(int listY, int pitch) {
		return visibleRows(listY, pitch, PAGE_HEIGHT - PAGE_INSET);
	}

	// The same for a list with something under it: its rows may not run past bottomY
	int visibleRows(int listY, int pitch, int bottomY) {
		int bottom = this.topPos + bottomY;
		return Math.max(1, (bottom - (this.topPos + listY)) / pitch);
	}

	// The row of corner tabs: the two defaults, the team's customs, then the chip that adds one
	void addSubTabs() {
		List<TeamSubTab> customs = subTabs();
		List<Interactable> row = new ArrayList<>();
		if (plusIndex() >= 0) row.add(new PlusChip(this, () -> rowLeft() + plusIndex() * CAP_STEP + PLUS_GAP,
			() -> topPos + subTabY(), "screen.capitol.manager.subtab.add", this::openDialog));
		for (int i = 0; i < customs.size(); i++) {
			int index = 2 + i;
			TeamSubTab tab = customs.get(i);
			// a custom tab is the only editable kind, so it is the only one with a right-click action
			row.add(new CornerTab(this, index, rowLeft(), this.topPos + subTabY(), subTabColour(index),
				Component.literal(tab.name()), index == openSubTab,
				() -> selectSubTab(index), () -> openEditDialog(index)));
		}
		row.add(new CornerTab(this, SUBTAB_MINE, rowLeft(), this.topPos + subTabY(), subTabColour(SUBTAB_MINE),
			Component.translatable("screen.capitol.manager.subtab.mine"), SUBTAB_MINE == openSubTab,
			() -> selectSubTab(SUBTAB_MINE), null));
		row.add(new CornerTab(this, SUBTAB_ALL, rowLeft(), this.topPos + subTabY(), subTabColour(SUBTAB_ALL),
			Component.translatable("screen.capitol.manager.subtab.all"), SUBTAB_ALL == openSubTab,
			() -> selectSubTab(SUBTAB_ALL), null));
		// left-most last, so no piece can end up drawn over the tab to its right
		row.sort(Comparator.comparingInt(Interactable::getX).reversed());
		row.forEach(this::addInteractable);
	}

	// A paper field, handed the screen so it can draw its caret, then the page so it can be clicked
	void addField(PaperField field) {
		field.init(this);
		addInteractable(field);
	}

	CornerTab tab(int index, int colour, String labelKey, boolean open, Runnable onClick) {
		return tab(index, colour, Component.translatable(labelKey), open, onClick);
	}

	CornerTab tab(int index, int colour, Component label, boolean open, Runnable onClick) {
		return new CornerTab(this, index, rowLeft(), this.topPos + subTabY(), colour, label, open, onClick, null);
	}

	// One tab of the panel's own row, which starts inside the page rather than on its edge
	CornerTab panelTab(int index, String labelKey, boolean open, Runnable onClick) {
		return new CornerTab(this, index, leftPos + DETAIL_LEFT, this.topPos + DETAIL_TABS_Y, CAP_YELLOW,
			Component.translatable(labelKey), open, onClick, null);
	}

	void addTabRow(List<CornerTab> tabs) {
		List<Interactable> row = new ArrayList<>(tabs);
		row.sort(Comparator.comparingInt(Interactable::getX).reversed());
		row.forEach(this::addInteractable);
	}

	
	// opens a sub-tab, or closes it when it is the one already open
	void selectSubTab(int index) {
		openSubTab = openSubTab == index ? -1 : index;
		// a filter typed for one list must not thin the next one out
		search.setValue("");
		subClaimSearch.setValue("");
		// the rows behind the panel are a different list now, so the panel closes with them
		claimPanel.closeDetail();
		rebuild();
	}

	// The field filtering whichever list the open section shows, so a placeholder can name it
	PaperField searchField() {
		return selected == Section.SUBCLAIMS ? subClaimSearch : search;
	}

	// The add button on the ribbon, or -1 while they still have all three customs.
	int plusIndex() {
		int customs = subTabs().size();
		return customs < TeamSubTab.MAX_PER_PLAYER ? customs + 2 : -1;
	}

	void openDialog() {
		dialogOpen = true;
		dialogTab = null;
		deleteConfirm = false;
		dialogColour = CAP_BLACK;
		dialogName = dialogField("screen.capitol.manager.subtab.dialog.name", TeamSubTab.MAX_NAME);
		dialogName.onEnter(this::submitDialog);
		rebuild();
		pendingFocus = dialogName;
	}

	/** Opens the same dialog on an existing custom tab, prefilled so it can be renamed or deleted. */
	void openEditDialog(int index) {
		TeamSubTab tab = customTab(index);
		if (tab == null) return;
		dialogOpen = true;
		dialogTab = tab;
		deleteConfirm = false;
		dialogColour = tab.colour();
		dialogName = dialogField("screen.capitol.manager.subtab.dialog.name", TeamSubTab.MAX_NAME);
		dialogName.setValue(tab.name());
		dialogName.onEnter(this::submitDialog);
		rebuild();
		pendingFocus = dialogName;
	}

	void closeDialog() {
		dialogOpen = false;
		dialogTab = null;
		deleteConfirm = false;
		dialogName = null;
		lastClick = null;
		pendingFocus = null;
		rebuild();
	}

	// Add sends the new tab, Save renames the edited one; the server re-checks both
	void submitDialog() {
		if (dialogName == null || dialogName.getValue().trim().isEmpty()) return;
		String name = dialogName.getValue().trim();
		if (dialogTab != null) {
			PacketDistributor.sendToServer(new C2SRenameSubTab(dialogTab.id(), name, dialogColour));
		} else {
			// the server re-cuts the name, the colour and the player's three-tab cap before it stores any
			PacketDistributor.sendToServer(new C2SCreateSubTab(name, dialogColour));
		}
		closeDialog();
	}

	// Asks the server for the sub-claims the open tab lists
	void requestSubClaims() {
		if (openSubTab < 0) return;
		TeamSubTab custom = customTab(openSubTab);
		boolean mine = openSubTab == SUBTAB_MINE || custom != null;
		String query = custom == null ? "" : custom.name();
		String key = (mine ? "mine|" : "team|") + query;
		if (key.equals(requestedSubClaimList)) return;
		requestedSubClaimList = key;
		UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
		if (mine && self == null) return;
		PacketDistributor.sendToServer(new C2SRequestSubClaims(0, !mine, mine ? self.toString() : "", query));
	}

	void select(Section section) {
		if (section == selected) return;
		this.selected = section;
		lastOpen = section;
		// a panel belongs to the list it was opened from, so leaving the section closes it
		claimPanel.closeDetail();
		claimPanel.detailScroll.offset = 0;
		// the mail reader covers its page the same way, so it closes with it
		if (section != Section.MAIL) {
			mailSection.openMail = null;
			mailSection.mailBodyScroll.offset = 0;
		}
		// the sub-claim section lands on the team's list rather than a bare page of tabs
		if (section == Section.SUBCLAIMS && openSubTab < 0) openSubTab = SUBTAB_ALL;
		if (section != Section.ROLES) {
			rolesSection.openRoleId = null;
			rolesSection.rolePicking = false;
			rolesSection.roleDeleteArmed = false;
			rolesSection.roleDialogOpen = false;
			rolesSection.roleDialogName = null;
			rolesSection.roleName = null;
		}
		rebuild();
	}

	// Escape answers whatever modal is up first
	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		// the key that opens the Manager closes it too, like E does for the inventory (not while typing in a field)
		if (CapitolKeyBindings.openMenu.matches(keyCode, scanCode) && !(lastClick instanceof TextInputInteractable)
			&& System.currentTimeMillis() - openedAt > OPEN_GRACE_MILLIS) {
			onClose();
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			if (rolesSection.roleDialogOpen) {
				rolesSection.closeRoleDialog();
				return true;
			}
			if (selected == Section.ROLES && rolesSection.rolePicking) {
				rolesSection.closeRolePicks();
				return true;
			}
			if (dialogOpen) {
				closeDialog();
				return true;
			}
			if (claimPanel.prompt != null) {
				claimPanel.closePrompt();
				return true;
			}
			if (mailSection.openMail != null) {
				// the reader is a page of its own, so Escape leaves it rather than the whole Manager GUI
				mailSection.closeMail();
				return true;
			}
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		float scale = uiScale();
		guiGraphics.pose().pushPose();
		guiGraphics.pose().scale(scale, scale, 1f);
		try {
			renderPage(guiGraphics, (int) (mouseX / scale), (int) (mouseY / scale), partialTick);
		} finally {
			guiGraphics.pose().popPose();
		}
	}

	private void renderPage(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		// a pressed row may have rebuilt the page; the list that came back takes the keyboard again
		if (refocusList != null) {
			for (Interactable interactable : getInteractableList()) {
				if (interactable instanceof ListCursor cursor && cursor.id.equals(refocusList)) focusItem(cursor);
			}
			refocusList = null;
		}
		super.render(guiGraphics, mouseX, mouseY, partialTick);
		// a dialog's field takes focus here rather than in the click handler that opened it
		if (pendingFocus != null) {
			lastClick = pendingFocus;
			pendingFocus = null;
		}
		if (sections.isEmpty()) {
			// no team, so no ribbons either: say why the page is bare
			Component note = Component.translatable("screen.capitol.manager.no_team");
			guiGraphics.drawString(this.font, note, this.leftPos + (PAGE_WIDTH - this.font.width(note)) / 2,
				this.topPos + PAGE_HEIGHT / 2, LABEL_INK, true);
		} else if (selected == Section.TEAM) {
			teamSection.render(guiGraphics, rowAt(mouseX, mouseY));
		} else if (selected == Section.SUBCLAIMS) {
			// a new tab arrives from the server, so the row follows the directory
			if (subTabs().size() != builtTabCount) rebuild();
			// a dialog or the panel's own prompt is modal
			if (modalOpen()) return;
			// the panel's own copy of a sub-claim's bits arrives after the row is clicked and it carries the per-player rows, so the panel is rebuilt once it lands
			if (claimPanel.detailArrived()) rebuild();
			renderSubClaims(guiGraphics, subClaimScroll.shown(rowAt(mouseX, mouseY)));
			if (claimPanel.openSubClaim != null) claimPanel.renderPanel(guiGraphics, mouseX, mouseY);
		} else if (selected == Section.ROLES) {
			// the dialog dims the page and draws itself, so the list behind it is left bare
			if (rolesSection.roleDialogOpen) return;
			rolesSection.renderRoles(guiGraphics, mouseX, mouseY);
		} else if (selected == Section.MAIL) {
			// a pushed count belongs in the Inbox tab's tooltip, and a landed page belongs in the boxes
			S2CInboxPage page = ClientMailCache.lastPage();
			if (ClientMailCache.unread() != mailSection.builtMailUnread || page != mailSection.shownMailPage) {
				mailSection.shownMailPage = page;
				rebuild();
			}
			mailSection.renderMail(guiGraphics, mailSection.mailTargetScroll.shown(rowAt(mouseX, mouseY)));
		}
	}

	// the team section

	// clear of the longest ribbon; the search bar and rows start just under the sub-tabs
	static int subTabY() {
		return PAGE_TOP;
	}

	// The Team section has no tab row above its field, so its bar and rows sit a row higher
	static int teamSearchY() {
		return PAGE_TOP;
	}

	static int teamListY() {
		return teamSearchY() + BAR_HEIGHT + ROW_GAP + 1;
	}

	// The field and rows of any section that carries a corner-tab row
	static int tabbedSearchY() {
		return subTabY() + CAP_HEIGHT + ROW_GAP;
	}

	static int tabbedListY() {
		return tabbedSearchY() + BAR_HEIGHT + ROW_GAP + 1;
	}

	// Whether the open section draws a row of corner tabs, which pushes its content a row down
	boolean hasTabRow() {
		return selected == Section.SUBCLAIMS || selected == Section.MAIL || teamSection.hasTabs();
	}

	// Where the open section's field sits, and where its rows start
	int searchY() {
		return hasTabRow() ? tabbedSearchY() : teamSearchY();
	}

	int listY() {
		return hasTabRow() ? tabbedListY() : teamListY();
	}

	// Which row of the open section's list the mouse is on
	int rowAt(double mouseX, double mouseY) {
		if (selected == Section.MAIL) return mailSection.mailRowAt(mouseX, mouseY);
		boolean subs = selected == Section.SUBCLAIMS;
		return listRowAt(mouseX, mouseY, rowCount(), subs ? subClaimScroll : teamSection.scroll, listY(), rowWidth());
	}

	// The index of the scrolled row under the mouse in one list, or -1 when it is on none
	int listRowAt(double mouseX, double mouseY, int total, Scroll scroll, int listY, int width) {
		return listRowAt(mouseX, mouseY, total, scroll, listY, width, PAGE_HEIGHT - PAGE_INSET);
	}

	int listRowAt(double mouseX, double mouseY, int total, Scroll scroll, int listY, int width,
						  int bottomY) {
		int x = rowLeft();
		if (mouseX < x || mouseX >= x + width + HOVER_DROP) return -1;
		int visible = visibleRows(listY, BAR_PITCH, bottomY);
		return RowList.hit(scroll, total, visible, this.topPos + listY, BAR_PITCH, BAR_HEIGHT, mouseY);
	}

	// How wide the open section's rows are drawn: a mere tip while a sub-claim's panel is up
	int rowWidth() {
		return selected == Section.SUBCLAIMS && claimPanel.openSubClaim != null ? TONGUE_WIDTH : ROW_WIDTH;
	}

	// Whether the mouse is over the open section's list rather than the panel or the ribbons
	boolean overList(int x, int y) {
		if (selected == Section.MAIL) return mailSection.overMailTargets(x, y);
		return x >= rowLeft() && x < rowLeft() + rowWidth() + HOVER_DROP
			&& y >= this.topPos + listY() && y < this.topPos + PAGE_HEIGHT - PAGE_INSET;
	}

	// The list the keyboard last pressed a row of, so focus returns to it if the press rebuilds the page
	@Nullable
	String refocusList;

	// Adds a list's scroll bar together with the keyboard cursor that walks its rows
	void addList(String id, Scrollbar bar, int rowX, int rowHeight) {
		addInteractable(bar);
		addInteractable(new ListCursor(this, id, bar, rowX, rowHeight));
	}

	// A list's scroll bar, parked against the right of the page's own row band
	Scrollbar railScrollbar(Scroll scroll, IntSupplier total) {
		return new Scrollbar(this, scroll, total, rowLeft() + ROW_WIDTH + 2,
			this.topPos + listY(), this.topPos + PAGE_HEIGHT - PAGE_INSET, BAR_PITCH);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0 && !modalOpen() && clickPageRows((int) (mouseX / uiScale()), (int) (mouseY / uiScale()))) return true;
		return super.mouseClicked(mouseX, mouseY, button);
	}

	// Answers a click on one of the page's own rows
	boolean clickPageRows(int x, int y) {
		if (selected == Section.MAIL) return mailSection.clickMailRows(x, y);
		if (selected == Section.ROLES) return rolesSection.clickRoleRows(x, y);
		if (selected != Section.SUBCLAIMS) return false;
		if (claimPanel.openSubClaim != null && claimPanel.canViewOpenSubClaim() && claimPanel.overPanelList(x, y)) {
			int row = claimPanel.panelRowAt(x, y);
			if (row >= 0) {
				Long bits = claimPanel.toggleBits();
				if (bits != null) {
					claimPanel.togglePermission(claimPanel.PERMISSIONS.get(row), bits);
					return true;
				}
				if (claimPanel.detailTab == DETAIL_TAB_PLAYERS && row < claimPanel.detailPlayers().size()) {
					claimPanel.selectPlayer(claimPanel.detailPlayers().get(row).uuid());
					return true;
				}
				if (claimPanel.detailTab == DETAIL_TAB_OTHER && claimPanel.otherStep == OTHER_TRANSFER && row < teamSection.members().size()) {
					claimPanel.handOver(teamSection.members().get(row).uuid());
					return true;
				}
			}
		}
		int rail = rowAt(x, y);
		if (rail >= 0 && rail < subClaims().size()) {
			claimPanel.toggleDetail(subClaims().get(rail));
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		Scroll scroll = scrollY == 0 ? null : scrollAt((int) (mouseX / uiScale()), (int) (mouseY / uiScale()));
		if (scroll != null) scroll.offset -= (int) Math.signum(scrollY);
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	// The list the cursor is over, so the wheel moves the one being pointed at
	@Nullable
	Scroll scrollAt(int x, int y) {
		if (selected == Section.ROLES) return rolesSection.roleScrollAt(x, y);
		if (selected == Section.MAIL) {
			if (mailSection.overMailReader(x, y)) return mailSection.mailBodyScroll;
			return mailSection.overMailTargets(x, y) ? mailSection.mailTargetScroll : null;
		}
		if (claimPanel.canViewOpenSubClaim() && claimPanel.overPanelList(x, y)) return claimPanel.detailScroll;
		if (!overList(x, y)) return null;
		return selected == Section.SUBCLAIMS ? subClaimScroll : selected == Section.TEAM ? teamSection.scroll : null;
	}

	// The team's roles in hierarchy order, top first, exactly as the directory lists them
	List<S2CTeamDirectory.RoleRow> directoryRoles() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		return directory == null ? List.of() : directory.roles();
	}

	// The team's members in name order, before any page's own filter is applied
	private final Cached<List<S2CTeamDirectory.MemberRow>> sortedMembers = new Cached<>();
	private final Cached<List<SubClaimSummary>> shownSubClaims = new Cached<>();

	List<S2CTeamDirectory.MemberRow> directoryMembers() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		if (directory == null) return List.of();
		return sortedMembers.get(() -> directory.members().stream()
			.sorted(Comparator.comparing(member -> member.name().toLowerCase(Locale.ROOT)))
			.toList(), directory);
	}

	// the team's custom sub-tabs, in the server's order
	List<TeamSubTab> subTabs() {
		S2CTeamDirectory directory = ClientTeamDirectoryCache.directory();
		return directory == null ? List.of() : directory.subTabs();
	}

	// the custom tab an index names, or null for the two defaults
	@Nullable
	TeamSubTab customTab(int index) {
		List<TeamSubTab> tabs = subTabs();
		int custom = index - 2;
		return custom >= 0 && custom < tabs.size() ? tabs.get(custom) : null;
	}

	// The colour a sub-tab wears: the sheet's black for the team's list, its gold for the player's
	int subTabColour(int index) {
		if (index == SUBTAB_ALL) return CAP_BLACK;
		if (index == SUBTAB_MINE) return CAP_YELLOW;
		TeamSubTab tab = customTab(index);
		return tab == null ? CAP_BLACK : tab.colour();
	}

	// the open tab's rows, held to the page's scope and narrowed like the members
	List<SubClaimSummary> subClaims() {
		// no tab open: the section shows its row of tabs and nothing else
		if (openSubTab < 0) return List.of();
		S2CSubClaimsPage page = ClientSubClaimCache.lastPage();
		if (page == null) return List.of();
		return shownSubClaims.get(() -> filterSubClaims(page), page, ClientTeamDirectoryCache.directory(),
			openSubTab, searchField().getValue());
	}

	private List<SubClaimSummary> filterSubClaims(S2CSubClaimsPage page) {
		List<SubClaimSummary> scoped = page.subClaims();
		if (openSubTab == SUBTAB_MINE) {
			UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
			scoped = scoped.stream().filter(row -> self != null && self.equals(row.ownerUuid())).toList();
		} else if (customTab(openSubTab) instanceof TeamSubTab tab) {
			scoped = scoped.stream().filter(row -> tab.matches(row.name())).toList();
		}

		String query = searchField().getValue().trim().toLowerCase(Locale.ROOT);
		return scoped.stream()
			.filter(row -> query.isEmpty() || row.name().toLowerCase(Locale.ROOT).contains(query))
			.sorted(Comparator.comparing(row -> row.name().toLowerCase(Locale.ROOT)))
			.toList();
	}

	// how many rows the open list has
	int rowCount() {
		return selected == Section.SUBCLAIMS ? subClaims().size() : teamSection.members().size();
	}

	// A sub-claim tab's list: the member rows' geometry
	void renderSubClaims(GuiGraphics guiGraphics, int hovered) {
		List<SubClaimSummary> rows = subClaims();
		int x = rowLeft();
		boolean tucked = claimPanel.openSubClaim != null;
		int visible = visibleRows(listY(), BAR_PITCH);
		subClaimScroll.clamp(rows.size(), visible);
		int top = this.topPos + listY();

		if (rows.isEmpty()) {
			// a tucked list says nothing: the note would land across the panel the tip made room for
			if (tucked) return;
			Component note = Component.translatable("screen.capitol.manager.subtab.empty");
			guiGraphics.drawString(this.font, note, x + (ROW_WIDTH - this.font.width(note)) / 2,
				top, SEARCH_INK, false);
			return;
		}

		RowList.visit(subClaimScroll, rows.size(), visible, top, BAR_PITCH, (index, y) -> {
			SubClaimSummary row = rows.get(index);
			if (tucked) {
				// tucked away: the tip of the bar is all a row shows, and its face and name stay hidden
				tip(subTabColour(openSubTab)).renderBlit(guiGraphics, x, y);
				return;
			}
			rowBlit(guiGraphics, x, y, index == hovered, subTabColour(openSubTab));
			renderFaceRow(guiGraphics, row.ownerUuid(), row.name(), x, y, ROW_WIDTH);
		});
	}

	// A list row with a face: the player's skin, then the name, centred inside the bar
	void renderFaceRow(GuiGraphics guiGraphics, @Nullable UUID player, String name, int x, int y, int width) {
		// centred on the resting row, so the 3px the row reaches into on hover moves the bar only
		String label = fit(name, width - FACE - 2 * ROW_GAP - 8);
		int content = FACE + ROW_GAP + this.font.width(label);
		int faceX = x + (width - content) / 2;
		int textY = y + (BAR_HEIGHT - this.font.lineHeight) / 2 + 1;

		renderFace(guiGraphics, player, faceX, y + (BAR_HEIGHT - FACE) / 2, FACE);
		guiGraphics.drawString(this.font, label, faceX + FACE + ROW_GAP, textY, LABEL_INK, true);
	}

	// A player's skin, or a blank black square when the client cannot fetch it
	static void renderFace(GuiGraphics guiGraphics, @Nullable UUID player, int x, int y, int size) {
		PlayerInfo info = player == null || Minecraft.getInstance().getConnection() == null
			? null
			: Minecraft.getInstance().getConnection().getPlayerInfo(player);
		ResourceLocation skin = info == null ? null : info.getSkin().texture();
		if (skin == null) {
			guiGraphics.fill(x, y, x + size, y + size, 0xFF000000);
			return;
		}
		guiGraphics.blit(skin, x, y, size, size, (float) FACE, (float) FACE, FACE, FACE, 64, 64);
	}

	// A dialog's one field: the page's paper recess, sized to the panel it sits in
	PaperField dialogField(String placeholderKey, int maxLength) {
		return new PaperField(this, placeholderKey, maxLength,
			() -> leftPos + (PAGE_WIDTH - DIALOG_WIDTH) / 2 + 4,
			() -> topPos + DIALOG_TOP + PROMPT_ROW_Y,
			DIALOG_WIDTH - 8);
	}

}
