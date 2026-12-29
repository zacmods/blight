package com.lightvsblight.client;

import java.util.ArrayList;
import java.util.List;

import com.lightvsblight.game.MatchSettings;
import com.lightvsblight.game.MatchSettings.DayLength;
import com.lightvsblight.game.MatchSettings.Difficulty;
import com.lightvsblight.game.Side;
import com.lightvsblight.net.Net;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Skirmish setup, C&C style: pick your side, the AI's difficulty, how long days and nights last, starting Starshard
 * and fog of war, then Start. Opened with K outside a match, or /lvb skirmish. The last setup is remembered.
 */
public class SkirmishScreen extends Screen {
	static final int C_TEXT = 0xFFE8E8E8;
	static final int C_DIM = 0xFF8A9098;
	static final int C_WARN = 0xFFE8B84A;
	static final int C_CRYSTAL = 0xFFFFD23F;
	private static final int C_ROW = 0xFF1A2026;
	private static final int C_ROW_HOVER = 0xE0202830;

	record Btn(int x, int y, int w, int h, Runnable left, Runnable right, String tip) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	final List<Btn> buttons = new ArrayList<>();
	/** The game speed slider's bar, as last drawn, and whether it's being dragged. */
	int barX = -1, barY, barW;
	boolean dragging;
	MatchSettings settings;
	int mouseX, mouseY;
	String message = "";

	public SkirmishScreen() {
		this("Skirmish");
	}

	SkirmishScreen(String title) {
		super(Component.literal(title));
		settings = MatchSettings.decode(Settings.skirmish);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(null);
	}

	protected void set(MatchSettings s) {
		settings = s;
		Settings.skirmish = s.encode();
		Settings.save();
	}

	private static <E extends Enum<E>> E cycle(E e, int dir) {
		E[] all = e.getDeclaringClass().getEnumConstants();
		return all[Math.floorMod(e.ordinal() + dir, all.length)];
	}

	static Side cyclePlayer(Side s, int dir) {
		Side[] all = Side.PLAYERS;
		int i = 0;
		for (int k = 0; k < all.length; k++) if (all[k] == s) i = k;
		return all[Math.floorMod(i + dir, all.length)];
	}

	private void cycleSide(int dir) {
		set(settings.withSide(cyclePlayer(settings.side(), dir)));
	}

	private void cycleEnemy(int dir) {
		Side e = cyclePlayer(settings.opponent(), dir);
		if (e == settings.side()) e = cyclePlayer(e, dir);
		set(settings.withEnemy(e));
	}

	static String blurb(Side side) {
		return switch (side) {
			case HEARTH -> "The Hearth: villagers, golems and light. Strong walls, few expensive units.";
			case BLIGHT -> "The Blight: hostile mobs and creep. Many cheap units that heal on their creep.";
			default -> "The Gilded: piglins, beasts and fire on spreading netherrack, a portal network, no care for day or night. "
					+ "Piglins and hoglins turn zombified off netherrack; water and rain burn them.";
		};
	}

