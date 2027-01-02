package com.lightvsblight.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.lightvsblight.game.BuildingType;
import com.lightvsblight.game.Research;
import com.lightvsblight.game.Tech;
import com.lightvsblight.client.music.MusicDirector;
import com.lightvsblight.game.Side;
import com.lightvsblight.game.UnitType;
import com.lightvsblight.net.MatchView;
import com.lightvsblight.net.Net;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The commander view: the world stays visible behind it, and everything RTS (selection, orders, sidebar,
 * minimap) lives here. The screen never pauses the game.
 */
public class CommanderScreen extends Screen {
	private static final int SIDEBAR_W = 130;
	private static final int PANEL_H = 58;

	private static final int C_PANEL = 0xC8101418;
	private static final int C_PANEL_LIGHT = 0xE0202830;
	private static final int C_TEXT = 0xFFE8E8E8;
	private static final int C_DIM = 0xFF8A9098;
	private static final int C_GOOD = 0xFF5BD16A;
	private static final int C_BAD = 0xFFE0524A;
	private static final int C_WARN = 0xFFE8B84A;
	private static final int C_SELECT = 0xFF6CF0FF;
	private static final int C_CRYSTAL = 0xFFFFD23F;
	private static final int C_NEUTRAL = 0xFFC8B89A;

	/** Colour for something owned by side ordinal {@code side}: yours in your colour, enemy red, neutral sand. */
	private static int ownerColor(int side) {
		if (side == Side.NEUTRAL.ordinal()) return C_NEUTRAL;
		return ClientMatch.mine(side) ? Side.values()[side].color : C_BAD;
	}

	private static final String[] SITE_NAMES = {"Village", "Pillager Outpost", "Beast Den"};
	/** Tooltip for a site label under the mouse (sites aren't buttons: clicks go through to the ground). */
	private String siteTip;

	private enum Mode { NONE, PLACE, ATTACK_MOVE, SUPERWEAPON, WALL, STORM, HIRE, RAIN, BREACH }
	/** The mercenary band waiting for its target (Mode.HIRE). */
	private String hireBand = "";

	private record Btn(int x, int y, int w, int h, Runnable left, Runnable right, String tip) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	/** The options panel (O, or the gear at the top of the sidebar). */
	public static boolean optionsOpen;
	/** The options panel's game speed slider (bar as last drawn), and its value while being dragged. */
	private int speedBarX = -1, speedBarY, speedBarW;
	private boolean draggingSpeed;
	private float pendingSpeed = 1f;

	private final List<Btn> buttons = new ArrayList<>();
	private Mode mode = Mode.NONE;
	private boolean unitsTab;
	/** The build and train lists scroll when the screen is too low for them: the first row shown, for each tab. */
	private final int[] listFirst = new int[2];
	/** The list's scroll bar as last drawn (x -1 when everything fits), and how far it can go. */
	private int listBarX = -1, listBarY, listBarH, listMax, listTop;
	private boolean draggingList;
	private String lastReady = "";
	/** The panel's height: taller when its buttons need more rows (from the last frame). */
	private int panelH = PANEL_H, panelRows = 1;
	/** The options panel as last drawn. */
	private int optX, optY, optW, optH;
	private final boolean[] held = new boolean[4]; // up, down, left, right
	private boolean shift;
	private boolean ctrl;
	private double dragStartX = -1;
	private double dragStartY = -1;
	private double mouseX;
	private double mouseY;
	private long lastClickTime;
	private int lastClickedUnit = -1;
	private long leaveArmedAt;
	private String hoverTip = "";
	private CommanderCamera.Basis basis;
	/** Ground point under the mouse (null over the UI), refreshed every frame for the canopy hider. */
	private Vec3 cursorHit;

	public CommanderCamera.Basis basis() {
		return basis;
	}

	public Vec3 cursorHit() {
		return cursorHit;
	}

	/** Wall mode: the first corner, or null until it's clicked. */
	private Vec3 wallStart;
	/** Wall mode: building walls or gates. */
	private BuildingType wallType = BuildingType.WALL;

	public CommanderScreen() {
		super(Component.literal("Commander"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		// no blur, no dimming: the battlefield is the background
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(null);
	}

	// =================================================================== per-tick (called from the client tick)

	public void tickCamera() {
		double speed = 0.6 + CommanderCamera.height * 0.035;
		double right = 0, up = 0;
		if (held[0]) up += speed;
		if (held[1]) up -= speed;
		if (held[2]) right -= speed;
		if (held[3]) right += speed;
		// edge scrolling
		int edge = ClientShots.freezeEdgeScroll() ? -100 : 3;
		if (mouseX <= edge) right -= speed;
		if (mouseX >= this.width - edge - 1) right += speed;
		if (mouseY <= edge) up += speed;
		if (mouseY >= this.height - edge - 1) up -= speed;
		if (right != 0 || up != 0) CommanderCamera.pan(right, up);
	}

	// =================================================================== drawing

	/** Time spent drawing the commander view (screenshot runs log it with the frame rate). */
	public static long uiNanos;
	public static int uiFrames;

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		long t0 = System.nanoTime();
		try {
			extractView(g, mx, my, partialTick);
		} finally {
			uiNanos += System.nanoTime() - t0;
			uiFrames++;
		}
	}

	private void extractView(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		CommanderCamera.lastPartialTick = partialTick;
		if (ClientShots.ENABLED && ClientShots.hover != null && SpeedTest.spots.get(ClientShots.hover) != null) {
			mx = (int) SpeedTest.spots.get(ClientShots.hover)[0];
			my = (int) SpeedTest.spots.get(ClientShots.hover)[1];
		}
		if (SpeedTest.ON && SpeedTest.fakeY >= 0) {
			mx = SpeedTest.fakeX;
			my = SpeedTest.fakeY;
		}
		this.mouseX = mx;
		SpeedTest.frames++;
		if (SpeedTest.ON && SpeedTest.fakeX >= 0) mouseX = SpeedTest.fakeX;
		this.mouseY = my;
		buttons.clear();
		hoverTip = "";
		siteTip = null;
		Minecraft mc = Minecraft.getInstance();
		MatchView view = ClientMatch.view;
		if (mc.player == null) return;
		basis = CommanderCamera.basis(mc, this.width, this.height);
		cursorHit = overUi(mx, my) ? null : CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);

		if (view != null) {
			drawShroud(g, view);
			drawWorldOverlays(g, mc, view);
		}
		drawDragBox(g);
		drawPlacementGhost(g, mc, view);
		drawWallGhost(g, mc, view);
		if ((mode == Mode.STORM || mode == Mode.RAIN || mode == Mode.BREACH) && view != null && !overUi(mouseX, mouseY)) {
			Vec3 hit = CommanderCamera.pickGround(mc, basis, mouseX, mouseY, this.width, this.height);
			if (hit != null) circle(g, hit.x, hit.y + 0.2, hit.z, mode == Mode.RAIN ? Tech.RAIN_RADIUS : mode == Mode.BREACH ? 3 : Tech.STORM_RADIUS,
					mode == Mode.RAIN ? 0xC060A0FF : mode == Mode.BREACH ? 0xC0FF7030 : 0xC080C0FF);
		}
		drawAnnouncements(g);
		drawSong(g);
		if (view != null && view.paused) {
			int cx = (this.width - SIDEBAR_W) / 2;
			// who paused it, or who the match is waiting for (P does nothing then)
			List<String> note = new ArrayList<>();
			if (!view.pauseNote.isEmpty()) for (String part : view.pauseNote.split("\n")) note.addAll(wrap(part, Math.max(140, sidebarX() - 40)));
			int half = 70;
			for (String line : note) half = Math.max(half, font.width(line) / 2 + 8);
			g.fill(cx - half, 28, cx + half, 45 + note.size() * 10 + (view.waiting ? 1 : 10), 0xC0000000);
			g.pose().pushMatrix();
			g.pose().translate(cx, 32);
			g.pose().scale(1.5f);
			g.centeredText(font, "Paused", 0, 0, C_TEXT);
			g.pose().popMatrix();
			int ny = note.isEmpty() ? 43 : 45;
			for (String line : note) {
				g.centeredText(font, line, cx, ny + 1, C_WARN);
				ny += 10;
			}
			if (!view.waiting) g.centeredText(font, "P to resume", cx, ny, C_DIM);
		}
		if (view != null) {
			drawSidebar(g, view);
			drawInfoPanel(g, mc, view);
		} else {
			g.centeredText(font, "Waiting for the battlefield...", this.width / 2, 20, C_TEXT);
		}
		drawCursorHint(g);
		drawEnd(g);
		drawOptions(g);
		Btn over = null;
		for (Btn b : buttons) {
			if (!b.contains(mx, my)) continue;
			if (over == null) over = b; // the one a click would go to
			if (b.tip() != null && !b.tip().isEmpty()) hoverTip = b.tip();
		}
		if (over != null && over.left() != null) outline(g, over.x() - 1, over.y() - 1, over.w() + 2, over.h() + 2, C_SELECT);
		if (hoverTip.isEmpty() && siteTip != null && !overUi(mx, my)) hoverTip = siteTip;
		if (hoverTip.isEmpty() && view != null && mode == Mode.NONE && !overUi(mx, my)) {
			String tip = unitTip(mx, my);
			if (tip != null) hoverTip = tip;
		}
		if (!hoverTip.isEmpty()) drawTooltip(g, hoverTip, mx, my, over);
	}

	private double[] project(Vec3 p) {
		return CommanderCamera.project(basis, p, this.width, this.height);
	}

	private void drawWorldOverlays(GuiGraphicsExtractor g, Minecraft mc, MatchView view) {
		// fields
		for (MatchView.FieldEntry f : view.fields) {
			double[] s = project(new Vec3(f.x() + 0.5, f.y() + 3.5, f.z() + 0.5));
			if (s == null || s[0] > sidebarX() - 16) continue; // don't spill onto the sidebar
			if (f.dormant()) {
				g.centeredText(font, "dormant", (int) s[0], (int) s[1], C_DIM);
			} else {
				g.centeredText(font, f.ripe() + "/" + f.total(), (int) s[0], (int) s[1], C_CRYSTAL);
			}
		}
		drawSites(g, view);
		drawEclipses(g, view);
		// light zones: faint rings so you can see where the creep can't go
		for (MatchView.BuildingEntry b : view.buildings) {
			BuildingType bt = BuildingType.values()[b.type()];
			if (bt.lightRadius > 0 && b.status() == MatchView.BuildingEntry.STATUS_OK) {
				circle(g, b.centerX(), b.minY() + 1, b.centerZ(), bt.lightRadius, 0x55FFE08A);
			}
		}
		// buildings
		for (MatchView.BuildingEntry b : view.buildings) {
			double[] r = screenRect(b);
			if (r == null) continue;
			boolean mine = ClientMatch.mine(b.side());
			int color = mine ? Side.values()[b.side()].color : C_BAD;
			boolean selected = b.id() == ClientMatch.selectedBuilding;
			if (selected) brackets(g, r, C_SELECT);
			int cx = (int) ((r[0] + r[2]) / 2);
			int top = (int) r[1] - 6;
			float frac = b.hp() / (float) Math.max(1, b.maxHp());
			if (BuildingType.values()[b.type()].isWall()) {
				// a wall is many small segments: only flag the badly hurt ones, with a short bar on the block itself
				if (selected || frac < 0.5f) healthBar(g, cx - 5, (int) ((r[1] + r[3]) / 2), 10, frac, color);
			} else if (selected || b.hp() < b.maxHp() || b.status() != MatchView.BuildingEntry.STATUS_OK) {
				healthBar(g, cx - 16, top, 32, frac, color);
				if ((b.flags() & MatchView.BuildingEntry.FLAG_REPAIRING) != 0) g.text(font, "+", cx + 18, top - 3, C_GOOD);
			}
			if (b.status() == MatchView.BuildingEntry.STATUS_BUILDING) {
				g.centeredText(font, (int) (b.progress() * 100) + "%", cx, top - 10, C_WARN);
			} else if (b.status() == MatchView.BuildingEntry.STATUS_OFFLINE && mine && !BuildingType.values()[b.type()].isWall()) {
				g.centeredText(font, ClientMatch.side == Side.HEARTH ? "NO POWER" : ClientMatch.side == Side.NETHER ? "OFF THE NETHERRACK" : "STARVING", cx, top - 10, C_BAD);
			} else if (mine && b.queueSize() > 0) {
				g.fill(cx - 16, top - 4, cx - 16 + (int) (32 * b.queueProgress()), top - 2, C_GOOD);
			}
		}
		// units
		for (MatchView.UnitEntry u : view.units) {
			Entity e = mc.level == null ? null : mc.level.getEntity(u.entityId());
			if (e == null) continue;
			double[] head = project(e.getPosition(CommanderCamera.lastPartialTick).add(0, e.getBbHeight() + 0.4, 0));
			double[] feet = project(e.getPosition(CommanderCamera.lastPartialTick));
			if (head == null || feet == null) continue;
			boolean selected = ClientMatch.selectedUnits.contains(u.entityId());
			int color = ownerColor(u.side());
			double h = Math.max(6, feet[1] - head[1]);
			double w = Math.max(5, h * e.getBbWidth() / Math.max(0.5, e.getBbHeight() + 0.4));
			double[] rect = {head[0] - w / 2, head[1], head[0] + w / 2, feet[1]};
			if (selected) brackets(g, rect, C_SELECT);
			float hp = 1f;
			if (e instanceof net.minecraft.world.entity.LivingEntity le) hp = le.getHealth() / Math.max(1f, le.getMaxHealth());
			if (selected || hp < 0.999f) {
				healthBar(g, (int) head[0] - 7, (int) head[1] - 3, 14, hp, color);
			} else {
				g.fill((int) head[0] - 1, (int) head[1] - 2, (int) head[0] + 2, (int) head[1] + 1, color);
			}
		}
	}

