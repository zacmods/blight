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
	private static final int C_TEXT = 0xFFE8E8E8;
	private static final int C_DIM = 0xFF8A9098;
	private static final int C_WARN = 0xFFE8B84A;
	private static final int C_CRYSTAL = 0xFFB67CFF;
	private static final int C_ROW = 0xFF1A2026;
	private static final int C_ROW_HOVER = 0xE0202830;

	private record Btn(int x, int y, int w, int h, Runnable left, Runnable right, String tip) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Btn> buttons = new ArrayList<>();
	private MatchSettings settings;
	private int mouseX, mouseY;
	private String message = "";

	public SkirmishScreen() {
		super(Component.literal("Skirmish"));
		settings = MatchSettings.decode(Settings.skirmish);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(null);
	}

	private void set(MatchSettings s) {
		settings = s;
		Settings.skirmish = s.encode();
		Settings.save();
	}

	private static <E extends Enum<E>> E cycle(E e, int dir) {
		E[] all = e.getDeclaringClass().getEnumConstants();
		return all[Math.floorMod(e.ordinal() + dir, all.length)];
	}

	private void cycleSide(int dir) {
		set(settings.withSide(cycle(settings.side(), dir)));
	}

	private void cycleDifficulty(int dir) {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), cycle(s.difficulty(), dir), s.dayLength(), s.startShards(), s.fog(), s.forests()));
	}

	private void cycleDay(int dir) {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), s.difficulty(), cycle(s.dayLength(), dir), s.startShards(), s.fog(), s.forests()));
	}

	private void cycleShards(int dir) {
		MatchSettings s = settings;
		int[] c = MatchSettings.SHARD_CHOICES;
		int i = 0;
		for (int k = 0; k < c.length; k++) if (c[k] == s.startShards()) i = k;
		set(new MatchSettings(s.side(), s.difficulty(), s.dayLength(), c[Math.floorMod(i + dir, c.length)], s.fog(), s.forests()));
	}

	private void toggleFog() {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), s.difficulty(), s.dayLength(), s.startShards(), !s.fog(), s.forests()));
	}

	private void cycleForests(int dir) {
		MatchSettings s = settings;
		set(new MatchSettings(s.side(), s.difficulty(), s.dayLength(), s.startShards(), s.fog(), cycle(s.forests(), dir)));
	}

	private void start() {
		if (!ClientPlayNetworking.canSend(Net.ActionPayload.TYPE)) {
			message = "This server doesn't have Light vs. Blight installed.";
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
		int h = 184 + info.size() * 10 + (message.isEmpty() ? 0 : 14);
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
		row(g, rx, ry, rw, "Play as", "The " + side.displayName, side.color, () -> cycleSide(1), () -> cycleSide(-1),
				side == Side.HEARTH ? "The Hearth: villagers, golems and light. Strong walls, few expensive units."
						: "The Blight: hostile mobs and creep. Many cheap units that heal on their creep.");
		ry += 16;
		Difficulty d = settings.difficulty();
		row(g, rx, ry, rw, "AI difficulty", d.label, d == Difficulty.EASY ? 0xFF5BD16A : d == Difficulty.HARD ? 0xFFE0524A : C_TEXT,
				() -> cycleDifficulty(1), () -> cycleDifficulty(-1), "How hard the AI plays. Left-click for the next choice, right-click for the previous one.");
		ry += 16;
		DayLength day = settings.dayLength();
		row(g, rx, ry, rw, "Day and night", day.label, C_TEXT, () -> cycleDay(1), () -> cycleDay(-1),
				"How fast the match's day/night cycle runs. The Hearth is stronger by day, the Blight by night.");
		ry += 16;
		row(g, rx, ry, rw, "Starting Starshard", "✦ " + settings.startShards(), C_CRYSTAL, () -> cycleShards(1), () -> cycleShards(-1),
				"What both sides start with.");
		ry += 16;
		row(g, rx, ry, rw, "Fog of war", settings.fog() ? "On" : "Off", C_TEXT, this::toggleFog, this::toggleFog,
				"With fog on, each side only sees around its own units and buildings. The AI always sees everything.");
		ry += 16;
		row(g, rx, ry, rw, "Forests", settings.forests().label, C_TEXT, () -> cycleForests(1), () -> cycleForests(-1),
				settings.forests().description + " Trees block the view from above and slow armies down.");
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
		button(g, cx - 104, ry, 100, "Start", this::start);
		button(g, cx + 4, ry, 100, "Cancel", this::onClose);
		ry += 22;
		g.centeredText(font, "Click a setting to change it (right-click goes back)", cx, ry, 0xFF5A6068);

		for (Btn b : buttons) {
			if (b.contains(mx, my) && b.tip() != null && !b.tip().isEmpty()) {
				drawTooltip(g, b.tip(), mx, my);
				break;
			}
		}
	}

	private void row(GuiGraphicsExtractor g, int x, int y, int w, String label, String value, int valueColor, Runnable left, Runnable right,
			String tip) {
		boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 13;
		g.fill(x, y, x + w, y + 13, hover ? C_ROW_HOVER : C_ROW);
		g.text(font, label, x + 4, y + 3, C_DIM);
		String shown = "‹ " + value + " ›";
		g.text(font, shown, x + w - 4 - font.width(shown), y + 3, valueColor);
		buttons.add(new Btn(x, y, w, 13, left, right, tip));
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, Runnable action) {
		boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 16;
		g.fill(x - 1, y - 1, x + w + 1, y + 17, 0xFF3A4450);
		g.fill(x, y, x + w, y + 16, hover ? 0xFF2C3A48 : C_ROW);
		g.centeredText(font, label, x + w / 2, y + 4, C_TEXT);
		buttons.add(new Btn(x, y, w, 16, action, null, ""));
	}

	private void drawTooltip(GuiGraphicsExtractor g, String text, int mx, int my) {
		List<String> lines = wrap(text, 180);
		int w = 0;
		for (String l : lines) w = Math.max(w, font.width(l));
		int x = Math.min(this.width - w - 4, mx + 12), y = Math.max(2, my - 4);
		g.fill(x - 3, y - 3, x + w + 3, y + lines.size() * 10 + 1, 0xF0101010);
		for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x, y + i * 10, C_TEXT);
	}

	private List<String> wrap(String text, int width) {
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
