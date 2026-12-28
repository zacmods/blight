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

	private static double baseY() {
		return ClientMatch.view != null ? ClientMatch.view.baseY : 70;
	}

	/** Ground level under the focus, eased so the camera glides over hills instead of jumping. */
	private static double groundSmoothed = Double.NaN;
	/** How much of the full camera arm is clear of terrain (0..1), eased the same way. */
	private static double armSmoothed = 1.0;

	/** Ground level the camera is working from (for flat-plane picking such as the fog overlay). */
	public static double groundLevel() {
		return groundY();
	}

	private static double groundY() {
		return Double.isNaN(groundSmoothed) ? baseY() : groundSmoothed;
	}

	/** Where the last tick put the camera, and how often something else had moved it since (the two-player test reads this). */
	private static Vec3 applied;
	static int knocked;

	/** Top of the solid ground (leaves don't count: the see-through canopy handles those). */
	private static double terrainTop(ClientLevel level, double x, double z) {
		int h = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
		return h <= level.getMinY() + 1 ? groundY() : h; // not loaded yet: stay at the height we have, or the view bobs while a slow computer loads
	}

	private static Vec3 fullEye(double ground) {
		double back = height / Math.tan(Math.toRadians(PITCH));
		Vec3 up = screenUp();
		return new Vec3(focusX - up.x * back, ground + height, focusZ - up.z * back);
	}

	/** Where the eye goes for the current focus. */
	public static Vec3 eyeTarget() {
		double ground = groundY();
		Vec3 focus = new Vec3(focusX, ground, focusZ);
		return focus.add(fullEye(ground).subtract(focus).scale(armSmoothed));
	}

	/**
	 * Follows the terrain: the camera height is measured from the ground under the focus, and if a ridge stands
	 * between the camera and the focus the camera arm shortens (like a third-person camera) so it never ends up
	 * inside a mountain.
	 */
	private static void followTerrain(ClientLevel level) {
		if (Double.isNaN(groundSmoothed) && level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(focusX), (int) Math.floor(focusZ)) <= level.getMinY() + 1) return;
		double sum = 0;
		int n = 0;
		for (int dx = -4; dx <= 4; dx += 4) {
			for (int dz = -4; dz <= 4; dz += 4) {
				sum += terrainTop(level, focusX + dx, focusZ + dz);
				n++;
			}
		}
		double target = sum / n;
		groundSmoothed = Double.isNaN(groundSmoothed) || Math.abs(target - groundSmoothed) > 60 || sentAway() ? target
				: groundSmoothed + (target - groundSmoothed) * 0.2;

		Vec3 focus = new Vec3(focusX, groundSmoothed, focusZ);
		Vec3 arm = fullEye(groundSmoothed).subtract(focus);
		double len = arm.length();
		double allowed = 1.0;
		for (int i = 4; i <= 20; i++) {
			double t = i / 20.0;
			Vec3 p = focus.add(arm.scale(t));
			if (p.y < terrainTop(level, p.x, p.z) + 1.5) allowed = Math.min(allowed, t - 0.1);
		}
		allowed = Math.max(Math.min(1.0, 8.0 / Math.max(1, len)), allowed);
		// pull in quickly when something gets in the way, ease back out slowly
		armSmoothed += (allowed - armSmoothed) * (allowed < armSmoothed ? 0.5 : 0.1);
	}

	private static double lastFocusX = Double.NaN, lastFocusZ;

	/** The view was sent somewhere else (minimap, alert): start there at the right height instead of gliding to it. */
	private static boolean sentAway() {
		boolean far = Math.hypot(focusX - lastFocusX, focusZ - lastFocusZ) > 24;
		lastFocusX = focusX;
		lastFocusZ = focusZ;
		return far;
	}

	/** Called every client tick while the commander view is open. */
	public static void apply(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) return;
		if (mc.level != null) followTerrain(mc.level);
		Vec3 eye = eyeTarget();
		if (mc.level != null) {
			// never below the ground right under the camera
			double floor = terrainTop(mc.level, eye.x, eye.z) + 2;
			if (eye.y < floor) eye = new Vec3(eye.x, floor, eye.z);
		}
		double eyeHeight = player.getEyeHeight();
		if (applied != null && player.position().distanceTo(applied) > 0.5) knocked++;
		player.setPos(eye.x, eye.y - eyeHeight, eye.z);
		applied = player.position();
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
		double px = b.eye().x, py = b.eye().y, pz = b.eye().z;
		double sx2 = dir.x * 0.2, sy2 = dir.y * 0.2, sz2 = dir.z * 0.2;
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		int minY = level.getMinY();
		for (int i = 0; i < 2400; i++) {
			px += sx2;
			py += sy2;
			pz += sz2;
			m.set(Math.floor(px), Math.floor(py), Math.floor(pz));
			BlockState s = level.getBlockState(m);
			// clicks go straight through tree canopies
			if (!s.isAir() && !s.is(net.minecraft.tags.BlockTags.LEAVES)) {
				return new Vec3(px, Math.floor(py) + 1, pz);
			}
			if (py < minY) break;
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