	private double[] screenRect(MatchView.BuildingEntry b) {
		double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
		int visible = 0;
		for (int i = 0; i < 8; i++) {
			double x = (i & 1) == 0 ? b.minX() : b.maxX() + 1;
			double y = (i & 2) == 0 ? b.minY() + 1 : b.maxY() + 1;
			double z = (i & 4) == 0 ? b.minZ() : b.maxZ() + 1;
			double[] s = project(new Vec3(x, y, z));
			if (s == null) continue;
			visible++;
			minX = Math.min(minX, s[0]);
			minY = Math.min(minY, s[1]);
			maxX = Math.max(maxX, s[0]);
			maxY = Math.max(maxY, s[1]);
		}
		if (visible < 8) return null;
		if (maxX < 0 || minX > this.width || maxY < 0 || minY > this.height) return null;
		return new double[]{minX, minY, maxX, maxY};
	}

	private void brackets(GuiGraphicsExtractor g, double[] r, int color) {
		int x1 = (int) r[0] - 1, y1 = (int) r[1] - 1, x2 = (int) r[2] + 1, y2 = (int) r[3] + 1;
		int l = Math.max(2, Math.min(6, (x2 - x1) / 3));
		g.fill(x1, y1, x1 + l, y1 + 1, color);
		g.fill(x1, y1, x1 + 1, y1 + l, color);
		g.fill(x2 - l, y1, x2, y1 + 1, color);
		g.fill(x2 - 1, y1, x2, y1 + l, color);
		g.fill(x1, y2 - 1, x1 + l, y2, color);
		g.fill(x1, y2 - l, x1 + 1, y2, color);
		g.fill(x2 - l, y2 - 1, x2, y2, color);
		g.fill(x2 - 1, y2 - l, x2, y2, color);
	}

	private void healthBar(GuiGraphicsExtractor g, int x, int y, int w, float frac, int color) {
		frac = Math.max(0, Math.min(1, frac));
		g.fill(x - 1, y - 1, x + w + 1, y + 2, 0xC0000000);
		int c = frac > 0.5f ? C_GOOD : frac > 0.25f ? C_WARN : C_BAD;
		g.fill(x, y, x + (int) (w * frac), y + 1, c);
	}

	private void drawDragBox(GuiGraphicsExtractor g) {
		if (dragStartX < 0 || mode != Mode.NONE) return;
		if (Math.abs(mouseX - dragStartX) < 3 && Math.abs(mouseY - dragStartY) < 3) return;
		int x1 = (int) Math.min(dragStartX, mouseX), y1 = (int) Math.min(dragStartY, mouseY);
		int x2 = (int) Math.max(dragStartX, mouseX), y2 = (int) Math.max(dragStartY, mouseY);
		g.fill(x1, y1, x2, y2, 0x2266F0FF);
		g.fill(x1, y1, x2, y1 + 1, C_SELECT);
		g.fill(x1, y2 - 1, x2, y2, C_SELECT);
		g.fill(x1, y1, x1 + 1, y2, C_SELECT);
		g.fill(x2 - 1, y1, x2, y2, C_SELECT);
	}

	/** What the server said about the spot under the outline: which column, why not ("" = fine), and when we last asked. */
	private int checkedX = Integer.MIN_VALUE, checkedZ, askedX = Integer.MIN_VALUE, askedZ;
	private String checkedErr = "";
	private long askedAt;

	void placeable(int cx, int cz, String err) {
		checkedX = cx;
		checkedZ = cz;
		checkedErr = err;
	}

	/** The structure stands: nothing in hand any more. Until then a refused click leaves it ready to try again. */
	void placed() {
		if (mode == Mode.PLACE) mode = Mode.NONE;
		checkedX = Integer.MIN_VALUE;
	}

	/** A power whose spot was refused stays in hand too. */
	void again(String what) {
		if (mode != Mode.NONE) return;
		for (Mode m : Mode.values()) if (m.name().equals(what)) mode = m;
	}

	private void drawPlacementGhost(GuiGraphicsExtractor g, Minecraft mc, MatchView view) {
		if (mode != Mode.PLACE || view == null || overUi(mouseX, mouseY)) return;
		BuildingType type = BuildingType.byName(view.readyBuilding);
		if (type == null) {
			mode = Mode.NONE;
			return;
		}
		Vec3 hit = CommanderCamera.pickGround(mc, basis, mouseX, mouseY, this.width, this.height);
		if (hit == null) return;
		int cx = (int) Math.floor(hit.x), cz = (int) Math.floor(hit.z);
		int minX = cx - type.sizeX / 2, minZ = cz - type.sizeZ / 2;
		int maxX = minX + type.sizeX, maxZ = minZ + type.sizeZ;
		// ask the server about this spot: at once when the mouse moves on (ten times a second at most), twice a second while it rests
		long now = System.currentTimeMillis();
		if ((cx != askedX || cz != askedZ) ? now - askedAt >= 100 : now - askedAt >= 500) {
			askedAt = now;
			askedX = cx;
			askedZ = cz;
			send(new Net.ActionPayload("place_check", "", new int[0], hit.x, hit.y, hit.z, -1, -1));
		}
		boolean known = checkedX == cx && checkedZ == cz;
		// between answers: what we can see ourselves, and the last answer if it was for the next column or so
		boolean near = checkedX != Integer.MIN_VALUE && Math.abs(checkedX - cx) + Math.abs(checkedZ - cz) <= 3;
		boolean ok = known ? checkedErr.isEmpty() : clientValid(view, type, minX, minZ, maxX - 1, maxZ - 1) && (!near || checkedErr.isEmpty());
		if (!ok && (known || near) && !checkedErr.isEmpty()) hoverTip = checkedErr;
		int color = ok ? C_GOOD : C_BAD;
		double y = hit.y + 0.05;
		Vec3[] c = {new Vec3(minX, y, minZ), new Vec3(maxX, y, minZ), new Vec3(maxX, y, maxZ), new Vec3(minX, y, maxZ)};
		for (int i = 0; i < 4; i++) {
			double[] a = project(c[i]);
			double[] b = project(c[(i + 1) % 4]);
			if (a != null && b != null) line(g, a[0], a[1], b[0], b[1], color);
		}
		// and the roof outline so the size reads clearly
		for (int i = 0; i < 4; i++) {
			double[] a = project(c[i]);
			double[] b = project(c[i].add(0, 3, 0));
			if (a != null && b != null) line(g, a[0], a[1], b[0], b[1], color & 0x80FFFFFF);
		}
		if (ClientMatch.side == Side.HEARTH && type != BuildingType.TOWN_HALL) {
			// show the build radius around grid nodes
			for (MatchView.BuildingEntry b : view.buildings) {
				BuildingType bt = BuildingType.values()[b.type()];
				if (!ClientMatch.mine(b.side()) || (bt != BuildingType.TOWN_HALL && bt != BuildingType.PYLON)) continue;
				circle(g, b.centerX(), b.minY() + 1, b.centerZ(), 18, 0x60F2C14E);
			}
		}
	}

	private void drawWallGhost(GuiGraphicsExtractor g, Minecraft mc, MatchView view) {
		if (mode != Mode.WALL || view == null || overUi(mouseX, mouseY)) return;
		Vec3 hit = CommanderCamera.pickGround(mc, basis, mouseX, mouseY, this.width, this.height);
		if (hit == null) return;
		Vec3 from = wallStart != null ? wallStart : hit;
		double len = Math.max(Math.abs(Math.floor(hit.x) - Math.floor(from.x)), Math.abs(Math.floor(hit.z) - Math.floor(from.z))) + 1;
		int cost = (int) Math.min(48, len) * wallType.cost;
		double[] a = project(new Vec3(Math.floor(from.x) + 0.5, from.y + 0.1, Math.floor(from.z) + 0.5));
		double[] b = project(new Vec3(Math.floor(hit.x) + 0.5, hit.y + 0.1, Math.floor(hit.z) + 0.5));
		double[] at = project(new Vec3(Math.floor(from.x) + 0.5, from.y + 3, Math.floor(from.z) + 0.5));
		double[] bt = project(new Vec3(Math.floor(hit.x) + 0.5, hit.y + 3, Math.floor(hit.z) + 0.5));
		int color = view.shards >= cost ? 0xFFB8C0C8 : C_BAD;
		if (a != null && b != null) line(g, a[0], a[1], b[0], b[1], color);
		if (at != null && bt != null) line(g, at[0], at[1], bt[0], bt[1], color & 0x80FFFFFF);
		if (wallStart != null) g.text(font, "\u2726" + cost, (int) mouseX + 10, (int) mouseY + 20, view.shards >= cost ? C_CRYSTAL : C_BAD);
	}

	private boolean clientValid(MatchView view, BuildingType type, int minX, int minZ, int maxX, int maxZ) {
		if (minX < view.arenaMinX + 6 || minZ < view.arenaMinZ + 6 || maxX > view.arenaMinX + view.arenaSize - 6 || maxZ > view.arenaMinZ + view.arenaSize - 6) return false;
		for (MatchView.BuildingEntry b : view.buildings) {
			if (maxX + 1 >= b.minX() && minX - 1 <= b.maxX() && maxZ + 1 >= b.minZ() && minZ - 1 <= b.maxZ()) return false;
		}
		for (MatchView.FieldEntry f : view.fields) {
			if (f.x() >= minX - 7 && f.x() <= maxX + 7 && f.z() >= minZ - 7 && f.z() <= maxZ + 7 && type != BuildingType.TAP) return false;
		}
		if (ClientMatch.side == Side.HEARTH && type != BuildingType.TOWN_HALL && !type.isWall()) {
			double cx = (minX + maxX + 1) / 2.0, cz = (minZ + maxZ + 1) / 2.0;
			boolean near = false;
			for (MatchView.BuildingEntry b : view.buildings) {
				BuildingType bt = BuildingType.values()[b.type()];
				if (!ClientMatch.mine(b.side()) || (bt != BuildingType.TOWN_HALL && bt != BuildingType.PYLON)) continue;
				double dx = b.centerX() - cx, dz = b.centerZ() - cz;
				if (dx * dx + dz * dz <= 18 * 18) near = true;
			}
			return near;
		}
		return true;
	}

	private void circle(GuiGraphicsExtractor g, double x, double y, double z, double r, int color) {
		// skip rings whose centre is well off screen (they can't reach into view by more than their radius)
		double[] c = project(new Vec3(x, y, z));
		if (c == null) return;
		double[] edge = project(new Vec3(x + r, y, z));
		double reach = edge == null ? 400 : Math.hypot(edge[0] - c[0], edge[1] - c[1]) * 1.6 + 4;
		if (c[0] < -reach || c[0] > this.width + reach || c[1] < -reach || c[1] > this.height + reach) return;
		double[] prev = null;
		for (int i = 0; i <= 32; i++) {
			double a = i / 32.0 * Math.PI * 2;
			double[] s = project(new Vec3(x + Math.cos(a) * r, y, z + Math.sin(a) * r));
			if (s != null && prev != null) line(g, prev[0], prev[1], s[0], s[1], color);
			prev = s;
		}
	}

	/**
	 * A 1-pixel line, clipped to the screen, drawn as straight runs (one fill per run of pixels along a row or a
	 * column, not one per pixel). Every fill is an object the GUI has to sort and draw, so this matters: unclipped
	 * per-pixel rings once cost tens of thousands of fills a frame and caused multi-second stalls.
	 */
	private void line(GuiGraphicsExtractor g, double x1, double y1, double x2, double y2, int color) {
		// Liang-Barsky clip to the screen
		double dx = x2 - x1, dy = y2 - y1;
		double t0 = 0, t1 = 1;
		double[] p = {-dx, dx, -dy, dy};
		double[] q = {x1, this.width - 1 - x1, y1, this.height - 1 - y1};
		for (int i = 0; i < 4; i++) {
			if (p[i] == 0) {
				if (q[i] < 0) return;
				continue;
			}
			double t = q[i] / p[i];
			if (p[i] < 0) t0 = Math.max(t0, t);
			else t1 = Math.min(t1, t);
			if (t0 > t1) return;
		}
		double ax = x1 + dx * t0, ay = y1 + dy * t0, bx = x1 + dx * t1, by = y1 + dy * t1;
		double ldx = bx - ax, ldy = by - ay;
		int steps = (int) Math.max(1, Math.max(Math.abs(ldx), Math.abs(ldy)));
		boolean horizontal = Math.abs(ldx) >= Math.abs(ldy);
		int runX = (int) ax, runY = (int) ay, endX = runX, endY = runY;
		for (int i = 1; i <= steps; i++) {
			int x = (int) (ax + ldx * i / steps), y = (int) (ay + ldy * i / steps);
			boolean extends_ = horizontal ? y == runY : x == runX;
			if (extends_) {
				endX = x;
				endY = y;
				continue;
			}
			g.fill(Math.min(runX, endX), Math.min(runY, endY), Math.max(runX, endX) + 1, Math.max(runY, endY) + 1, color);
			runX = endX = x;
			runY = endY = y;
		}
		g.fill(Math.min(runX, endX), Math.min(runY, endY), Math.max(runX, endX) + 1, Math.max(runY, endY) + 1, color);
	}

	private void drawAnnouncements(GuiGraphicsExtractor g) {
		long now = System.currentTimeMillis();
		int y = 6;
		for (ClientMatch.Announcement a : new ArrayList<>(ClientMatch.announcements)) {
			long age = now - a.time();
			if (age > 7000) continue;
			int alpha = age > 5500 ? (int) (255 * (7000 - age) / 1500.0) : 255;
			int color = (Math.max(16, alpha) << 24) | 0xF4F0D8;
			// long messages wrap: they used to run on under the sidebar, and under the song's name while that is up
			boolean song = Settings.songNames && !MusicDirector.newSong().isEmpty() && y < 34;
			for (String line : wrap(a.text(), Math.max(120, sidebarX() - 18 - (song ? 120 : 0)))) {
				g.fill(4, y - 2, 10 + font.width(line), y + 10, (Math.max(8, alpha / 2) << 24));
				g.text(font, line, 7, y, color);
				y += 12;
			}
			y += 1;
		}
	}

