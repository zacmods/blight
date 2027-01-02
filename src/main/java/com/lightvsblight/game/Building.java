package com.lightvsblight.game;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class Building {
	/** Ticks the visible "rising" animation takes after a structure is placed. */
	public static final int RISE_TICKS = 80;
	/** Self-test buildings the AI neither defends nor counts on. */
	public boolean testOnly;
	/** Lab knob super.charge: seconds a superweapon takes to charge (240 until v0.43: whoever fired first won nearly nine games in ten). */
	public static final int SUPER_CHARGE_TICKS = 20 * (int) Tune.f("super.charge", 360f);

	public final int id;
	public final BuildingType type;
	public final Faction faction;
	/** Minimum corner, at floor level. */
	public final BlockPos origin;
	public List<Structures.Placement> template;
	/** Restyling after a level-up: next template index to swap to the new look, or -1. */
	public int restyleAt = -1;
	/** Portal frame: the tick it relights, or -1. */
	public int relightAt = -1;
	/** Portal Breach (Nether power): match tick when this temporary portal closes; -1 for an ordinary building. */
	public int breachUntil = -1;
	/** A breach lets one unit through at a time: the next may step out at this tick. */
	public int nextStepAt;
	public final int height;
	public int placed;
	public float hp;
	public boolean complete;
	public boolean destroyed;
	/** Hearth: connected to the grid with enough power. Blight: fed by creep. */
	public boolean active = true;
	public final Deque<UnitType> queue = new ArrayDeque<>();
	public float queueProgress;
	public Research researching;
	public float researchProgress;
	public Vec3 rally;
	public int charge;
	public int attackCooldown;
	/** Graveyard: ticks towards its next free zombie. */
	public int restlessTicks;
	public int lastHurtTick = -1000;
	/** Being repaired for Starshard (any faction), and the part of a Starshard owed so far. */
	public boolean repairing;
	public float repairOwed;

	/** What a full repair, from nothing, would cost: 30% of the price (main buildings have none, so 1500 stands in). */
	public static final float REPAIR_PRICE = 0.3f;
	/** Health a second, halved for 5 seconds after a hit. An Engineer does 28, for free. */
	public static final float REPAIR_RATE = Tune.f("repair.rate", 18f);

	public boolean canRepair() {
		return complete && !destroyed && breachUntil < 0 && type != BuildingType.PORTAL_FRAME && hp < maxHp() - 0.5f;
	}

	/** Shared with the client's button: Starshard to mend this much of a building. */
	public static int repairCost(BuildingType t, float hp, float maxHp) {
		return Math.max(1, Math.round((t.cost > 0 ? t.cost : 1500) * REPAIR_PRICE * (maxHp - hp) / maxHp));
	}
	/** Tap only: Greedy Roots switched on. */
	public boolean greedy;
	/** Gate only: currently barred shut. */
	public boolean gateClosed;
	/** Locked gates stay shut even for your own units. */
	public boolean gateLocked;

	public Building(int id, BuildingType type, Faction faction, BlockPos origin) {
		this.id = id;
		this.type = type;
		this.faction = faction;
		this.origin = origin;
		this.template = Structures.template(type, faction.side, faction.level);
		int h = 0;
		for (Structures.Placement p : template) h = Math.max(h, p.dy());
		this.height = h;
		this.hp = maxHp() * 0.15f;
	}

	public int minX() { return origin.getX(); }
	public int minZ() { return origin.getZ(); }
	public int maxX() { return origin.getX() + type.sizeX - 1; }
	public int maxZ() { return origin.getZ() + type.sizeZ - 1; }
	public int minY() { return origin.getY(); }
	public int maxY() { return origin.getY() + height; }

	public double centerX() { return origin.getX() + type.sizeX / 2.0; }
	public double centerZ() { return origin.getZ() + type.sizeZ / 2.0; }

	public Vec3 center() {
		return new Vec3(centerX(), origin.getY() + 1, centerZ());
	}

	public Vec3 top() {
		return new Vec3(centerX(), origin.getY() + height + 1, centerZ());
	}

	/** Where trained units walk out: the middle of the front (+z) side. */
	public Vec3 door() {
		return new Vec3(centerX(), origin.getY() + 1, maxZ() + 1.5);
	}

	public boolean containsColumn(int x, int z, int margin) {
		return x >= minX() - margin && x <= maxX() + margin && z >= minZ() - margin && z <= maxZ() + margin;
	}

	/** Horizontal distance from a point to the footprint (0 if inside). */
	public double distanceTo(Vec3 p) {
		double dx = Math.max(Math.max(minX() - p.x, 0), p.x - (maxX() + 1));
		double dz = Math.max(Math.max(minZ() - p.z, 0), p.z - (maxZ() + 1));
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** Nearest point on the footprint edge to p (for walking up to it). */
	public Vec3 approachPoint(Vec3 p) {
		double x = Math.max(minX() - 1.0, Math.min(maxX() + 2.0, p.x));
		double z = Math.max(minZ() - 1.0, Math.min(maxZ() + 2.0, p.z));
		return new Vec3(x, origin.getY() + 1, z);
	}

	/** Buildings are this much tougher than their listed health, and gain this share more with every level (v0.35: a middling attack took a whole base). */
	public static final float TOUGH = Tune.f("bld.tough", 1.7f), TOUGH_LEVEL = Tune.f("bld.level", 0.15f);

	public float maxHp() {
		if (type.isWall() && faction.side == Side.HEARTH) return Tech.wallHp(type, faction.level);
		float hp = type.maxHp;
		if (!type.isWall()) hp *= TOUGH * (1f + TOUGH_LEVEL * faction.level);
		if (type == BuildingType.PORTAL && faction.research.contains(Research.PORTAL_ANCHORS)) return hp * 1.5f;
		if (faction.research.contains(Research.MASONRY) || faction.research.contains(Research.BONE_CARAPACE) || faction.research.contains(Research.BLACKSTONE)) hp *= 1.3f;
		return hp;
	}

	/** Swap to the faction's current look, a few blocks a tick (called every tick until done). */
	public void tickRestyle(ServerLevel level) {
		if (restyleAt < 0) return;
		int done = 0;
		while (restyleAt < placed && restyleAt < template.size() && done < 6) {
			Structures.Placement p = template.get(restyleAt++);
			net.minecraft.core.BlockPos pos = origin.offset(p.dx(), p.dy(), p.dz());
			if (level.getBlockState(pos) != p.state()) {
				level.setBlock(pos, p.state(), 2);
				done++;
				if (done == 1 && level.getGameTime() % 4 == 0) {
					Fx.burst(level, faction.side == Side.HEARTH ? ParticleTypes.WAX_ON : ParticleTypes.SCULK_SOUL, Vec3.atCenterOf(pos), 2, 0.3, 0.02);
				}
			}
		}
		if (restyleAt >= placed || restyleAt >= template.size()) restyleAt = -1;
	}

	/** Advance the rising animation. Returns true on the tick it finishes. */
	public boolean tickRise(ServerLevel level) {
		if (complete) return false;
		int perTick = Math.max(1, (int) Math.ceil(template.size() / (double) RISE_TICKS));
		for (int i = 0; i < perTick && placed < template.size(); i++, placed++) {
			Structures.Placement p = template.get(placed);
			level.setBlock(origin.offset(p.dx(), p.dy(), p.dz()), p.state(), 3);
		}
		hp = Math.min(maxHp(), hp + maxHp() * 0.85f / RISE_TICKS);
		if (level.getGameTime() % 5 == 0) {
			Vec3 c = center().add(0, placed / (double) Math.max(1, template.size()) * height, 0);
			Fx.burst(level, faction.side == Side.HEARTH ? ParticleTypes.CLOUD : ParticleTypes.SCULK_SOUL, c, 3, type.sizeX / 3.0, 0.02);
		}
		if (placed >= template.size()) {
			complete = true;
			hp = Math.max(hp, maxHp());
			Fx.sound(level, center(), faction.side == Side.HEARTH ? SoundEvents.ANVIL_USE : SoundEvents.SCULK_CATALYST_BLOOM, 2.5f, 1.0f);
			return true;
		}
		return false;
	}

	/** Replace the building with rubble. */
	public void demolish(ServerLevel level) {
		for (int i = template.size() - 1; i >= 0; i--) {
			Structures.Placement p = template.get(i);
			BlockPos pos = origin.offset(p.dx(), p.dy(), p.dz());
			if (p.dy() == 0) {
				// gravel over a frozen lake fell through and left a water hole in the breach
				level.setBlock(pos, (level.getRandom().nextBoolean() && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() ? Blocks.GRAVEL : Blocks.COARSE_DIRT).defaultBlockState(), 3);
			} else if (p.dy() == 1 && !type.isWall() && level.getRandom().nextInt(4) == 0) { // a lump in a breach stops big units
				level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 3);
			} else {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		Fx.burst(level, ParticleTypes.EXPLOSION_EMITTER, center().add(0, 1, 0), 1, 0, 0);
		Fx.burst(level, ParticleTypes.LARGE_SMOKE, center().add(0, 2, 0), 40, type.sizeX / 2.5, 0.05);
		Fx.sound(level, center(), SoundEvents.GENERIC_EXPLODE.value(), 4.0f, 0.8f);
	}
}