	private void cycleDifficulty(int dir) {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), cycle(s.difficulty(), dir), s.dayLength(), s.startShards(), s.fog(), s.forests(), s.speed(), s.opponent()));
	}

	void cycleDay(int dir) {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), s.difficulty(), cycle(s.dayLength(), dir), s.startShards(), s.fog(), s.forests(), s.speed(), s.opponent()));
	}

	void cycleShards(int dir) {
		MatchSettings s = settings;
		int[] c = MatchSettings.SHARD_CHOICES;
		int i = 0;
		for (int k = 0; k < c.length; k++) if (c[k] == s.startShards()) i = k;
		set(new MatchSettings(s.side(), s.difficulty(), s.dayLength(), c[Math.floorMod(i + dir, c.length)], s.fog(), s.forests(), s.speed(), s.opponent()));
	}

	void toggleFog() {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), s.difficulty(), s.dayLength(), s.startShards(), !s.fog(), s.forests(), s.speed(), s.opponent()));
	}

	void cycleForests(int dir) {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), s.difficulty(), s.dayLength(), s.startShards(), s.fog(), cycle(s.forests(), dir), s.speed(), s.opponent()));
	}

	/** Opens the one-on-one lobby with these settings; the server's answer opens its screen. */
	void versus() {
		if (!ClientPlayNetworking.canSend(Net.ActionPayload.TYPE)) {
			message = "This server doesn't have Shardfall installed.";
			return;
		}
		message = "";
		ClientPlayNetworking.send(Net.ActionPayload.simple("lobby_open", settings.encode()));
	}

	void start() {
		if (!ClientPlayNetworking.canSend(Net.ActionPayload.TYPE)) {
			message = "This server doesn't have Shardfall installed.";
			return;
		}
		if (ClientMatch.active) {
			message = "A match is already running.";
			return;
		}
		ClientPlayNetworking.send(Net.ActionPayload.simple("skirmish", settings.encode()));
		onClose();
	}

	// =================================================================== drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		mouseX = mx;
		mouseY = my;
		buttons.clear();
		int w = 280;
		List<String> info = new ArrayList<>(wrap(settings.difficulty().describe(), w - 24));
		info.add("");
		info.addAll(wrap("Day and night: " + settings.dayLength().description, w - 24));
		// a low screen has no room for the explanations (the tooltips have them too): the Start button matters more
		if (216 + info.size() * 10 + (message.isEmpty() ? 0 : 14) > this.height - 8) info.clear();
		int h = 216 + info.size() * 10 + (message.isEmpty() ? 0 : 14);
		int cx = this.width / 2, x = cx - w / 2, y = Math.max(6, this.height / 2 - h / 2);
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF3A4450);
		g.fill(x, y, x + w, y + h, 0xF0101418);
		g.pose().pushMatrix();
		g.pose().translate(cx, y + 7);
		g.pose().scale(1.5f);
		g.centeredText(font, "Skirmish", 0, 0, C_TEXT);
		g.pose().popMatrix();
		g.centeredText(font, "You against the AI on a fresh battlefield", cx, y + 22, C_DIM);

		int rx = x + 10, rw = w - 20, ry = y + 38;
		Side side = settings.side();
		row(g, rx, ry, rw, "Play as", side.the(), side.color, () -> cycleSide(1), () -> cycleSide(-1), blurb(side));
		ry += 16;
		Side foe = settings.opponent();
		row(g, rx, ry, rw, "Against", foe.the(), foe.color, () -> cycleEnemy(1), () -> cycleEnemy(-1), blurb(foe));
		ry += 16;
		Difficulty d = settings.difficulty();
		row(g, rx, ry, rw, "AI difficulty", d.label, d == Difficulty.EASY ? 0xFF5BD16A : d == Difficulty.HARD ? 0xFFE8963C : d == Difficulty.EXPERT ? 0xFFE0524A : C_TEXT,
				() -> cycleDifficulty(1), () -> cycleDifficulty(-1), "How hard the AI plays. " + d.describe() + " Left-click for the next choice, right-click for the previous one.");
		ry += 16;
		DayLength day = settings.dayLength();
		row(g, rx, ry, rw, "Day and night", day.label, C_TEXT, () -> cycleDay(1), () -> cycleDay(-1),
				"How fast the match's day/night cycle runs. The Hearth is stronger by day, the Blight by night. " + day.description);
		ry += 16;
		row(g, rx, ry, rw, "Starting Starshard", "✦ " + settings.startShards(), C_CRYSTAL, () -> cycleShards(1), () -> cycleShards(-1),
				"What both sides start with.");
		ry += 16;
		row(g, rx, ry, rw, "Fog of war", settings.fog() ? "On" : "Off", C_TEXT, this::toggleFog, this::toggleFog,
				"With fog on, each side only sees around its own units and buildings. The AI always sees everything.");
		ry += 16;
		row(g, rx, ry, rw, "Forests", settings.forests().label, C_TEXT, () -> cycleForests(1), () -> cycleForests(-1),
				settings.forests().description + " Trees block the view from above and slow armies down.");
		ry += 16;
		if (dragging) settings = settings.withSpeed(speedAt(mx));
		speedSlider(g, rx, ry, rw);
		ry += 22;

		for (String line : info) {
			g.text(font, line, rx + 2, ry, C_DIM);
			ry += 10;
		}
		ry += 6;
		if (!message.isEmpty()) {
			g.centeredText(font, message, cx, ry, C_WARN);
			ry += 14;
		}
		button(g, cx - 130, ry, 80, "Start", this::start);
		button(g, cx - 45, ry, 90, "Two players", this::versus, "One on one against another person: someone on your home network (Open to LAN) "
				+ "or on the same server. Opens a lobby where you each pick a faction.");
		button(g, cx + 50, ry, 80, "Cancel", this::onClose);
		ry += 22;
		g.centeredText(font, "Click a setting to change it (right-click goes back)", cx, ry, 0xFF5A6068);

		drawTips(g, mx, my, x + w);
	}

	void drawTips(GuiGraphicsExtractor g, int mx, int my, int panelRight) {
		for (Btn b : buttons) {
			if (b.contains(mx, my) && b.tip() != null && !b.tip().isEmpty()) {
				drawTooltip(g, b.tip(), b, panelRight);
				break;
			}
		}
	}

	void row(GuiGraphicsExtractor g, int x, int y, int w, String label, String value, int valueColor, Runnable left, Runnable right,
			String tip) {
		boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 13;
		g.fill(x, y, x + w, y + 13, hover ? C_ROW_HOVER : C_ROW);
		g.text(font, label, x + 4, y + 3, C_DIM);
		String shown = left == null ? value : "‹ " + value + " ›"; // no arrows where there's nothing to choose
		g.text(font, shown, x + w - 4 - font.width(shown), y + 3, valueColor);
		buttons.add(new Btn(x, y, w, 13, left, right, tip));
	}

	float speedAt(double mx) {
		double t = (mx - barX) / (double) Math.max(1, barW);
		return MatchSettings.snapSpeed(MatchSettings.SPEED_MIN + t * (MatchSettings.SPEED_MAX - MatchSettings.SPEED_MIN));
	}

	/** Game speed: drag (or click) along the bar, 0.5x to 2x in quarter steps. */
	void speedSlider(GuiGraphicsExtractor g, int x, int y, int w) {
		boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 13;
		g.fill(x, y, x + w, y + 13, hover || dragging ? C_ROW_HOVER : C_ROW);
		g.text(font, "Game speed", x + 4, y + 3, C_DIM);
		String value = speedLabel(settings.speed());
		g.text(font, value, x + w - 4 - font.width(value), y + 3, C_TEXT);
		barX = x + 92;
		barW = w - 92 - 40;
		barY = y + 6;
		drawBar(g, barX, barY, barW, settings.speed());
		buttons.add(new Btn(x, y, w, 13, null, null, "How fast the whole match runs, from half speed to double. You can change it during the match "
				+ "too (options, O), and pause with P."));
	}

	static String speedLabel(float s) {
		return (s == Math.round(s) ? String.valueOf((int) s) : String.valueOf(s)) + "\u00D7";
	}

	/** The slider's track, a mark at normal speed, and the knob. */
	static void drawBar(GuiGraphicsExtractor g, int x, int y, int w, float value) {
		float t = (value - MatchSettings.SPEED_MIN) / (MatchSettings.SPEED_MAX - MatchSettings.SPEED_MIN);
		int kx = x + Math.round(t * w);
		int normal = x + Math.round((1f - MatchSettings.SPEED_MIN) / (MatchSettings.SPEED_MAX - MatchSettings.SPEED_MIN) * w);
		g.fill(x, y, x + w, y + 1, 0xFF505860);
		g.fill(x, y, kx, y + 1, 0xFFB0B8C0);
		g.fill(normal, y - 2, normal + 1, y + 3, 0xFF707880);
		g.fill(kx - 1, y - 4, kx + 2, y + 5, 0xFFE8E8E8);
	}

	void button(GuiGraphicsExtractor g, int x, int y, int w, String label, Runnable action) {
		button(g, x, y, w, label, action, "");
	}

	void button(GuiGraphicsExtractor g, int x, int y, int w, String label, Runnable action, String tip) {
		boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 16;
		g.fill(x - 1, y - 1, x + w + 1, y + 17, 0xFF3A4450);
		g.fill(x, y, x + w, y + 16, hover ? 0xFF2C3A48 : C_ROW);
		g.centeredText(font, label, x + w / 2, y + 4, C_TEXT);
		buttons.add(new Btn(x, y, w, 16, action, null, tip));
	}

	/** Beside the panel when there's room, else under the row (or over it): never on the row itself. */
	private void drawTooltip(GuiGraphicsExtractor g, String text, Btn over, int panelRight) {
		int room = this.width - panelRight - 16;
		boolean beside = room >= 110;
		List<String> lines = wrap(text, beside ? Math.min(180, room) : 220);
		int w = 0, h = lines.size() * 10 + 1;
		for (String l : lines) w = Math.max(w, font.width(l));
		int x = beside ? panelRight + 8 : over.x() + 4;
		int y = beside ? over.y() + 2 : over.y() + over.h() + 5;
		if (!beside && y + h > this.height - 2) y = over.y() - h - 4;
		x = Math.max(4, Math.min(x, this.width - w - 5));
		y = Math.max(4, Math.min(y, this.height - h - 2));
		g.fill(x - 4, y - 4, x + w + 4, y + h + 2, 0xFF3A4450);
		g.fill(x - 3, y - 3, x + w + 3, y + h + 1, 0xF8101010);
		for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x, y + i * 10, C_TEXT);
	}


	List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() > 0 && font.width(line + " " + word) > width) {
				out.add(line.toString());
				line = new StringBuilder();
			}
			if (line.length() > 0) line.append(' ');
			line.append(word);
		}
		if (line.length() > 0) out.add(line.toString());
		return out;
	}

	// =================================================================== input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (barX >= 0 && event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.x() >= barX - 4 && event.x() <= barX + barW + 4
				&& event.y() >= barY - 6 && event.y() <= barY + 7) {
			dragging = true;
			settings = settings.withSpeed(speedAt(event.x()));
			return true;
		}
		for (Btn b : buttons) {
			if (b.contains(event.x(), event.y())) {
				if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && b.left() != null) b.left().run();
				else if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && b.right() != null) b.right().run();
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging) {
			dragging = false;
			settings = settings.withSpeed(speedAt(event.x()));
			set(settings);
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) {
			onClose();
			return true;
		}
		if (key == InputConstants.KEY_RETURN) {
			start();
			return true;
		}
		return super.keyPressed(event);
	}
}