	/** The name of the song that just came on, in the top right corner of the view: slides in, stays, fades. */
	private void drawSong(GuiGraphicsExtractor g) {
		String title = Settings.songNames ? MusicDirector.newSong() : "";
		if (title.isEmpty()) return;
		long age = MusicDirector.songAge(), left = MusicDirector.SONG_MS - age;
		int alpha = Math.max(16, left < 800 ? (int) (255 * left / 800) : 255);
		int w = Math.max(font.width(title), font.width("Now playing")) + 28;
		int x = this.width - SIDEBAR_W - 6 - w + (age < 250 ? (int) ((w + 6) * (250 - age) / 250) : 0), y = 6;
		int right = Math.min(x + w, this.width - SIDEBAR_W);
		g.fill(x, y, right, y + 26, (alpha * 0xE0 / 255 << 24) | 0x101418);
		g.fill(x, y, Math.min(x + 2, right), y + 26, (alpha << 24) | 0xE8B84A);
		g.text(font, "\u266A", x + 8, y + 9, (alpha << 24) | 0xE8B84A);
		g.text(font, "Now playing", x + 20, y + 4, (alpha << 24) | 0x9AA5B0);
		g.text(font, title, x + 20, y + 14, (alpha << 24) | 0xF4F0D8);
	}

	private void drawCursorHint(GuiGraphicsExtractor g) {
		String hint = switch (mode) {
			case PLACE -> "Left-click to place, right-click or Esc to cancel";
			case WALL -> wallType.displayName + (wallStart == null ? ": click where it starts" : ": click where it ends (Esc to stop)");
			case ATTACK_MOVE -> "Attack-move: left-click a destination (right-click the ground instead to just move)";
			case SUPERWEAPON -> "Choose a target for the superweapon";
			case STORM -> "Storm Call: click among your creepers";
			case RAIN -> "Rainstorm: click where the rain should fall";
			case BREACH -> "Portal Breach: click where the portal should open (somewhere you can see, " + Tech.BREACH_CLEAR + "+ blocks from enemy buildings)";
			case HIRE -> "Pick the band's target: an enemy building or position (Esc cancels)";
			default -> "";
		};
		if (!hint.isEmpty()) {
			g.text(font, hint, (int) mouseX + 10, (int) mouseY + 10, C_WARN);
		}
		String help = "WASD pan  Scroll zoom  Q/E rotate  LMB select/drag  RMB order  F attack-move  X stop  G deploy  V trees  Space home  Esc close";
		int w = font.width(help);
		int x = Math.max(4, (this.width - SIDEBAR_W - w) / 2);
		if (x + w < this.width - SIDEBAR_W) {
			int y = this.height - panelH - 12;
			g.fill(x - 3, y - 2, x + w + 3, y + 10, 0x70000000);
			g.text(font, help, x, y, 0xD0FFFFFF);
		}
	}

	private void drawEnd(GuiGraphicsExtractor g) {
		if (ClientMatch.endText.isEmpty()) return;
		int cx = (this.width - SIDEBAR_W) / 2;
		int cy = this.height / 2 - 20;
		g.fill(cx - 90, cy - 12, cx + 90, cy + 26, 0xD0000000);
		boolean won = ClientMatch.endText.equals("VICTORY");
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale(2.0f);
		g.centeredText(font, ClientMatch.endText, 0, -4, won ? C_GOOD : C_BAD);
		g.pose().popMatrix();
		g.centeredText(font, "Returning home shortly...", cx, cy + 14, C_DIM);
	}

