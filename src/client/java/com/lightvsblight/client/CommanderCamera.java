package com.lightvsblight.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The commander's eye in the sky. We fly the (spectator) player to where the camera should be and point it down,
 * then do our own projection maths so clicks and overlays line up with what's rendered.
 */
public final class CommanderCamera {
	private CommanderCamera() {}

	public static final float PITCH = 58f;
	public static final double MIN_HEIGHT = 10;
	public static final double MAX_HEIGHT = 70;

	public static double focusX;
	public static double focusZ;
	public static double height = 32;
	public static int yawIndex = 0;
	/** Manual FOV correction ([ and ] keys) in case picking drifts from what's drawn. */
	public static double fovFix = 1.0;
	public static float lastPartialTick = 1f;

	public static float yaw() {
		// yaw 180 = looking north, so "up" on screen is north by default
		return 180f + yawIndex * 90f;
	}

	public static void rotate(int dir) {
		yawIndex = Math.floorMod(yawIndex + dir, 4);
	}

	public static void focus(double x, double z) {
		focusX = x;
		focusZ = z;
	}

	/** Horizontal unit vector pointing "up" the screen. */
	public static Vec3 screenUp() {
		Vec3 f = Vec3.directionFromRotation(0, yaw());
		return new Vec3(f.x, 0, f.z).normalize();
	}

	/** Horizontal unit vector pointing "right" on the screen. */
	public static Vec3 screenRight() {
		Vec3 up = screenUp();
		return new Vec3(-up.z, 0, up.x);
	}

	public static void pan(double right, double up) {
		Vec3 r = screenRight();
		Vec3 u = screenUp();
		focusX += r.x * right + u.x * up;
		focusZ += r.z * right + u.z * up;
		if (ClientMatch.view != null) {
			int min = 0, max = ClientMatch.view.arenaSize;
			focusX = Math.max(ClientMatch.view.arenaMinX + min, Math.min(ClientMatch.view.arenaMinX + max, focusX));
			focusZ = Math.max(ClientMatch.view.arenaMinZ + min, Math.min(ClientMatch.view.arenaMinZ + max, focusZ));
		}
	}

	public static void zoom(double amount) {
		height = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height + amount));
	}

	private static double groundY() {
		return ClientMatch.view != null ? ClientMatch.view.baseY : 70;
	}

	/** Where the eye goes for the current focus. */
	public static Vec3 eyeTarget() {
		double pitchRad = Math.toRadians(PITCH);
		double back = height / Math.tan(pitchRad);
		Vec3 up = screenUp();
		return new Vec3(focusX - up.x * back, groundY() + height, focusZ - up.z * back);
	}

	/** Called every client tick while the commander view is open. */
	public static void apply(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) return;
		Vec3 eye = eyeTarget();
		double eyeHeight = player.getEyeHeight();
		player.setPos(eye.x, eye.y - eyeHeight, eye.z);
		player.setDeltaMovement(Vec3.ZERO);
		player.setYRot(yaw());
		player.setXRot(PITCH);
		player.yRotO = yaw();
		player.xRotO = PITCH;
		player.setYHeadRot(yaw());
	}

	// ---------------------------------------------------------------- projection

	private static double verticalFov(Minecraft mc) {
		double fov = mc.options.fov().get();
		double effect = mc.options.fovEffectScale().get();
		// Flying spectators get a 10% FOV boost from vanilla, scaled by the FOV-effects slider.
		return fov * (1.0 + 0.1 * effect) * fovFix;
	}

	public record Basis(Vec3 eye, Vec3 forward, Vec3 right, Vec3 up, double tanHalf, double aspect) {}

	public static Basis basis(Minecraft mc, int screenW, int screenH) {
		LocalPlayer player = mc.player;
		Vec3 eye = player.getEyePosition(lastPartialTick);
		Vec3 f = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
		Vec3 worldUp = new Vec3(0, 1, 0);
		Vec3 r = f.cross(worldUp).normalize();
		Vec3 u = r.cross(f).normalize();
		double tanHalf = Math.tan(Math.toRadians(verticalFov(mc)) / 2.0);
		return new Basis(eye, f, r, u, tanHalf, screenW / (double) screenH);
	}

	/** World point -> screen point (GUI pixels). Returns null when the point is behind the camera. */
	public static double[] project(Basis b, Vec3 p, int screenW, int screenH) {
		Vec3 v = p.subtract(b.eye());
		double z = v.dot(b.forward());
		if (z <= 0.05) return null;
		double x = v.dot(b.right());
		double y = v.dot(b.up());
		double ndcX = x / (z * b.tanHalf() * b.aspect());
		double ndcY = y / (z * b.tanHalf());
		return new double[]{(ndcX + 1) / 2.0 * screenW, (1 - ndcY) / 2.0 * screenH, z};
	}

	/** Screen point -> world ray direction. */
	public static Vec3 ray(Basis b, double sx, double sy, int screenW, int screenH) {
		double ndcX = sx / screenW * 2 - 1;
		double ndcY = 1 - sy / screenH * 2;
		return b.forward()
				.add(b.right().scale(ndcX * b.tanHalf() * b.aspect()))
				.add(b.up().scale(ndcY * b.tanHalf()))
				.normalize();
	}

	/** March the ray through the client world until it hits a block. */
	public static Vec3 pickGround(Minecraft mc, Basis b, double sx, double sy, int screenW, int screenH) {
		ClientLevel level = mc.level;
		if (level == null) return null;
		Vec3 dir = ray(b, sx, sy, screenW, screenH);
		Vec3 p = b.eye();
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		for (int i = 0; i < 2400; i++) {
			p = p.add(dir.scale(0.2));
			m.set(Math.floor(p.x), Math.floor(p.y), Math.floor(p.z));
			BlockState s = level.getBlockState(m);
			// clicks go straight through tree canopies
			if (!s.isAir() && !s.is(net.minecraft.tags.BlockTags.LEAVES)) {
				return new Vec3(p.x, Math.floor(p.y) + 1, p.z);
			}
			if (p.y < level.getMinY()) break;
		}
		// Fall back to the base height plane.
		double gy = groundY();
		if (Math.abs(dir.y) > 1e-4) {
			double t = (gy - b.eye().y) / dir.y;
			if (t > 0) return b.eye().add(dir.scale(t));
		}
		return null;
	}
}