	private void drawOptions(GuiGraphicsExtractor g) {
		if (!optionsOpen) return;
		boolean missing = Settings.music == Settings.Music.SOUNDTRACK && !MusicDirector.installed();
		int w = 230, h = 148 + (missing ? 22 : 0);
		speedBarX = -1;
		int cx = (this.width - SIDEBAR_W) / 2, x = cx - w / 2, y = Math.max(4, this.height / 2 - h / 2 - 20);
		optX = x;
		optY = y;
		optW = w;
		optH = h;
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF3A4450);
		g.fill(x, y, x + w, y + h, 0xF0101418);
		g.centeredText(font, "Options", cx, y + 6, C_TEXT);
		int ry = y + 22;
		optionRow(g, x + 8, ry, w - 16, "Music", Settings.music.label,
				() -> { Settings.music = Settings.music.next(1); Settings.save(); },
				() -> { Settings.music = Settings.music.next(-1); Settings.save(); },
				"What plays during a match. Left-click for the next choice, right-click for the previous one.");
		ry += 16;
		if (missing) {
			g.text(font, "The soundtrack download isn't installed,", x + 10, ry, C_WARN);
			g.text(font, "so Minecraft's music plays instead.", x + 10, ry + 10, C_WARN);
			ry += 22;
		}
		optionRow(g, x + 8, ry, w - 16, "Battle music", Settings.battleMusic ? "On" : "Off",
				() -> { Settings.battleMusic = !Settings.battleMusic; Settings.save(); }, null,
				"Layered tracks bring in their battle layer when fighting breaks out near your units.");
		ry += 16;
		optionRow(g, x + 8, ry, w - 16, "Music cues", Settings.stingers ? "On" : "Off",
				() -> { Settings.stingers = !Settings.stingers; Settings.save(); }, null,
				"Short music cues: match start, victory and defeat, nightfall and daybreak, superweapons, base under attack.");
		ry += 16;
		optionRow(g, x + 8, ry, w - 16, "Song names", Settings.songNames ? "On" : "Off",
				() -> { Settings.songNames = !Settings.songNames; Settings.save(); }, null,
				"Shows the name of each new song for a few seconds.");
		ry += 16;
		MatchView v = ClientMatch.view;
		int sx = x + 8, sw = w - 16;
		// the bar's place first: reading the mouse against last frame's cleared -1 made every drag come out as 2x
		speedBarX = sx + 88;
		speedBarW = sw - 88 - 52;
		if (draggingSpeed) pendingSpeed = speedAt(mouseX);
		float sp = draggingSpeed ? pendingSpeed : currentSpeed();
		boolean sHover = mouseX >= sx && mouseX < sx + sw && mouseY >= ry && mouseY < ry + 13;
		g.fill(sx, ry, sx + sw, ry + 13, sHover || draggingSpeed ? C_PANEL_LIGHT : 0xFF1A2026);
		g.text(font, "Game speed", sx + 4, ry + 3, C_DIM);
		String sv = SkirmishScreen.speedLabel(sp);
		g.text(font, sv, sx + sw - 4 - font.width(sv), ry + 3, C_TEXT);
		// slower and faster buttons at either end of the slider
		for (int dir = -1; dir <= 1; dir += 2) {
			int bx = dir < 0 ? speedBarX - 19 : speedBarX + speedBarW + 7;
			boolean on = mouseX >= bx && mouseX < bx + 12 && mouseY >= ry && mouseY < ry + 13;
			g.fill(bx, ry + 1, bx + 12, ry + 12, on ? 0xFF3A4450 : 0xFF2A323A);
			g.centeredText(font, dir < 0 ? "-" : "+", bx + 6, ry + 3, C_TEXT);
			int step = dir;
			buttons.add(new Btn(bx, ry, 12, 13, () -> stepSpeed(step), null, dir < 0 ? "Slower (- key)" : "Faster (= key)"));
		}
		speedBarY = ry + 6;
		SkirmishScreen.drawBar(g, speedBarX, speedBarY, speedBarW, sp);
		// the tip only over the label: over the bar it would cover what you are dragging
		buttons.add(new Btn(sx, ry, 66, 13, null, null, "How fast the whole match runs, from half speed to double. Drag the slider, use its - and + buttons, or press - and = at any time."));
		ry += 16;
		optionRow(g, x + 8, ry, w - 16, "Pause (P)", v != null && v.paused ? "Paused" : "Running",
				() -> send(Net.ActionPayload.simple("pause", "")), null, "Stops the whole match until you resume. Orders you give meanwhile wait.");
		ry += 22;
		int bw = 60, doneX = cx - bw / 2;
		boolean hover = mouseX >= doneX && mouseX < doneX + bw && mouseY >= ry && mouseY < ry + 14;
		g.fill(doneX, ry, doneX + bw, ry + 14, hover ? C_PANEL_LIGHT : 0xFF1A2026);
		g.centeredText(font, "Done", cx, ry + 3, C_TEXT);
		buttons.add(new Btn(doneX, ry, bw, 14, () -> optionsOpen = false, null, ""));
	}

	/** The speed last asked for, and when: shown until the match confirms it. */
	private float askedSpeed = -1;
	private long askedSpeedAt;

	private float currentSpeed() {
		MatchView v = ClientMatch.view;
		float now = v == null ? 1f : v.speed;
		return askedSpeed > 0 && System.currentTimeMillis() - askedSpeedAt < 1500 ? askedSpeed : now;
	}

	private void askSpeed(float s) {
		askedSpeed = s;
		askedSpeedAt = System.currentTimeMillis();
		send(Net.ActionPayload.simple("speed", String.valueOf(s)));
	}

	/** One quarter step slower or faster. */
	private void stepSpeed(int dir) {
		float s = com.lightvsblight.game.MatchSettings.snapSpeed(currentSpeed() + dir * 0.25f);
		askSpeed(s);
		ClientMatch.announce("Game speed " + SkirmishScreen.speedLabel(s));
	}

	/** Where the slider's knob sits for a speed, or null while the panel isn't drawn (SpeedTest). */
	double[] speedKnob(float speed) {
		if (!optionsOpen || speedBarX < 0) return null;
		double t = (speed - com.lightvsblight.game.MatchSettings.SPEED_MIN) / (com.lightvsblight.game.MatchSettings.SPEED_MAX - com.lightvsblight.game.MatchSettings.SPEED_MIN);
		return new double[]{speedBarX + t * speedBarW, speedBarY + 0.5};
	}

	/** The speed shown while the slider is dragged (SpeedTest). */
	float shownSpeed() {
		return pendingSpeed;
	}

	private float speedAt(double mx) {
		double t = (mx - speedBarX) / (double) Math.max(1, speedBarW);
		return com.lightvsblight.game.MatchSettings.snapSpeed(com.lightvsblight.game.MatchSettings.SPEED_MIN
				+ t * (com.lightvsblight.game.MatchSettings.SPEED_MAX - com.lightvsblight.game.MatchSettings.SPEED_MIN));
	}

	private void optionRow(GuiGraphicsExtractor g, int x, int y, int w, String label, String value, Runnable left, Runnable right, String tip) {
		boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 13;
		g.fill(x, y, x + w, y + 13, hover ? C_PANEL_LIGHT : 0xFF1A2026);
		g.text(font, label, x + 4, y + 3, C_DIM);
		g.text(font, value, x + w - 4 - font.width(value), y + 3, C_TEXT);
		buttons.add(new Btn(x, y, w, 13, left, right, tip));
	}

	private static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + 1, color);
		g.fill(x, y + h - 1, x + w, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/**
	 * Explains what's under the mouse without covering it, or the buttons around it (Zac, v0.31): beside the sidebar,
	 * above the selection panel, next to the options panel; for things in the world, above or below the mouse.
	 */
	private void drawTooltip(GuiGraphicsExtractor g, String text, int mx, int my, Btn over) {
		int left = sidebarX();
		boolean options = over != null && optionsOpen && over.x() >= optX && over.x() < optX + optW && over.y() >= optY && over.y() < optY + optH;
		boolean beside = options && left - (optX + optW) >= 110;
		List<String> lines = wrap(text, beside ? Math.min(180, left - (optX + optW) - 14) : Math.min(180, left - 12));
		int w = 0, h = lines.size() * 10 + 1;
		for (String l : lines) w = Math.max(w, font.width(l));
		int x, y;
		if (over != null && over.x() >= left) {
			x = left - w - 8;
			y = over.y() + 1;
		} else if (options) {
			x = beside ? optX + optW + 7 : over.x();
			// no room beside it: under the row, or over it when that would run off the screen
			y = beside ? over.y() + 2 : over.y() + over.h() + 5 + h <= this.height ? over.y() + over.h() + 5 : over.y() - h - 3;
		} else if (over != null) {
			x = over.x() + 2;
			y = this.height - panelH - h - 4;
		} else {
			x = mx + 8;
			y = my - h - 10;
			if (y < 4) y = my + 18;
		}
		x = Math.max(4, Math.min(x, left - w - 5));
		y = Math.max(4, Math.min(y, this.height - h - 2));
		g.fill(x - 4, y - 4, x + w + 4, y + h + 2, 0xFF3A4450);
		g.fill(x - 3, y - 3, x + w + 3, y + h + 1, 0xF8101010);
		for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x, y + i * 10, C_TEXT);
	}


	private List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		for (String para : text.split("\n")) {
			StringBuilder line = new StringBuilder();
			for (String word : para.split(" ")) {
				if (line.length() > 0 && font.width(line + " " + word) > width) {
					out.add(line.toString());
					line = new StringBuilder();
				}
				if (line.length() > 0) line.append(' ');
				line.append(word);
			}
			if (line.length() > 0) out.add(line.toString());
		}
		return out;
	}

	// ------------------------------------------------------------------- sidebar

	private int sidebarX() {
		return this.width - SIDEBAR_W;
	}

	private void drawSidebar(GuiGraphicsExtractor g, MatchView view) {
		int x = sidebarX();
		g.fill(x, 0, this.width, this.height, C_PANEL);
		int y = 4;
		Side side = ClientMatch.side;
		g.text(font, side.displayName, x + 4, y, side.color);
		int gx = x + 8 + font.width(side.displayName);
		boolean gearHover = mouseX >= gx - 2 && mouseX < gx + 10 && mouseY >= y - 2 && mouseY < y + 9;
		g.text(font, "⚙", gx, y, gearHover || optionsOpen ? C_SELECT : C_DIM);
		buttons.add(new Btn(gx - 2, y - 2, 12, 11, () -> optionsOpen = !optionsOpen, null, "Options (O)"));
		if (view.speed != 1f) g.text(font, SkirmishScreen.speedLabel(view.speed), gx + 12, y, C_WARN);
		String clock = (view.night ? "Night " : "Day ") + view.timeSeconds / 60 + ":" + String.format("%02d", view.timeSeconds % 60);
		g.text(font, clock, this.width - 4 - font.width(clock), y, view.night ? 0xFF8FA8FF : 0xFFFFE08A);
		y += 11;
		g.text(font, "✦ " + view.shards, x + 4, y, C_CRYSTAL);
		String pop = "Pop " + view.popUsed + "/" + view.popCap;
		g.text(font, pop, this.width - 4 - font.width(pop), y, C_DIM);
		y += 11;
		if (side == Side.HEARTH) {
			boolean low = view.powerUsed > view.powerMade;
			String p = "Power " + view.powerUsed + "/" + view.powerMade;
			g.text(font, p, x + 4, y, low ? C_BAD : C_GOOD);
			int bw = SIDEBAR_W - 12 - font.width(p);
			int bx = x + 8 + font.width(p);
			g.fill(bx, y + 2, bx + bw, y + 6, 0xFF303030);
			float frac = view.powerMade == 0 ? 1 : Math.min(1f, view.powerUsed / (float) view.powerMade);
			g.fill(bx, y + 2, bx + (int) (bw * frac), y + 6, low ? C_BAD : C_GOOD);
		} else if (side == Side.NETHER) {
			g.text(font, "Netherrack " + view.groundCells + " blocks", x + 4, y, 0xFFE8603A);
		} else {
			g.text(font, "Creep +" + view.powerMade + "/min", x + 4, y, C_CRYSTAL);
		}
		y += 11;
		if (view.harvesterRoom > 0) {
			// always in sight: they die out of view, and you'd only notice when the money stopped
			boolean golems = side == Side.HEARTH;
			String n = (golems ? "Copper Golems " : "Ember Gluttons ") + view.harvesters + "/" + view.harvesterRoom;
			g.text(font, n, x + 4, y, view.harvesters * 2 < view.harvesterRoom ? C_BAD : view.harvesters < view.harvesterRoom ? C_WARN : C_GOOD);
			buttons.add(new Btn(x + 4, y - 1, font.width(n), 10, () -> {}, null,
					"Harvesters working or in training, and how many you have room for. Each " + (golems ? "Depot" : "Bastion Vault") + " has room for "
							+ com.lightvsblight.game.Faction.roomEach(side) + ". Train more in the Units tab."));
			y += 11;
		}
		{
			String lv = Tech.name(side, view.level);
			if (view.levelProgress >= 0) lv += " > " + Tech.name(side, view.level + 1) + " " + (int) (view.levelProgress * 100) + "%";
			g.text(font, lv, x + 4, y, view.levelProgress >= 0 ? C_WARN : C_TEXT);
			buttons.add(new Btn(x + 4, y - 1, font.width(lv), 10, () -> {}, null,
					Tech.name(side, view.level) + ": " + Tech.bonusText(side, view.level) + " Upgrade at your " + Tech.yard(side).displayName + "."));
			if (side == Side.BLIGHT && view.stormSeconds >= 0) {
				String st = view.stormSeconds == 0 ? (font.width(lv + "  Storm READY") > SIDEBAR_W - 8 ? "Storm" : "Storm READY") : "Storm " + view.stormSeconds / 60 + ":" + String.format("%02d", view.stormSeconds % 60);
				g.text(font, st, this.width - 4 - font.width(st), y, view.stormSeconds == 0 ? C_WARN : C_DIM);
			}
			if (side == Side.HEARTH && view.rainSeconds >= 0) {
				String st = view.rainSeconds == 0 ? (font.width(lv + "  Rain READY") > SIDEBAR_W - 8 ? "Rain" : "Rain READY") : "Rain " + view.rainSeconds / 60 + ":" + String.format("%02d", view.rainSeconds % 60);
				g.text(font, st, this.width - 4 - font.width(st), y, view.rainSeconds == 0 ? C_WARN : C_DIM);
			}
			if (side == Side.NETHER && view.breachSeconds >= 0) {
				String st = view.breachSeconds == 0 ? (font.width(lv + "  Breach READY") > SIDEBAR_W - 8 ? "Breach" : "Breach READY") : "Breach " + view.breachSeconds / 60 + ":" + String.format("%02d", view.breachSeconds % 60);
				g.text(font, st, this.width - 4 - font.width(st), y, view.breachSeconds == 0 ? C_WARN : C_DIM);
			}
			y += 11;
		}
		if (view.superCharge >= 0) {
			String sw = view.superCharge >= 100 ? "Superweapon READY" : "Superweapon " + view.superCharge + "%";
			g.text(font, sw, x + 4, y, view.superCharge >= 100 ? C_WARN : C_DIM);
			y += 11;
		}

		// minimap: as big as fits once the build buttons have their room
		int buttonCount = 0;
		for (BuildingType t : BuildingType.values()) if (!unitsTab && t.side == side && t.buildable) buttonCount++;
		for (UnitType t : UnitType.values()) if (unitsTab && t.side == side && t.trainable()) buttonCount++;
		int buttonRows = (buttonCount + 1) / 2;
		int needed = 15 + buttonRows * 20 + (unitsTab && view.mercs ? 12 + 3 * 16 : 0) + 18;
		// never smaller than this: on a low screen the list scrolls instead
		int mapSize = Math.max(64, Math.min(SIDEBAR_W - 8, this.height - y - 6 - needed));
		int mx = x + 4, my = y + 2;
		drawMinimap(g, view, mx, my, mapSize);
		y = my + mapSize + 4;

		// tabs
		int tw = (SIDEBAR_W - 10) / 2;
		tab(g, x + 4, y, tw, "Structures", !unitsTab, () -> unitsTab = false);
		tab(g, x + 6 + tw, y, tw, "Units", unitsTab, () -> unitsTab = true);
		y += 15;

		drawList(g, view, side, x, y, this.height - 17);

		// leave
		int ly = this.height - 14;
		boolean armed = System.currentTimeMillis() - leaveArmedAt < 3000;
		g.fill(x + 4, ly, this.width - 4, ly + 11, armed ? 0xFF802020 : C_PANEL_LIGHT);
		g.centeredText(font, armed ? "Click again to surrender" : "Leave match", x + SIDEBAR_W / 2, ly + 2, armed ? C_TEXT : C_DIM);
		buttons.add(new Btn(x + 4, ly, SIDEBAR_W - 8, 11, () -> {
			if (System.currentTimeMillis() - leaveArmedAt < 3000) {
				send(Net.ActionPayload.simple("leave", ""));
			} else {
				leaveArmedAt = System.currentTimeMillis();
			}
		}, null, view.enemyName.isEmpty() ? "Ends the match and sends you home." : "Gives up: " + view.enemyName + " wins."));
	}

	/** One row of the build or train list. */
	private record ListRow(int h, java.util.function.IntConsumer draw) {}

	/** The build or train buttons, two to a row, between top and bottom; when they don't all fit they scroll a row at a time. */
	private void drawList(GuiGraphicsExtractor g, MatchView view, Side side, int x, int top, int bottom) {
		List<BuildingType> builds = new ArrayList<>();
		List<UnitType> trains = new ArrayList<>();
		if (unitsTab) {
			for (UnitType t : UnitType.values()) if (t.side == side && t.trainable()) trains.add(t);
		} else {
			for (BuildingType t : BuildingType.values()) if (t.side == side && t.buildable) builds.add(t);
		}
		int count = unitsTab ? trains.size() : builds.size(), bh = 18;
		int total = (count + 1) / 2 * (bh + 2) + (unitsTab && view.mercs ? 12 + 3 * 16 : 0);
		boolean scrolls = total > bottom - top;
		int inner = SIDEBAR_W - 8 - (scrolls ? 7 : 0), bw = (inner - 2) / 2;

		List<ListRow> rows = new ArrayList<>();
		for (int i = 0; i < count; i += 2) {
			int first = i;
			rows.add(new ListRow(bh + 2, y -> {
				for (int c = 0; c < 2 && first + c < count; c++) {
					int bx = x + 4 + c * (bw + 2);
					if (unitsTab) unitButton(g, view, trains.get(first + c), bx, y, bw, bh);
					else buildingButton(g, view, builds.get(first + c), bx, y, bw, bh);
				}
			}));
		}
		if (unitsTab && view.mercs) {
			rows.add(new ListRow(12, y -> g.text(font, "Mercenaries (3 min)", x + 4, y + 2, C_NEUTRAL)));
			for (String band : new String[]{"PILLAGERS", "VINDICATORS", "RAVAGER"}) {
				rows.add(new ListRow(16, y -> mercButton(g, view, band, x + 4, y, inner, 14)));
			}
		}

		// how far down it can go: the last rows fill the space
		int max = rows.size(), room = bottom - top;
		while (max > 0 && room >= rows.get(max - 1).h()) room -= rows.get(--max).h();
		int tab = unitsTab ? 1 : 0;
		listMax = scrolls ? max : 0;
		listTop = top;
		if (scrolls && draggingList) {
			double at = (mouseY - listBarY) / Math.max(1, listBarH);
			listFirst[tab] = (int) Math.round(at * (listMax + 1) - 0.5);
		}
		// a structure that is ready to place comes into view by itself
		if (!view.readyBuilding.equals(lastReady)) {
			lastReady = view.readyBuilding;
			for (int i = 0; i < builds.size(); i++) {
				if (!builds.get(i).name().equals(lastReady)) continue;
				int shown = Math.max(1, (bottom - top) / (bh + 2)), r = i / 2;
				if (r < listFirst[tab]) listFirst[tab] = r;
				else if (r >= listFirst[tab] + shown) listFirst[tab] = r - shown + 1;
			}
		}
		listFirst[tab] = Math.max(0, Math.min(listMax, listFirst[tab]));

		int y = top;
		for (int i = listFirst[tab]; i < rows.size(); i++) {
			ListRow row = rows.get(i);
			if (y + row.h() > bottom + 2) break;
			row.draw().accept(y);
			y += row.h();
		}
		if (!scrolls) {
			listBarX = -1;
			draggingList = false;
			return;
		}
		listBarX = this.width - 9;
		listBarY = top;
		listBarH = bottom - top - 2;
		int th = Math.max(12, listBarH * (bottom - top) / total);
		int ty = listBarY + (listMax == 0 ? 0 : (listBarH - th) * listFirst[tab] / listMax);
		boolean hot = draggingList || mouseX >= listBarX - 1 && mouseY >= listBarY && mouseY < listBarY + listBarH;
		g.fill(listBarX, listBarY, listBarX + 5, listBarY + listBarH, 0xFF181A1C);
		g.fill(listBarX, ty, listBarX + 5, ty + th, hot ? 0xFF8A9CB0 : 0xFF56636F);
	}

	private void tab(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, Runnable click) {
		g.fill(x, y, x + w, y + 12, on ? 0xFF3A4450 : C_PANEL_LIGHT);
		g.centeredText(font, label, x + w / 2, y + 2, on ? C_TEXT : C_DIM);
		buttons.add(new Btn(x, y, w, 12, click, null, ""));
	}

	private String fit(String s, int w) {
		if (font.width(s) <= w) return s;
		while (s.length() > 1 && font.width(s + ".") > w) s = s.substring(0, s.length() - 1);
		return s + ".";
	}

	private void buildingButton(GuiGraphicsExtractor g, MatchView view, BuildingType t, int x, int y, int w, int h) {
		if (ClientShots.ENABLED) SpeedTest.spots.put(t.name(), new double[]{x + w / 2.0, y + h / 2.0});
		boolean available = view.availableBuildings.contains(t.name());
		boolean inProgress = t.name().equals(view.buildingInProgress);
		boolean ready = t.name().equals(view.readyBuilding);
		int bg = ready ? 0xFF3C5A2A : available ? C_PANEL_LIGHT : 0xFF181A1C;
		g.fill(x, y, x + w, y + h, bg);
		if (inProgress) g.fill(x, y + h - 3, x + (int) (w * view.buildingProgress), y + h, C_GOOD);
		g.text(font, fit(t.displayName, w - 4), x + 2, y + 1, available ? C_TEXT : C_DIM);
		String sub = ready ? "READY" : inProgress ? (int) (view.buildingProgress * 100) + "%" : "✦" + t.cost;
		g.text(font, sub, x + 2, y + 9, ready ? C_WARN : available ? C_CRYSTAL : C_DIM);
		StringBuilder tip = new StringBuilder(t.displayName + " (✦" + t.cost + "). " + t.description);
		if (t.power != 0) tip.append(t.power > 0 ? " Power +" + t.power + "." : " Uses " + (-t.power) + " power.");
		if (!available) {
			tip.append(" Requires: ");
			BuildingType[] pre = t.prereqs();
			boolean first = true;
			if (Tech.level(t) > view.level) {
				tip.append(Tech.name(t.side, Tech.level(t))).append(" level");
				first = false;
			}
			for (BuildingType p : pre) {
				tip.append(first ? "" : ", ").append(p.displayName);
				first = false;
			}
			tip.append('.');
		}
		tip.append(" Right-click cancels.");
		if (t.isWall()) {
			tip.setLength(0);
			tip.append(t.displayName).append(" (\u2726").append(t.cost).append(" per block). ").append(t.description);
		}
		buttons.add(new Btn(x, y, w, h, () -> {
			if (t.isWall()) {
				if (available) {
					mode = Mode.WALL;
					wallType = t;
					wallStart = null;
				}
			} else if (ready) {
				mode = Mode.PLACE;
			} else if (available && view.buildingInProgress.isEmpty() && view.readyBuilding.isEmpty()) {
				send(Net.ActionPayload.simple("queue_building", t.name()));
			}
		}, () -> {
			if (ready || inProgress) {
				send(Net.ActionPayload.simple("cancel_building", t.name()));
				if (mode == Mode.PLACE) mode = Mode.NONE;
			}
		}, tip.toString()));
	}

	private void unitButton(GuiGraphicsExtractor g, MatchView view, UnitType t, int x, int y, int w, int h) {
		boolean available = view.availableUnits.contains(t.name());
		MatchView.QueueEntry q = null;
		for (MatchView.QueueEntry e : view.unitQueues) if (e.unitType().equals(t.name())) q = e;
		g.fill(x, y, x + w, y + h, available ? C_PANEL_LIGHT : 0xFF181A1C);
		if (q != null) g.fill(x, y + h - 3, x + (int) (w * q.progress()), y + h, C_GOOD);
		g.text(font, fit(t.displayName, w - 14), x + 2, y + 1, available ? C_TEXT : C_DIM);
		if (q != null) {
			String n = "x" + q.count();
			g.text(font, n, x + w - 2 - font.width(n), y + 1, C_WARN);
		}
		g.text(font, "✦" + t.cost, x + 2, y + 9, available ? C_CRYSTAL : C_DIM);
		boolean housed = t.role == UnitType.Role.HARVESTER && view.harvesterRoom > 0;
		if (housed) {
			String n = view.harvesters + "/" + view.harvesterRoom;
			g.text(font, n, x + w - 2 - font.width(n), y + 9, view.harvesters >= view.harvesterRoom ? C_WARN : C_DIM);
		}
		String tip = t.displayName + " (✦" + t.cost + ", " + t.pop + " pop). " + t.description
				+ (available ? "" : " Requires: " + (Tech.level(t) > view.level ? Tech.name(t.side, Tech.level(t)) + " level, " : "") + t.producer.displayName
				+ (com.lightvsblight.game.Research.needed(t) != null ? ", " + com.lightvsblight.game.Research.needed(t).displayName + " upgrade" : "") + ".")
				+ (housed ? " Each " + (t.side == Side.HEARTH ? "Depot" : "Bastion Vault") + " has room for " + com.lightvsblight.game.Faction.roomEach(t.side) + "." : "")
				+ " Shift-click queues 5. Right-click cancels one.";
		buttons.add(new Btn(x, y, w, h, () -> {
			if (available) send(new Net.ActionPayload("queue_unit", t.name(), new int[0], 0, 0, 0, shift ? 5 : 1, -1));
		}, () -> send(Net.ActionPayload.simple("cancel_unit", t.name())), tip));
	}

	private void mercButton(GuiGraphicsExtractor g, MatchView view, String band, int x, int y, int w, int h) {
		com.lightvsblight.game.Sites.Band b = com.lightvsblight.game.Sites.Band.valueOf(band);
		int cost = b.cost, wait = b.ordinal() < view.mercWait.length ? view.mercWait[b.ordinal()] : 0;
		String label = b.count > 1 ? b.count + " " + b.label : b.label;
		String tip = switch (b) {
			case PILLAGERS -> "Three crossbow raiders.";
			case VINDICATORS -> "Two axe raiders who hit hard up close.";
			case RAVAGER -> "The raiders' war beast: huge and tough.";
		} + " Hired for 3 minutes, then they go home. The next band like this can be hired " + b.waitText() + " after.";
		boolean afford = view.shards >= cost && wait <= 0;
		boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
		g.fill(x, y, x + w, y + h, hover && afford ? 0xFF3A3428 : afford ? 0xE0282418 : 0xFF181A1C);
		g.text(font, label, x + 3, y + 3, afford ? C_TEXT : C_DIM);
		String c = wait > 0 ? wait / 60 + ":" + String.format("%02d", wait % 60) : "\u2726" + cost;
		g.text(font, c, x + w - 3 - font.width(c), y + 3, wait > 0 ? C_WARN : afford ? C_CRYSTAL : C_DIM);
		buttons.add(new Btn(x, y, w, h, () -> {
			if (afford) {
				hireBand = band;
				mode = Mode.HIRE;
			}
		}, null, tip + " Click, then pick their target on the map: they march from the outpost and attack it."));
	}

	/** Villages, outposts and dens: a name in the owner's colour, the ground they're held from, and the capture bar. */
	private void drawSites(GuiGraphicsExtractor g, MatchView view) {
		for (MatchView.SiteEntry s : view.sites) {
			int ringColor = s.owner() < 0 ? 0x40FFFFFF : (ownerColor(s.owner()) & 0x00FFFFFF) | 0x60000000;
			circle(g, s.x() + 0.5, s.y() + 1, s.z() + 0.5, s.radius(), ringColor);
			double[] p = project(new Vec3(s.x() + 0.5, s.y() + (s.kind() == 1 ? 13.5 : s.kind() == 2 ? 8 : 4.5), s.z() + (s.kind() == 2 ? -4.5 : 0.5)));
			if (p == null || p[0] > sidebarX() - 30) continue;
			int px = (int) p[0], py = (int) p[1];
			String name = SITE_NAMES[s.kind()];
			String status;
			int color;
			if (s.owner() >= 0) {
				color = ownerColor(s.owner());
				status = ClientMatch.mine(s.owner()) ? "yours" : "enemy";
				if (s.kind() == 0 && s.owner() == Side.BLIGHT.ordinal()) status = ClientMatch.mine(s.owner()) ? "infected" : ClientMatch.side == Side.HEARTH ? "infected (needs a Cleric)" : "enemy";
				if (s.kind() != 1 && ClientMatch.mine(s.owner())) {
					var kind = com.lightvsblight.game.Sites.Kind.values()[s.kind()];
					status += s.guards() == 0 ? " (" + com.lightvsblight.game.Sites.giftMax(kind, ClientMatch.side) + " waiting there, no room for more)"
							: ", next " + com.lightvsblight.game.Sites.gift(kind, ClientMatch.side).displayName + " in " + s.guards() + "s";
				}
			} else if (s.kind() == 1) {
				boolean ruined = (s.flags() & MatchView.SiteEntry.RUINED) != 0;
				boolean war = (s.flags() & MatchView.SiteEntry.HOSTILE) != 0;
				boolean talked = (s.flags() & MatchView.SiteEntry.TALKED) != 0;
				if (ruined) {
					color = C_DIM;
					status = "ruined";
				} else if (war) {
					color = 0xFFE07050;
					status = "at war, " + s.guards() + " fighters";
				} else if (talked) {
					color = C_NEUTRAL;
					status = "mercenaries for hire";
				} else {
					color = 0xFFE0E0E0;
					status = ClientMatch.side == Side.BLIGHT ? "neutral (hold it to consume)" : "neutral (walk up to talk)";
				}
			} else {
				color = 0xFFE0E0E0;
				status = "unclaimed";
			}
			String text = name + ": " + status;
			int w = font.width(text);
			g.fill(px - w / 2 - 2, py - 2, px + w / 2 + 2, py + 9, 0x90000000);
			g.centeredText(font, text, px, py, color);
			if (s.capturing() >= 0 && s.progress() > 0) {
				int bw = 44;
				g.fill(px - bw / 2 - 1, py + 10, px + bw / 2 + 1, py + 14, 0xC0000000);
				g.fill(px - bw / 2, py + 11, px - bw / 2 + (int) (bw * s.progress()), py + 13, ownerColor(s.capturing()));
			}
			if (s.contested()) g.centeredText(font, "contested", px, py + 16, C_WARN);
			if (Math.abs(mouseX - px) <= w / 2 + 2 && mouseY >= py - 2 && mouseY <= py + 14) siteTip = siteTip(s);
		}
	}

	/** Eclipse circles: a dark ring and a countdown, so the Hearth can see where to pull its units out of. */
	private void drawEclipses(GuiGraphicsExtractor g, MatchView view) {
		for (MatchView.DarkZoneEntry d : view.darkZones) {
			double y = CommanderCamera.groundLevel() + 1;
			circle(g, d.x(), y, d.z(), d.radius(), 0xD0602090);
			circle(g, d.x(), y, d.z(), d.radius() - 0.6, 0x80602090);
			double[] p = project(new Vec3(d.x(), y + 3, d.z()));
			if (p == null || p[0] > sidebarX() - 30) continue;
			String text = "Eclipse " + d.secondsLeft() / 60 + ":" + String.format("%02d", d.secondsLeft() % 60)
					+ (ClientMatch.side == Side.BLIGHT ? "" : ": the dark slows and drains our units");
			int w = font.width(text);
			g.fill((int) p[0] - w / 2 - 2, (int) p[1] - 2, (int) p[0] + w / 2 + 2, (int) p[1] + 9, 0xB0100818);
			g.centeredText(font, text, (int) p[0], (int) p[1], 0xFFC890F0);
		}
	}

	private static String denText(Side side) {
		return "the " + side.displayName + " a " + com.lightvsblight.game.Sites.denAnimal(side).displayName + " every " + com.lightvsblight.game.Sites.time(com.lightvsblight.game.Sites.denSeconds(side))
				+ " (up to " + com.lightvsblight.game.Sites.denMax(side) + " waiting there)";
	}

	private String siteTip(MatchView.SiteEntry s) {
		return switch (s.kind()) {

			case 0 -> "Village. Hold the ground around the bell (your units there, no enemies) to claim it. It pays +1 Starshard a second "
					+ "and sends volunteers who defend it: Militia for the Hearth (and light that stops the creep), zombies for the Blight, piglins "
					+ "for the Gilded (safe from turning there). It has room for " + com.lightvsblight.game.Sites.VILLAGE_VOLUNTEERS + " at a time: send them off and more come. Curing an infected village takes a Cleric.";
			case 1 -> ClientMatch.side == Side.BLIGHT
					? "Pillager outpost. The raiders keep to themselves unless attacked. Hold the ground around the tower to consume it: "
							+ "the raiders are gone and their Starshard is yours (+1000). They won't deal with the Blight."
					: "Pillager outpost. The raiders keep to themselves unless attacked. Walk a unit up to talk, then hire bands from the "
							+ "Units tab and pick their target. Attack them instead and their fighters defend it; beat them all for their "
							+ "Starshard (+500), but then there are no more mercenaries to hire.";
			default -> "Beast Den. Hold the ground inside the ring for a few seconds (your units there, no enemies) to claim it. It pays no "
					+ "Starshard, but gives whoever holds it animals: " + denText(Side.HEARTH) + ", " + denText(Side.BLIGHT) + ", " + denText(Side.NETHER)
					+ " (safe from turning there).";
		};
	}

	/** Shroud colours: never seen, and seen before but out of sight now. */

	/**
	 * Fog of war over the world: the screen is sampled on a coarse grid, each sample's ray is met with the ground
	 * plane, and runs of samples in the same fog state are darkened together.
	 */
	/** The shroud's shaded runs (x1, y1, x2, y2, colour), reused while the camera and the fog stay the same. */
	private final List<int[]> shroudRuns = new ArrayList<>();
	private MatchView shroudView;
	private Vec3 shroudEye, shroudForward;
	private int shroudW, shroudH;

	private void drawShroud(GuiGraphicsExtractor g, MatchView view) {
		if (!ClientFog.active() || basis == null) return;
		boolean same = view == shroudView && this.width == shroudW && this.height == shroudH && shroudEye != null
				&& shroudEye.distanceToSqr(basis.eye()) < 1e-4 && shroudForward.distanceToSqr(basis.forward()) < 1e-8;
		if (!same) {
			computeShroud(view);
			shroudView = view;
			shroudW = this.width;
			shroudH = this.height;
			shroudEye = basis.eye();
			shroudForward = basis.forward();
		}
		for (int[] r : shroudRuns) g.fill(r[0], r[1], r[2], r[3], r[4]);
	}

	private void computeShroud(MatchView view) {
		shroudRuns.clear();
		// about 12,000 samples at most, whatever the window size and GUI scale
		final int step = Math.max(5, (int) Math.ceil(Math.sqrt((sidebarX() * (double) this.height) / 12000.0)));
		int right = sidebarX();
		int cols = (right + step - 1) / step, rows = (this.height + step - 1) / step;
		double ground = CommanderCamera.groundLevel();
		Vec3 eye = basis.eye();
		// darkness per sample: 0 in sight, 0.4 explored, 0.94 never seen
		float[] dark = new float[cols * rows];
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				Vec3 dir = CommanderCamera.ray(basis, c * step + step / 2.0, r * step + step / 2.0, this.width, this.height);
				float d = 0.94f; // above the horizon: beyond the arena
				if (dir.y < -0.01) {
					double t = (eye.y - ground) / -dir.y;
					int state = view.fogAt(eye.x + dir.x * t, eye.z + dir.z * t);
					d = state == 0 ? 0.94f : state == 1 ? 0.4f : 0f;
				}
				dark[r * cols + c] = d;
			}
		}
		// soften the edges (3x3 average), then draw runs of equal shade
		for (int r = 0; r < rows; r++) {
			int runStart = 0, runAlpha = 0;
			for (int c = 0; c <= cols; c++) {
				int alpha = 0;
				if (c < cols) {
					float sum = 0;
					int n = 0;
					for (int dr = -1; dr <= 1; dr++) {
						for (int dc = -1; dc <= 1; dc++) {
							int rr = r + dr, cc = c + dc;
							if (rr < 0 || cc < 0 || rr >= rows || cc >= cols) continue;
							sum += dark[rr * cols + cc];
							n++;
						}
					}
					alpha = Math.round(sum / n * 15) * 16; // 16 shades
				}
				if (alpha != runAlpha) {
					if (runAlpha > 0) {
						shroudRuns.add(new int[]{runStart * step, r * step, Math.min(c * step, right), Math.min((r + 1) * step, this.height),
								(Math.min(255, runAlpha) << 24) | 0x0A0A0E});
					}
					runStart = c;
					runAlpha = alpha;
				}
			}
		}
	}

	private void drawMinimap(GuiGraphicsExtractor g, MatchView view, int x, int y, int size) {
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF505860);
		g.fill(x, y, x + size, y + size, 0xFF1C2A1C);
		double scale = size / (double) view.arenaSize;
		if (ClientFog.active()) {
			// shroud on the minimap: runs down each column of cells
			int n = view.fogCells;
			double cell = size / (double) n;
			for (int cx = 0; cx < n; cx++) {
				int start = 0, prev = -1;
				for (int cz = 0; cz <= n; cz++) {
					int st = cz < n ? view.fogAt(view.arenaMinX + cx * 4 + 2, view.arenaMinZ + cz * 4 + 2) : -2;
					if (st != prev) {
						if (prev == 0 || prev == 1) {
							g.fill(x + (int) (cx * cell), y + (int) (start * cell), x + (int) ((cx + 1) * cell), y + (int) (cz * cell),
									prev == 0 ? 0xFF000000 : 0x70000000);
						}
						start = cz;
						prev = st;
					}
				}
			}
		}
		for (MatchView.FieldEntry f : view.fields) {
			int fx = x + (int) ((f.x() - view.arenaMinX) * scale), fz = y + (int) ((f.z() - view.arenaMinZ) * scale);
			// an outlined diamond: the Hearth's own dots are gold squares
			for (int r = 4; r >= 3; r--) {
				int color = r == 4 ? 0xFF000000 : C_CRYSTAL;
				for (int row = -r; row <= r; row++) g.fill(fx - r + Math.abs(row), fz + row, fx + r - Math.abs(row) + 1, fz + row + 1, color);
			}
			g.fill(fx, fz, fx + 1, fz + 1, 0xFFFFFFFF);
		}
		for (MatchView.DarkZoneEntry d : view.darkZones) {
			// the Eclipse circle on the minimap: a ring of dots
			for (int i = 0; i < 24; i++) {
				double a = i * Math.PI / 12;
				int dx = x + (int) ((d.x() + Math.cos(a) * d.radius() - view.arenaMinX) * scale);
				int dz = y + (int) ((d.z() + Math.sin(a) * d.radius() - view.arenaMinZ) * scale);
				g.fill(dx, dz, dx + 1, dz + 1, 0xFFB070E0);
			}
		}
		for (MatchView.SiteEntry s : view.sites) {
			int sx = x + (int) ((s.x() - view.arenaMinX) * scale), sz = y + (int) ((s.z() - view.arenaMinZ) * scale);
			int c = s.owner() < 0 ? (s.kind() == 1 && (s.flags() & MatchView.SiteEntry.RUINED) != 0 ? 0xFF505050
					: s.kind() == 1 && (s.flags() & MatchView.SiteEntry.HOSTILE) != 0 ? 0xFF903020 : 0xFFE0E0E0) : ownerColor(s.owner());
			if (s.kind() == 2) {
				g.fill(sx - 2, sz - 2, sx + 3, sz + 3, 0xFF000000); // dens: a smaller square, brown until someone holds it
				g.fill(sx - 1, sz - 1, sx + 2, sz + 2, s.owner() >= 0 ? c : 0xFFC08A50);
			} else {
				g.fill(sx - 3, sz - 3, sx + 4, sz + 4, 0xFF000000);
				g.fill(sx - 2, sz - 2, sx + 3, sz + 3, c);
				if (s.kind() == 1) g.fill(sx, sz - 2, sx + 1, sz + 3, 0xFF000000); // outposts: a tower stroke
			}
		}
		for (MatchView.BuildingEntry b : view.buildings) {
			int bx1 = x + (int) ((b.minX() - view.arenaMinX) * scale), bz1 = y + (int) ((b.minZ() - view.arenaMinZ) * scale);
			int bx2 = x + (int) ((b.maxX() + 1 - view.arenaMinX) * scale), bz2 = y + (int) ((b.maxZ() + 1 - view.arenaMinZ) * scale);
			int c = ClientMatch.mine(b.side()) ? Side.values()[b.side()].color : C_BAD;
			g.fill(bx1, bz1, Math.max(bx2, bx1 + 2), Math.max(bz2, bz1 + 2), c);
		}
		Minecraft mc = Minecraft.getInstance();
		for (MatchView.UnitEntry u : view.units) {
			Entity e = mc.level == null ? null : mc.level.getEntity(u.entityId());
			if (e == null) continue;
			int ux = x + (int) ((e.getX() - view.arenaMinX) * scale), uz = y + (int) ((e.getZ() - view.arenaMinZ) * scale);
			int c = ClientMatch.selectedUnits.contains(u.entityId()) ? C_SELECT : ownerColor(u.side());
			g.fill(ux, uz, ux + 1, uz + 1, c);
		}
		int cx = x + (int) ((CommanderCamera.focusX - view.arenaMinX) * scale);
		int cz = y + (int) ((CommanderCamera.focusZ - view.arenaMinZ) * scale);
		g.fill(cx - 4, cz, cx + 5, cz + 1, 0xFFFFFFFF);
		g.fill(cx, cz - 4, cx + 1, cz + 5, 0xFFFFFFFF);
		if (CommanderCamera.yawIndex != 0) {
			String n = switch (CommanderCamera.yawIndex) {
				case 1 -> "E";
				case 2 -> "S";
				default -> "W";
			};
			g.text(font, "↑" + n, x + 2, y + 2, C_DIM);
		}
		buttons.add(new Btn(x, y, size, size, () -> {
			CommanderCamera.focus(view.arenaMinX + (mouseX - x) / scale, view.arenaMinZ + (mouseY - y) / scale);
		}, () -> {
			double wx = view.arenaMinX + (mouseX - x) / scale, wz = view.arenaMinZ + (mouseY - y) / scale;
			orderMove(new Vec3(wx, view.baseY, wz), false);
		}, "Minimap: left-click to look, right-click to send the selection."));
	}

	// ------------------------------------------------------------------- info panel

	private static final int SELL_W = 66;
	/** The building Sell was clicked on once, and when. */
	private int sellAsked = -1;
	private long sellAskedAt;

	/** Buttons whose text changes under the mouse keep the width of their longest text. */
	private int buttonWidth(String label) {
		int w = font.width(label);
		if (label.equals("FIRE") || label.startsWith("Charging ")) w = font.width("Charging 100%");
		return w + 8;
	}

	/** SpeedTest: takes the ready structure in hand, as its button in the Build tab does. */
	void holdReady() {
		mode = Mode.PLACE;
	}

	/** SpeedTest: a structure is in hand. */
	boolean placing() {
		return mode == Mode.PLACE;
	}

	String lastCheck() {
		return checkedX == Integer.MIN_VALUE ? "nothing" : checkedErr.isEmpty() ? "fine" : checkedErr;
	}

	/** SpeedTest: where a point in the world is on the screen. */
	double[] onScreen(Vec3 p) {
		return project(p);
	}

	/** SpeedTest: waiting for a superweapon target. */
	boolean aiming() {
		return mode == Mode.SUPERWEAPON;
	}

	private void drawInfoPanel(GuiGraphicsExtractor g, Minecraft mc, MatchView view) {
		int x = 0, w = Math.min(300, sidebarX() - 4), y = this.height - panelH;
		g.fill(x, y, x + w, this.height, C_PANEL);
		int ty = y + 4;
		List<Runnable> actions = new ArrayList<>();
		List<String> labels = new ArrayList<>();
		List<String> tips = new ArrayList<>();
		int sellPrice = -1;

		MatchView.BuildingEntry sel = ClientMatch.selectedBuilding >= 0 ? ClientMatch.building(ClientMatch.selectedBuilding) : null;
		if (sel == null) ClientMatch.selectedBuilding = -1;
		ClientMatch.selectedUnits.removeIf(id -> ClientMatch.unit(id) == null);

		if (sel != null) {
			BuildingType t = BuildingType.values()[sel.type()];
			boolean mine = ClientMatch.mine(sel.side());
			g.text(font, t.displayName + (mine ? "" : " (enemy)"), x + 6, ty, mine ? ClientMatch.side.color : C_BAD);
			g.text(font, "HP " + sel.hp() + "/" + sel.maxHp(), x + w - 6 - font.width("HP " + sel.hp() + "/" + sel.maxHp()), ty, C_DIM);
			ty += 11;
			for (String line : wrap(t.description, w - 12 - (mine && !t.isConstructionYard() ? SELL_W + 6 : 0))) {
				if (ty > y + 26 || panelRows > 1) break; // the buttons need the room
				g.text(font, line, x + 6, ty, C_DIM);
				ty += 10;
			}
			if (mine && t.isConstructionYard()) {
				Side sd = ClientMatch.side;
				if (view.levelProgress >= 0) {
					labels.add("Cancel upgrade (" + (int) (view.levelProgress * 100) + "%)");
					tips.add("Stop climbing to " + Tech.name(sd, view.level + 1) + " and get the Starshard back. The " + t.displayName + " trains nothing while upgrading.");
					actions.add(() -> send(Net.ActionPayload.simple("cancel_levelup", "")));
				} else if (view.level < Tech.max(sd)) {
					int to = view.level + 1;
					boolean ok = false;
					for (BuildingType need : Tech.needs(sd, to)) for (MatchView.BuildingEntry b : view.buildings) {
						if (b.type() == need.ordinal() && ClientMatch.mine(b.side()) && b.status() != MatchView.BuildingEntry.STATUS_BUILDING) ok = true;
					}
					labels.add(ok ? "Upgrade to " + Tech.name(sd, to) + " ✦" + Tech.cost(sd, to) : Tech.name(sd, to) + ": needs " + Tech.needsText(sd, to));
					tips.add("Climb to " + Tech.name(sd, to) + " (" + Tech.seconds(sd, to) + " s). " + Tech.unlocks(sd, to) + " " + Tech.bonusText(sd, to)
							+ (ok ? "" : " First build a " + Tech.needsText(sd, to) + "."));
					boolean go = ok;
					actions.add(() -> {
						if (go) send(Net.ActionPayload.simple("levelup", ""));
					});
				}
				if (sd == Side.HEARTH && view.rainSeconds >= 0) {
					boolean ready = view.rainSeconds == 0;
					labels.add(ready ? "Rainstorm" : "Rain " + view.rainSeconds / 60 + ":" + String.format("%02d", view.rainSeconds % 60));
					tips.add("Call " + Tech.RAIN_SECONDS + " seconds of rain over the spot you pick: it burns Gilded units and holds back netherrack, and it washes the Blight's creep away and weakens the Blight as light does. Every "
							+ Tech.RAIN_COOLDOWN_SECONDS / 60 + " minutes.");
					actions.add(() -> {
						if (ready) mode = Mode.RAIN;
					});
				}
				if (sd == Side.NETHER && view.breachSeconds >= 0) {
					boolean ready = view.breachSeconds == 0;
					labels.add(ready ? "Portal Breach" : "Breach " + view.breachSeconds / 60 + ":" + String.format("%02d", view.breachSeconds % 60));
					tips.add("Tear a portal open anywhere you can see: after " + Tech.BREACH_OPEN_TICKS / 20 + " s it stands for " + Tech.BREACH_SECONDS
							+ " s and joins your portal network: your army steps through one unit at a time, and piglins near it stop turning. It has to be "
							+ Tech.BREACH_CLEAR + " blocks or more from enemy buildings. The enemy sees it coming and can smash it. Every "
							+ Tech.BREACH_COOLDOWN_SECONDS / 60 + " minutes.");
					actions.add(() -> {
						if (ready) mode = Mode.BREACH;
					});
				}
				if (sd == Side.BLIGHT && view.stormSeconds >= 0) {
					boolean ready = view.stormSeconds == 0;
					labels.add(ready ? "Storm Call" : "Storm " + view.stormSeconds / 60 + ":" + String.format("%02d", view.stormSeconds % 60));
					tips.add("Lightning charges up to " + Tech.STORM_MAX + " of your creepers near the spot you pick: twice the blast, double damage to buildings. Once every "
							+ Tech.STORM_COOLDOWN_SECONDS / 60 + " minutes, and never more than " + Tech.STORM_MAX + " charged at once (" + view.charged + " now).");
					actions.add(() -> {
						if (ready) mode = Mode.STORM;
					});
				}
			}
			if (mine) {
				for (Research r : Research.at(t)) {
					if (view.research.contains(r.name())) continue;
					boolean busy = view.researching.contains(r.name());
					boolean locked = view.level < r.level;
					labels.add(busy ? r.displayName + "..." : locked ? r.displayName + " (" + Tech.name(r.side, r.level) + ")" : r.displayName + " ✦" + r.cost);
					tips.add("Research " + r.displayName + " (✦" + r.cost + ", " + r.ticks / 20 + " s). " + r.description
							+ (locked ? " Needs the " + Tech.name(r.side, r.level) + " level." : "") + (busy ? " Under way." : ""));
					actions.add(() -> {
						if (!busy && !locked) send(new Net.ActionPayload("research", r.name(), new int[0], 0, 0, 0, -1, sel.id()));
					});
				}
				if (t == BuildingType.PORTAL_FRAME) {
					boolean lighting = (sel.flags() & MatchView.BuildingEntry.FLAG_RELIGHTING) != 0;
					boolean free = view.research.contains(Research.PORTAL_ANCHORS.name());
					labels.add(lighting ? "Relighting..." : free ? "Relight (free)" : "Relight ✦125");
					tips.add("Light the portal again: it rises in " + (free ? 5 : 15) + " seconds and joins the network.");
					actions.add(() -> {
						if (!lighting) send(new Net.ActionPayload("relight", "", new int[0], 0, 0, 0, -1, sel.id()));
					});
				}
				if (t == BuildingType.GATE && mine) {
					boolean locked = (sel.flags() & MatchView.BuildingEntry.FLAG_LOCKED) != 0;
					labels.add(locked ? "Unlock gate" : "Lock gate");
					tips.add(locked ? "Let your units through again." : "Keep the gate shut, even for your own units.");
					actions.add(() -> send(new Net.ActionPayload("toggle_lock", "", new int[0], 0, 0, 0, -1, sel.id())));
				}
				if (t == BuildingType.TAP && view.research.contains(Research.GREEDY_ROOTS.name())) {
					boolean on = (sel.flags() & MatchView.BuildingEntry.FLAG_GREEDY) != 0;
					labels.add(on ? "This Tap greedy: ON" : "This Tap greedy: OFF");
					tips.add("Only this Tap. It drinks crystals before they ripen: it earns less, but the enemy finds nothing to harvest. Strip the field bare and it goes dormant for 2 minutes.");
					actions.add(() -> send(new Net.ActionPayload("toggle_greedy", "", new int[0], 0, 0, 0, -1, sel.id())));
				}
				if (t.isSuperweapon()) {
					boolean ready = sel.charge() >= 100;
					labels.add(ready ? "FIRE" : "Charging " + Math.max(0, sel.charge()) + "%");
					tips.add("Pick a target on the map.");
					actions.add(() -> {
						if (ready) mode = Mode.SUPERWEAPON;
					});
				}
				if (t.isProducer()) {
					labels.add("Rally: right-click map");
					tips.add("With this building selected, right-click the ground to set where new units gather.");
					actions.add(() -> {});
				}
				boolean mending = (sel.flags() & MatchView.BuildingEntry.FLAG_REPAIRING) != 0;
				if (t != BuildingType.PORTAL_FRAME && sel.status() != MatchView.BuildingEntry.STATUS_BUILDING && (mending || sel.hp() < sel.maxHp())) {
					int price = com.lightvsblight.game.Building.repairCost(t, sel.hp(), sel.maxHp());
					labels.add(mending ? "Repairing... (stop)" : "Repair ✦" + price);
					tips.add("Mend this building for Starshard, a little at a time (R). Slower while it is under attack. R with nothing selected repairs everything damaged."
							+ (ClientMatch.side == Side.HEARTH ? " Engineers repair faster, and for free." : ""));
					actions.add(() -> send(new Net.ActionPayload("repair", "", new int[0], 0, 0, 0, -1, sel.id())));
				}
				if (!t.isConstructionYard()) sellPrice = t.cost / 2;
			}
		} else if (!ClientMatch.selectedUnits.isEmpty()) {
			Map<UnitType, Integer> counts = new LinkedHashMap<>();
			boolean mine = false;
			for (int id : ClientMatch.selectedUnits) {
				MatchView.UnitEntry u = ClientMatch.unit(id);
				if (u == null) continue;
				mine |= ClientMatch.mine(u.side());
				counts.merge(UnitType.values()[u.type()], 1, Integer::sum);
			}
			if (counts.size() == 1 && ClientMatch.selectedUnits.size() == 1) {
				UnitType t = counts.keySet().iterator().next();
				int id = ClientMatch.selectedUnits.iterator().next();
				Entity e = mc.level == null ? null : mc.level.getEntity(id);
				g.text(font, t.displayName + (mine ? "" : " (enemy)"), x + 6, ty, mine ? ClientMatch.side.color : C_BAD);
				if (e instanceof net.minecraft.world.entity.LivingEntity le) {
					String hp = "HP " + (int) Math.ceil(le.getHealth()) + "/" + (int) le.getMaxHealth();
					g.text(font, hp, x + w - 6 - font.width(hp), ty, C_DIM);
				}
				ty += 11;
				for (String line : wrap(t.description, w - 12)) {
					if (ty > y + 26) break;
					g.text(font, line, x + 6, ty, C_DIM);
					ty += 10;
				}
			} else {
				StringBuilder sb = new StringBuilder();
				for (Map.Entry<UnitType, Integer> e : counts.entrySet()) {
					if (sb.length() > 0) sb.append(", ");
					sb.append(e.getValue()).append(' ').append(e.getKey().displayName);
				}
				g.text(font, ClientMatch.selectedUnits.size() + " selected", x + 6, ty, mine ? ClientMatch.side.color : C_BAD);
				ty += 11;
				for (String line : wrap(sb.toString(), w - 12)) {
					if (ty > y + 26) break;
					g.text(font, line, x + 6, ty, C_DIM);
					ty += 10;
				}
			}
			if (mine) {
				labels.add("Stop (X)");
				tips.add("Halt and hold position.");
				actions.add(() -> sendSelected("stop", 0, 0, 0, -1, -1));
				labels.add("Attack-move (F)");
				tips.add("Move and fight anything met on the way.");
				actions.add(() -> mode = Mode.ATTACK_MOVE);
				if (counts.containsKey(UnitType.CARAVAN) || counts.containsKey(UnitType.RIFT_SEED) || counts.containsKey(UnitType.EMBER_CORE)) {
					labels.add("Deploy (G)");
					tips.add("Unpack into your construction yard right here.");
					actions.add(() -> sendSelected("deploy", 0, 0, 0, -1, -1));
				}
				if (counts.containsKey(UnitType.AIRSHIP) || counts.containsKey(UnitType.STRIDER)) {
					labels.add("Load (L)");
					tips.add(counts.containsKey(UnitType.AIRSHIP) ? "Up to four nearby infantry board the airship (select them along with it to choose who)."
							: "Up to three nearby infantry climb onto the Strider; riders never turn zombified. It sets them down where it stops.");
					actions.add(() -> sendSelected("load", 0, 0, 0, -1, -1));
					labels.add("Unload (U)");
					tips.add("Set everyone down on the ground below.");
					actions.add(() -> sendSelected("unload", 0, 0, 0, -1, -1));
				} else if (ClientMatch.side != Side.BLIGHT && counts.keySet().stream().anyMatch(UnitType::canBeLoaded)) {
					labels.add("Board (L)");
					tips.add("Walk to your nearest " + (ClientMatch.side == Side.HEARTH ? "airship" : "Strider") + " and climb aboard. You can also right-click it.");
					actions.add(() -> sendSelected("load", 0, 0, 0, -1, -1));
				}
				if (counts.containsKey(UnitType.COPPER_GOLEM) || counts.containsKey(UnitType.EMBER_GLUTTON)) {
					labels.add("Harvest (H)");
					tips.add("Go back to harvesting Starshard.");
					actions.add(() -> sendSelected("harvest", 0, 0, 0, -1, -1));
				}
			}
		} else {
			g.text(font, "Nothing selected", x + 6, ty, C_DIM);
			ty += 11;
			g.text(font, "Drag a box around your units, or click a building.", x + 6, ty, C_DIM);
		}

		// Sell stands apart, in the same spot for every building, and asks twice: it used to follow the other buttons, and
		// slid under the mouse when "Charging 99%" shrank to "FIRE" (Zac kept selling his superweapon by firing it)
		int right = x + w - 2;
		if (sellPrice >= 0 && sel != null) {
			boolean sure = sellAsked == sel.id() && System.currentTimeMillis() - sellAskedAt < 4000;
			int sx = x + w - 4 - SELL_W, sy = y + 15;
			g.fill(sx, sy, sx + SELL_W, sy + 11, sure ? 0xFF8A2A22 : 0xFF34404C);
			g.centeredText(font, sure ? "Sell? Sure?" : "Sell ✦" + sellPrice, sx + SELL_W / 2, sy + 2, C_TEXT);
			int id = sel.id();
			Btn sell = new Btn(sx, sy, SELL_W, 11, () -> {
				long now = System.currentTimeMillis();
				if (sellAsked != id || now - sellAskedAt >= 4000) {
					sellAsked = id;
					sellAskedAt = now;
				} else if (now - sellAskedAt > 300) { // a double-click isn't a yes
					sellAsked = -1;
					send(new Net.ActionPayload("sell", "", new int[0], 0, 0, 0, -1, id));
					ClientMatch.selectedBuilding = -1;
				}
			}, null, "Demolish this building and get half its cost back. Click twice.");
			buttons.add(sell);
			if (SpeedTest.ON) SpeedTest.spots.put("Sell", new double[]{sx + SELL_W / 2.0, sy + 5});
			right = sx - 4;
		}

		// action buttons along the bottom of the panel, wrapping onto rows above when there are many
		List<Integer> rowStart = new ArrayList<>();
		{
			int rx = x + 4;
			rowStart.add(0);
			for (int i = 0; i < labels.size(); i++) {
				int bw = buttonWidth(labels.get(i));
				if (rx + bw > right && rx > x + 4) {
					rowStart.add(i);
					rx = x + 4;
				}
				rx += bw + 3;
			}
		}
		int rows = rowStart.size();
		panelRows = rows;
		// two rows leave the usual two lines of text; each further row makes the panel taller instead of being left out
		panelH = Math.min(this.height - 20, PANEL_H + Math.max(0, rows - 2) * 13);
		int bx = x + 4, by = this.height - 14 - (rows - 1) * 13;
		int row = 0;
		for (int i = 0; i < labels.size(); i++) {
			String label = labels.get(i);
			int bw = buttonWidth(label);
			if (row + 1 < rowStart.size() && i == rowStart.get(row + 1)) {
				row++;
				bx = x + 4;
				by += 13;
			}
			if (SpeedTest.ON) SpeedTest.spots.put(label.split(" ")[0], new double[]{bx + bw - 3, by + 5});
			if (ClientShots.ENABLED) SpeedTest.spots.put("action" + i, new double[]{bx + bw / 2.0, by + 5});
			g.fill(bx, by, bx + bw, by + 11, 0xFF34404C);
			g.text(font, label, bx + 4, by + 2, C_TEXT);
			buttons.add(new Btn(bx, by, bw, 11, actions.get(i), null, tips.get(i)));
			bx += bw + 3;
		}
	}

	/** Scrolls the build or train list by some rows. */
	void scrollList(int rows) {
		int tab = unitsTab ? 1 : 0;
		listFirst[tab] = Math.max(0, Math.min(listMax, listFirst[tab] + rows));
	}

	/** Screenshots: which list shows. */
	void showUnits(boolean units) {
		unitsTab = units;
	}

	private boolean overUi(double mx, double my) {
		if (mx >= sidebarX()) return true;
		return my >= this.height - panelH && mx <= Math.min(300, sidebarX() - 4);
	}

	// =================================================================== picking

	private int unitAt(double sx, double sy) {
		MatchView view = ClientMatch.view;
		Minecraft mc = Minecraft.getInstance();
		if (view == null || mc.level == null) return -1;
		int best = -1;
		double bestDepth = Double.MAX_VALUE;
		for (MatchView.UnitEntry u : view.units) {
			Entity e = mc.level.getEntity(u.entityId());
			if (e == null) continue;
			double[] head = project(e.getPosition(CommanderCamera.lastPartialTick).add(0, e.getBbHeight(), 0));
			double[] feet = project(e.getPosition(CommanderCamera.lastPartialTick));
			if (head == null || feet == null) continue;
			double h = Math.max(8, feet[1] - head[1]);
			double w = Math.max(8, h * e.getBbWidth() / Math.max(0.5, e.getBbHeight()) + 4);
			if (sx >= head[0] - w / 2 && sx <= head[0] + w / 2 && sy >= head[1] - 3 && sy <= feet[1] + 3) {
				if (feet[2] < bestDepth) {
					bestDepth = feet[2];
					best = u.entityId();
				}
			}
		}
		return best;
	}

	private int buildingAt(double sx, double sy) {
		MatchView view = ClientMatch.view;
		if (view == null) return -1;
		int best = -1;
		double bestD = Double.MAX_VALUE;
		// the line under the mouse has to meet the building: its outline on the screen takes in a lot of open ground around
		// it, and a right-click there to pull units back was taken for "attack that building" (until v0.37)
		Vec3 eye = basis.eye(), far = eye.add(CommanderCamera.ray(basis, sx, sy, this.width, this.height).scale(480));
		for (MatchView.BuildingEntry b : view.buildings) {
			double[] r = screenRect(b);
			if (r == null || sx < r[0] || sx > r[2] || sy < r[1] || sy > r[3]) continue;
			var hit = new net.minecraft.world.phys.AABB(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1).inflate(0.2).clip(eye, far);
			if (hit.isEmpty()) continue;
			double d = hit.get().distanceTo(eye);
			if (d < bestD) {
				bestD = d;
				best = b.id();
			}
		}
		return best;
	}

	private boolean fieldAt(double sx, double sy) {
		MatchView view = ClientMatch.view;
		if (view == null) return false;
		Minecraft mc = Minecraft.getInstance();
		Vec3 hit = CommanderCamera.pickGround(mc, basis, sx, sy, this.width, this.height);
		if (hit == null) return false;
		for (MatchView.FieldEntry f : view.fields) {
			double dx = hit.x - f.x(), dz = hit.z - f.z();
			if (dx * dx + dz * dz < 8 * 8) return true;
		}
		return false;
	}

	// =================================================================== input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		SpeedTest.saw("click", event.x(), event.y());
		double mx = event.x(), my = event.y();
		int button = event.button();
		if (basis == null) return true;
		if (optionsOpen && speedBarX >= 0 && button == InputConstants.MOUSE_BUTTON_LEFT && mx >= speedBarX - 4 && mx <= speedBarX + speedBarW + 4
				&& my >= speedBarY - 6 && my <= speedBarY + 7) {
			draggingSpeed = true;
			pendingSpeed = speedAt(mx);
			return true;
		}
		if (!optionsOpen && listBarX >= 0 && button == InputConstants.MOUSE_BUTTON_LEFT && mx >= listBarX - 1 && my >= listBarY && my < listBarY + listBarH) {
			draggingList = true;
			return true;
		}
		for (Btn b : buttons) {
			if (b.contains(mx, my)) {
				if (button == InputConstants.MOUSE_BUTTON_LEFT && b.left() != null) b.left().run();
				else if (button == InputConstants.MOUSE_BUTTON_RIGHT && b.right() != null) b.right().run();
				return true;
			}
		}
		if (optionsOpen) return true; // the options panel is modal
		if (overUi(mx, my)) return true;
		Minecraft mc = Minecraft.getInstance();
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			switch (mode) {
				case PLACE -> {
					Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
					// it stays in hand until the server says it stands (see placed())
					if (hit != null) send(new Net.ActionPayload("place", "", new int[0], hit.x, hit.y, hit.z, -1, -1));
					return true;
				}
				case WALL -> {
					Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
					if (hit == null) return true;
					if (wallStart == null) {
						wallStart = hit;
					} else {
						send(new Net.ActionPayload("wall", wallType.name() + ":" + hit.x + "," + hit.z, new int[0], wallStart.x, wallStart.y, wallStart.z, -1, -1));
						// keep drawing: the next wall starts where this one ended (shift-free chaining)
						wallStart = hit;
					}
					return true;
				}
				case SUPERWEAPON -> {
					Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
					if (hit != null) send(new Net.ActionPayload("superweapon", "", new int[0], hit.x, hit.y, hit.z, -1, -1));
					mode = Mode.NONE;
					return true;
				}
				case HIRE -> {
					Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
					if (hit != null) send(new Net.ActionPayload("hire", hireBand, new int[0], hit.x, hit.y, hit.z, -1, -1));
					mode = Mode.NONE;
					return true;
				}
				case RAIN -> {
					Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
					if (hit != null) send(new Net.ActionPayload("rain", "", new int[0], hit.x, hit.y, hit.z, -1, -1));
					mode = Mode.NONE;
					return true;
				}
				case STORM -> {
					Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
					if (hit != null) send(new Net.ActionPayload("storm", "", new int[0], hit.x, hit.y, hit.z, -1, -1));
					mode = Mode.NONE;
					return true;
				}
				case BREACH -> {
					Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
					if (hit != null) send(new Net.ActionPayload("breach", "", new int[0], hit.x, hit.y, hit.z, -1, -1));
					mode = Mode.NONE;
					return true;
				}
				case ATTACK_MOVE -> {
					int u = unitAt(mx, my);
					MatchView.UnitEntry ue = u >= 0 ? ClientMatch.unit(u) : null;
					if (ue != null && !ClientMatch.mine(ue.side())) {
						sendSelected("attack", 0, 0, 0, u, -1);
					} else {
						Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
						if (hit != null) orderMove(hit, true);
					}
					mode = Mode.NONE;
					return true;
				}
				default -> {
					dragStartX = mx;
					dragStartY = my;
					return true;
				}
			}
		}
		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			if (mode != Mode.NONE) {
				mode = Mode.NONE;
				return true;
			}
			rightClickWorld(mx, my);
			return true;
		}
		return true;
	}

	private static boolean isMedic(int type) {
		return type == UnitType.CLERIC.ordinal() || type == UnitType.ENGINEER.ordinal();
	}

	private boolean selectionHasMedic() {
		for (int id : ClientMatch.selectedUnits) {
			MatchView.UnitEntry s = ClientMatch.unit(id);
			if (s != null && isMedic(s.type())) return true;
		}
		return false;
	}

	/** The name (and health) of the unit under the cursor, so units that look alike can be told apart. */
	private String unitTip(double mx, double my) {
		int id = unitAt(mx, my);
		MatchView.UnitEntry ue = id >= 0 ? ClientMatch.unit(id) : null;
		if (ue == null || ue.type() < 0 || ue.type() >= UnitType.values().length) return null;
		UnitType t = UnitType.values()[ue.type()];
		String who = ClientMatch.mine(ue.side()) ? "" : ue.side() == Side.NEUTRAL.ordinal() ? "Neutral " : "Enemy ";
		Minecraft mc = Minecraft.getInstance();
		Entity e = mc.level == null ? null : mc.level.getEntity(id);
		String hp = e instanceof net.minecraft.world.entity.LivingEntity le ? "  " + Math.round(le.getHealth()) + "/" + Math.round(le.getMaxHealth()) : "";
		String hint = "";
		if (ClientMatch.mine(ue.side()) && !ClientMatch.selectedUnits.contains(id) && selectionHasMedic()) {
			hint = t.isGolem() ? "\nRight-click: Engineers stay with it and repair it" : "\nRight-click: Clerics stay with it and heal it";
		}
		return who + t.displayName + hp + hint;
	}

	private void rightClickWorld(double mx, double my) {
		Minecraft mc = Minecraft.getInstance();
		MatchView view = ClientMatch.view;
		if (view == null) return;
		// a selected own building: set its rally point
		if (ClientMatch.selectedUnits.isEmpty() && ClientMatch.selectedBuilding >= 0) {
			MatchView.BuildingEntry b = ClientMatch.building(ClientMatch.selectedBuilding);
			if (b != null && ClientMatch.mine(b.side())) {
				Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
				if (hit != null) {
					send(new Net.ActionPayload("rally", "", new int[0], hit.x, hit.y, hit.z, -1, b.id()));
					ClientMatch.announce("Rally point set");
				}
			}
			return;
		}
		if (!ownSelection()) return;
		int u = unitAt(mx, my);
		MatchView.UnitEntry ue = u >= 0 ? ClientMatch.unit(u) : null;
		if (ue != null && !ClientMatch.mine(ue.side())) {
			sendSelected("attack", 0, 0, 0, u, -1);
			return;
		}
		if (ue != null && (ue.type() == UnitType.AIRSHIP.ordinal() || ue.type() == UnitType.STRIDER.ordinal()) && !ClientMatch.selectedUnits.contains(u)) {
			// right-click your own airship with infantry selected: walk over and climb aboard
			sendSelected("board", 0, 0, 0, u, -1);
			return;
		}
		if (ue != null && !ClientMatch.selectedUnits.contains(u) && selectionHasMedic()) {
			// right-click one of your own with a Cleric/Witch/Engineer selected: they stay with it and keep it going
			sendSelected("attack", 0, 0, 0, u, -1);
			return;
		}
		int b = buildingAt(mx, my);
		if (b >= 0 && ue == null) {
			sendSelected("attack", 0, 0, 0, -1, b);
			return;
		}
		boolean golems = false;
		for (int id : ClientMatch.selectedUnits) {
			MatchView.UnitEntry s = ClientMatch.unit(id);
			if (s != null && (s.type() == UnitType.COPPER_GOLEM.ordinal() || s.type() == UnitType.EMBER_GLUTTON.ordinal())) golems = true;
		}
		if (golems && fieldAt(mx, my)) {
			sendSelected("harvest", 0, 0, 0, -1, -1);
			return;
		}
		Vec3 hit = CommanderCamera.pickGround(mc, basis, mx, my, this.width, this.height);
		if (hit != null) orderMove(hit, false);
	}

	private boolean ownSelection() {
		for (int id : ClientMatch.selectedUnits) {
			MatchView.UnitEntry u = ClientMatch.unit(id);
			if (u != null && ClientMatch.mine(u.side())) return true;
		}
		return false;
	}

	private void orderMove(Vec3 at, boolean attack) {
		if (!ownSelection()) return;
		sendSelected(attack ? "amove" : "move", at.x, at.y, at.z, -1, -1);
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			mc.level.addParticle(attack ? net.minecraft.core.particles.ParticleTypes.ANGRY_VILLAGER : net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
					at.x, at.y + 0.3, at.z, 0, 0, 0);
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		SpeedTest.saw("release", event.x(), event.y());
		if (draggingSpeed) {
			draggingSpeed = false;
			askSpeed(speedAt(event.x())); // where the mouse is now, not where the last frame saw it
			return true;
		}
		if (draggingList) {
			draggingList = false;
			return true;
		}
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || dragStartX < 0) return true;
		double mx = event.x(), my = event.y();
		double sx = dragStartX, sy = dragStartY;
		dragStartX = dragStartY = -1;
		MatchView view = ClientMatch.view;
		Minecraft mc = Minecraft.getInstance();
		if (view == null || mc.level == null) return true;

		if (Math.abs(mx - sx) > 4 || Math.abs(my - sy) > 4) {
			// box select own units; prefer fighters over harvesters/deployers
			double x1 = Math.min(sx, mx), x2 = Math.max(sx, mx), y1 = Math.min(sy, my), y2 = Math.max(sy, my);
			List<Integer> fighters = new ArrayList<>(), others = new ArrayList<>();
			for (MatchView.UnitEntry u : view.units) {
				if (!ClientMatch.mine(u.side())) continue;
				Entity e = mc.level.getEntity(u.entityId());
				if (e == null) continue;
				double[] s = project(e.getPosition(CommanderCamera.lastPartialTick).add(0, e.getBbHeight() / 2, 0));
				if (s == null || s[0] < x1 || s[0] > x2 || s[1] < y1 || s[1] > y2) continue;
				UnitType t = UnitType.values()[u.type()];
				(t.role == UnitType.Role.HARVESTER || t.role == UnitType.Role.DEPLOYER ? others : fighters).add(u.entityId());
			}
			if (!shift) ClientMatch.selectedUnits.clear();
			ClientMatch.selectedBuilding = -1;
			ClientMatch.selectedUnits.addAll(fighters.isEmpty() ? others : fighters);
			return true;
		}

		// single click
		int u = unitAt(mx, my);
		long now = System.currentTimeMillis();
		if (u >= 0) {
			MatchView.UnitEntry ue = ClientMatch.unit(u);
			boolean dbl = u == lastClickedUnit && now - lastClickTime < 350;
			lastClickTime = now;
			lastClickedUnit = u;
			ClientMatch.selectedBuilding = -1;
			if (dbl && ue != null && ClientMatch.mine(ue.side())) {
				// select all of that type on screen
				ClientMatch.selectedUnits.clear();
				for (MatchView.UnitEntry o : view.units) {
					if (o.type() != ue.type() || !ClientMatch.mine(o.side())) continue;
					Entity e = mc.level.getEntity(o.entityId());
					if (e == null) continue;
					double[] s = project(e.position());
					if (s != null && s[0] >= 0 && s[0] <= sidebarX() && s[1] >= 0 && s[1] <= this.height) ClientMatch.selectedUnits.add(o.entityId());
				}
				return true;
			}
			if (shift && ue != null && ClientMatch.mine(ue.side())) {
				if (!ClientMatch.selectedUnits.remove(u)) ClientMatch.selectedUnits.add(u);
			} else {
				ClientMatch.selectedUnits.clear();
				ClientMatch.selectedUnits.add(u);
			}
			return true;
		}
		int b = buildingAt(mx, my);
		ClientMatch.selectedUnits.clear();
		ClientMatch.selectedBuilding = b;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		if (!optionsOpen && listMax > 0 && mx >= sidebarX() && my >= listTop - 15) {
			scrollList(vertical > 0 ? -1 : 1);
			return true;
		}
		CommanderCamera.zoom(-vertical * 3);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		setHeld(key, true);
		if (key == InputConstants.KEY_LSHIFT || key == InputConstants.KEY_RSHIFT) shift = true;
		if (key == InputConstants.KEY_LCONTROL || key == InputConstants.KEY_RCONTROL) ctrl = true;

		if (key == InputConstants.KEY_ESCAPE) {
			if (optionsOpen) {
				optionsOpen = false;
			} else if (mode != Mode.NONE) {
				mode = Mode.NONE;
			} else if (!ClientMatch.selectedUnits.isEmpty() || ClientMatch.selectedBuilding >= 0) {
				ClientMatch.selectedUnits.clear();
				ClientMatch.selectedBuilding = -1;
			} else {
				onClose();
			}
			return true;
		}
		if (key == InputConstants.KEY_O) {
			optionsOpen = !optionsOpen;
			return true;
		}
		if (key == InputConstants.KEY_P) {
			send(Net.ActionPayload.simple("pause", ""));
			return true;
		}
		if (key == InputConstants.KEY_MINUS || key == InputConstants.KEY_EQUALS) {
			stepSpeed(key == InputConstants.KEY_MINUS ? -1 : 1);
			return true;
		}
		if (key == InputConstants.KEY_Q) CommanderCamera.rotate(-1);
		else if (key == InputConstants.KEY_E) CommanderCamera.rotate(1);
		else if (key == InputConstants.KEY_F) {
			if (ownSelection()) mode = Mode.ATTACK_MOVE;
		} else if (key == InputConstants.KEY_X) sendSelected("stop", 0, 0, 0, -1, -1);
		else if (key == InputConstants.KEY_R) send(new Net.ActionPayload("repair", "", new int[0], 0, 0, 0, -1, ClientMatch.selectedBuilding));
		else if (key == InputConstants.KEY_G) sendSelected("deploy", 0, 0, 0, -1, -1);
		else if (key == InputConstants.KEY_H) sendSelected("harvest", 0, 0, 0, -1, -1);
		else if (key == InputConstants.KEY_TAB) unitsTab = !unitsTab;
		else if (key == InputConstants.KEY_V) CanopyHider.cycle();
		else if (key == InputConstants.KEY_L) sendSelected("load", 0, 0, 0, -1, -1);
		else if (key == InputConstants.KEY_U) sendSelected("unload", 0, 0, 0, -1, -1);
		else if (key == InputConstants.KEY_LBRACKET) {
			CommanderCamera.fovFix = Math.max(0.6, CommanderCamera.fovFix - 0.02);
			ClientMatch.announce("Picking FOV correction: " + String.format("%.2f", CommanderCamera.fovFix));
		} else if (key == InputConstants.KEY_RBRACKET) {
			CommanderCamera.fovFix = Math.min(1.4, CommanderCamera.fovFix + 0.02);
			ClientMatch.announce("Picking FOV correction: " + String.format("%.2f", CommanderCamera.fovFix));
		} else if (key == InputConstants.KEY_SPACE) {
			jumpHome();
		} else if (key == InputConstants.KEY_BACKSPACE && ClientMatch.lastAlert != null) {
			CommanderCamera.focus(ClientMatch.lastAlert.x, ClientMatch.lastAlert.z);
		} else {
			int digit = digit(key);
			if (digit >= 0) {
				if (ctrl) {
					ClientMatch.groups.put(digit, new ArrayList<>(ClientMatch.selectedUnits));
					ClientMatch.announce("Group " + digit + " set");
				} else {
					List<Integer> grp = ClientMatch.groups.get(digit);
					if (grp != null) {
						boolean same = ClientMatch.selectedUnits.containsAll(grp) && grp.containsAll(ClientMatch.selectedUnits);
						ClientMatch.selectedUnits.clear();
						ClientMatch.selectedBuilding = -1;
						for (int id : grp) if (ClientMatch.unit(id) != null) ClientMatch.selectedUnits.add(id);
						if (same) centerOnSelection();
					}
				}
			}
		}
		return true;
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		int key = event.key();
		setHeld(key, false);
		if (key == InputConstants.KEY_LSHIFT || key == InputConstants.KEY_RSHIFT) shift = false;
		if (key == InputConstants.KEY_LCONTROL || key == InputConstants.KEY_RCONTROL) ctrl = false;
		return true;
	}

	private void setHeld(int key, boolean down) {
		if (key == InputConstants.KEY_W || key == InputConstants.KEY_UP) held[0] = down;
		if (key == InputConstants.KEY_S || key == InputConstants.KEY_DOWN) held[1] = down;
		if (key == InputConstants.KEY_A || key == InputConstants.KEY_LEFT) held[2] = down;
		if (key == InputConstants.KEY_D || key == InputConstants.KEY_RIGHT) held[3] = down;
	}

	private static int digit(int key) {
		int[] keys = {InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4,
				InputConstants.KEY_5, InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8, InputConstants.KEY_9};
		for (int i = 0; i < keys.length; i++) if (keys[i] == key) return i;
		return -1;
	}

	private void jumpHome() {
		MatchView view = ClientMatch.view;
		if (view == null) return;
		for (MatchView.BuildingEntry b : view.buildings) {
			if (ClientMatch.mine(b.side()) && BuildingType.values()[b.type()].isConstructionYard()) {
				CommanderCamera.focus(b.centerX(), b.centerZ());
				return;
			}
		}
		centerOnSelection();
	}

	private void centerOnSelection() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		double x = 0, z = 0;
		int n = 0;
		for (int id : ClientMatch.selectedUnits) {
			Entity e = mc.level.getEntity(id);
			if (e == null) continue;
			x += e.getX();
			z += e.getZ();
			n++;
		}
		if (n > 0) CommanderCamera.focus(x / n, z / n);
	}

	// =================================================================== network

	private void sendSelected(String action, double x, double y, double z, int target, int building) {
		int[] ids = ClientMatch.selectedUnits.stream().mapToInt(Integer::intValue).toArray();
		if (ids.length == 0) return;
		send(new Net.ActionPayload(action, "", ids, x, y, z, target, building));
	}

	private static void send(Net.ActionPayload payload) {
		if (ClientPlayNetworking.canSend(Net.ActionPayload.TYPE)) ClientPlayNetworking.send(payload);
	}
}
