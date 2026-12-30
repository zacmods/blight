package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.lightvsblight.LightVsBlight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Neutral sites on the battlefield, claimed by holding the ground: stand your units there with none of the enemy's
 * around until the bar fills.
 * <ul>
 * <li>Villages: the Hearth recruits them, the Blight infects them. Either way they pay Starshard and send volunteers
 * (Militia or zombies) who defend them; a Hearth village also gives light. Curing an infected village takes a Cleric.</li>
 * <li>Pillager outposts (v0.15): the raiders keep to themselves until someone attacks them. The Hearth (and later the
 * Nether) talks to them by walking up, then hires bands for a few minutes at a time and sends them at a target. Attack
 * them instead and their fighters defend the place; beat them all and their Starshard is yours. The Blight doesn't
 * bargain: holding the ground consumes the outpost and takes the Starshard.</li>
 * <li>Beast Dens (v0.38; wolf dens before): whoever holds one gets an animal of its own kind every so often: wolves for
 * the Hearth, spiders for the Blight, hoglins for the Gilded. No Starshard, and nothing is used up: the other side takes
 * the den by holding the ground and it makes theirs instead.</li>
 * </ul>
 */
public class Sites {
	public enum Kind {
		VILLAGE("Village", 10, 20),
		OUTPOST("Pillager Outpost", 7, 12),
		DEN("Beast Den", 6, 8);

		public final String label;
		/** Units within this many blocks of the centre hold the site. */
		public final double radius;
		/** Seconds of holding it takes to claim the site (with one unit; more go faster). */
		public final int seconds;

		Kind(String label, double radius, int seconds) {
			this.label = label;
			this.radius = radius;
			this.seconds = seconds;
		}
	}

	public static final double VILLAGE_INCOME = 1.0; // Starshard per second
	public static final int VILLAGE_VOLUNTEERS = 3;
	public static final int VOLUNTEER_SECONDS = 45;
	/** Lab knob: 0 = dens give nothing and the AI leaves them alone. */
	public static final boolean DENS = Tune.f("den.on", 1f) > 0;
	public static final int OUTPOST_LOOT = 500;
	/** The Blight can't hire, so consuming an outpost pays it more (Zac, v0.37). */
	public static final int OUTPOST_FEAST = (int) Tune.f("outpost.feast", 1000f);
	/** Walking this close to an outpost opens talks with the raiders. */
	public static final double CONTACT_RANGE = 16;
	public static final int MERC_SECONDS = 180;

	/** Mercenary bands an outpost holder can hire. */
	public enum Band {
		PILLAGERS("Pillagers", UnitType.PILLAGER, 3, 375, 120),
		VINDICATORS("Vindicators", UnitType.VINDICATOR, 2, 450, 180),
		RAVAGER("Ravager", UnitType.RAVAGER, 1, 900, 300);

		public final String label;
		public final UnitType type;
		public final int count;
		public final int cost;
		/** Seconds before the same side can hire this band again (v0.37). */
		public final int wait;

		Band(String label, UnitType type, int count, int cost, int wait) {
			this.label = label;
			this.type = type;
			this.count = count;
			this.cost = Tune.cost(cost, name(), "MERCS", "mercs");
			this.wait = Math.round(wait * Tune.f("merc.wait", 1f));
		}

		public String waitText() {
			return wait % 60 == 0 ? wait / 60 + " minutes" : wait + " seconds";
		}

		public int pop() {
			return type.pop * count;
		}
	}

	/** What a Beast Den makes for the side that holds it. */
	public static UnitType denAnimal(Side side) {
		return side == Side.HEARTH ? UnitType.WOLF : side == Side.BLIGHT ? UnitType.SPIDER : UnitType.HOGLIN;
	}

	/** Seconds between animals: a hoglin is worth more than two wolves, so it takes that much longer. Spiders win the fewest fights, so they come quicker. */
	public static int denSeconds(Side side) {
		return Math.round((side == Side.NETHER ? 140 : side == Side.BLIGHT ? 40 : 60) * Tune.f("den.wait", 1f) * Tune.f(side + ".den", 1f));
	}

	/** How many of its animals a den has room for: only those waiting at it count. */
	public static int denMax(Side side) {
		return (int) Tune.f(side + ".denmax", side == Side.NETHER ? 2 : side == Side.BLIGHT ? 4 : 3);
	}

	public static final class Site {
		public final int index;
		public final Kind kind;
		/** The ground block at the site's centre (the bell, the tower, the den). */
		public BlockPos center;
		/** Who holds it; null while unclaimed. */
		public Side owner;
		/** The side currently taking it, and how many seconds of holding it has. */
		public Side capturing;
		public double progress;
		public boolean contested;
		/** Outpost guards (neutral units). */
		public final List<Unit> guards = new ArrayList<>();
		/** The units a village or den has given its holder and that are still alive. */
		public final List<Unit> volunteers = new ArrayList<>();
		public int nextVolunteerTick;
		/** Den: animals made since it last changed hands (self-test). */
		public int made;
		/** Outpost: all guards are gone. */
		public boolean cleared;
		final List<Mob> decor = new ArrayList<>();
		BlockPos flag;
		BlockPos chest;
		/** Den: the floor in the middle of the hollow. */
		BlockPos den;
		/** Footprints of the site's structures (minX, minZ, maxX, maxZ), kept free of buildings and creep. */
		final List<int[]> footprints = new ArrayList<>();
		boolean clericHintGiven;
		/** Outpost: sides that have talked to the raiders (can hire), and sides they're fighting (attacked them). */
		public final java.util.EnumSet<Side> contacted = java.util.EnumSet.noneOf(Side.class);
		public final java.util.EnumSet<Side> provoked = java.util.EnumSet.noneOf(Side.class);
		/** Outpost: who destroyed or consumed it (it is a ruin from then on). */
		public Side ruinedBy;

		Site(int index, Kind kind, BlockPos center) {
			this.index = index;
			this.kind = kind;
			this.center = center;
		}

		public Vec3 pos() {
			return Vec3.atBottomCenterOf(center.above());
		}

		public double distanceTo(Vec3 p) {
			return Math.hypot(p.x - (center.getX() + 0.5), p.z - (center.getZ() + 0.5));
		}

		public String label() {
			return kind.label;
		}
	}

	private final Match match;
	public final List<Site> list = new ArrayList<>();
	private final Set<Integer> decorIds = new HashSet<>();
	/** Times any site changed hands (self-test). */
	public int captures;
	/** Mercenary bands hired (self-test). */
	public int hires;
	/** Animals the Beast Dens have given each side. */
	public final java.util.EnumMap<Side, Integer> animals = new java.util.EnumMap<>(Side.class);
	/** Units the villages have given each side. */
	public final java.util.EnumMap<Side, Integer> volunteers = new java.util.EnumMap<>(Side.class);

	public Sites(Match match) {
		this.match = match;
	}

	public boolean isDecor(Entity e) {
		return decorIds.contains(e.getId());
	}

	/** True inside a site's structures (plus a block around them): no buildings, no creep there. */
	public boolean protects(int x, int z) {
		for (Site s : list) {
			for (int[] f : s.footprints) {
				if (x >= f[0] - 1 && x <= f[2] + 1 && z >= f[1] - 1 && z <= f[3] + 1) return true;
			}
		}
		return false;
	}

	/** True if a building's footprint would overlap a site's structures. */
	public boolean overlaps(int minX, int minZ, int maxX, int maxZ) {
		for (Site s : list) {
			for (int[] f : s.footprints) {
				if (maxX >= f[0] - 2 && minX <= f[2] + 2 && maxZ >= f[1] - 2 && minZ <= f[3] + 2) return true;
			}
		}
		return false;
	}

	/** An outpost still standing that this side has talked to and not attacked: it sells mercenaries. */
	public Site outpostFor(Faction f, Vec3 near) {
		if (f.side == Side.BLIGHT || f.side == Side.NEUTRAL) return null;
		Site best = null;
		for (Site s : list) {
			if (s.kind != Kind.OUTPOST || s.cleared || !s.contacted.contains(f.side) || s.provoked.contains(f.side)) continue;
			if (best == null || near != null && s.distanceTo(near) < best.distanceTo(near)) best = s;
		}
		return best;
	}

	/** Nether units near a village or den the Nether holds don't turn zombified. */
	public boolean sheltered(Faction f, Vec3 p) {
		for (Site s : list) {
			if (s.kind != Kind.OUTPOST && s.owner == f.side && s.distanceTo(p) <= s.kind.radius + 4) return true;
		}
		return false;
	}

	/** When each side can hire each band again (match ticks). */
	private final java.util.EnumMap<Side, int[]> hireAgain = new java.util.EnumMap<>(Side.class);

	public int hireWait(Faction f, Band band) {
		int[] at = hireAgain.get(f.side);
		return at == null ? 0 : Math.max(0, (at[band.ordinal()] - match.tick + 19) / 20);
	}

	public boolean canHire(Faction f) {
		return outpostFor(f, null) != null;
	}

	/** The raiders turn on a side that hurt one of them. */
	public void provoke(Site s, Faction by) {
		if (s.cleared || by.side == Side.NEUTRAL || !s.provoked.add(by.side)) return;
		match.announce(by, "You attacked the pillagers: their fighters defend the outpost, and they won't deal with you now", "event.raid.horn");
		Fx.sound(match.level, s.pos(), SoundEvents.RAID_HORN.value(), 3f, 1.1f);
		for (Unit g : s.guards) if (g.alive()) g.anchor = s.pos();
		LightVsBlight.LOGGER.info("LVB AI: {} provoked outpost {}", by.side, s.index);
	}

	public int heldBy(Side side, Kind kind) {
		int n = 0;
		for (Site s : list) if (s.kind == kind && s.owner == side) n++;
		return n;
	}

	// =================================================================== building the sites

	public Site add(Kind kind, int x, int z) {
		BlockPos c = new BlockPos(x, match.groundBlockY(x, z), z);
		Site s = new Site(list.size(), kind, c);
		list.add(s);
		switch (kind) {
			case VILLAGE -> buildVillage(s);
			case OUTPOST -> buildOutpost(s);
			case DEN -> buildDen(s);
		}
		LightVsBlight.LOGGER.info("LVB AI: site {} {} at {},{} (arena coords), y={}", s.index, kind, x - match.x0, z - match.z0, s.center.getY());
		return s;
	}

	/** Spawns the outpost guards (after the board survey, so they stand on reachable ground). */
	public void populate() {
		for (Site s : list) {
			if (s.kind == Kind.OUTPOST) {
				UnitType[] crew = {UnitType.PILLAGER, UnitType.PILLAGER, UnitType.PILLAGER, UnitType.VINDICATOR, UnitType.VINDICATOR};
				for (int i = 0; i < crew.length; i++) {
					double a = i * Math.PI * 2 / crew.length + 0.4;
					Unit u = match.spawnUnit(match.neutral, crew[i], s.pos().add(Math.cos(a) * 4, 0, Math.sin(a) * 4));
					if (u != null) {
						u.guardOf = s;
						s.guards.add(u);
					}
				}
				LightVsBlight.LOGGER.info("LVB AI: site {} {} has {} guards", s.index, s.kind, s.guards.size());
			}
		}
	}

	/** Levels a patch to its average ground height: foundation below, nothing above. Returns the floor y. */
	private int pad(Site s, int minX, int minZ, int sx, int sz, Block floor, Block foundation) {
		long sum = 0;
		for (int x = minX; x < minX + sx; x++)
			for (int z = minZ; z < minZ + sz; z++)
				sum += match.groundBlockY(x, z);
		int floorY = (int) Math.round(sum / (double) (sx * sz));
		ServerLevel level = match.level;
		for (int x = minX; x < minX + sx; x++) {
			for (int z = minZ; z < minZ + sz; z++) {
				int g = match.groundBlockY(x, z);
				for (int y = g + 1; y < floorY; y++) level.setBlock(new BlockPos(x, y, z), foundation.defaultBlockState(), 2);
				for (int y = floorY + 1; y <= Math.max(g, floorY) + 10; y++) {
					BlockPos p = new BlockPos(x, y, z);
					if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
				}
				level.setBlock(new BlockPos(x, floorY, z), floor.defaultBlockState(), 2);
			}
		}
		s.footprints.add(new int[]{minX, minZ, minX + sx - 1, minZ + sz - 1});
		return floorY;
	}

	private void set(int x, int y, int z, Block b) {
		match.level.setBlock(new BlockPos(x, y, z), b.defaultBlockState(), 2);
	}

	/** A small hut: cobblestone floor, log corners, plank walls, a doorway on one side, windows, a flat roof. */
	private void hut(Site s, int minX, int minZ, char door) {
		int y0 = pad(s, minX, minZ, 5, 5, Blocks.COBBLESTONE, Blocks.DIRT);
		for (int dx = 0; dx < 5; dx++) {
			for (int dz = 0; dz < 5; dz++) {
				boolean edge = dx == 0 || dx == 4 || dz == 0 || dz == 4;
				boolean corner = (dx == 0 || dx == 4) && (dz == 0 || dz == 4);
				for (int y = 1; y <= 3; y++) {
					if (!edge) continue;
					set(minX + dx, y0 + y, minZ + dz, corner ? Blocks.OAK_LOG : Blocks.OAK_PLANKS);
				}
				set(minX + dx, y0 + 4, minZ + dz, edge ? Blocks.OAK_SLAB : Blocks.OAK_PLANKS);
			}
		}
		// windows in the middle of each wall, then the doorway
		set(minX + 2, y0 + 2, minZ, Blocks.GLASS_PANE);
		set(minX + 2, y0 + 2, minZ + 4, Blocks.GLASS_PANE);
		set(minX, y0 + 2, minZ + 2, Blocks.GLASS_PANE);
		set(minX + 4, y0 + 2, minZ + 2, Blocks.GLASS_PANE);
		int ddx = door == 'E' ? 4 : door == 'W' ? 0 : 2, ddz = door == 'S' ? 4 : door == 'N' ? 0 : 2;
		set(minX + ddx, y0 + 1, minZ + ddz, Blocks.AIR);
		set(minX + ddx, y0 + 2, minZ + ddz, Blocks.AIR);
		set(minX + 2, y0 + 3, minZ + 2, Blocks.LANTERN);
	}

	private void buildVillage(Site s) {
		int cx = s.center.getX(), cz = s.center.getZ();
		int y0 = pad(s, cx - 2, cz - 2, 5, 5, Blocks.DIRT_PATH, Blocks.DIRT);
		s.center = new BlockPos(cx, y0, cz);
		set(cx, y0, cz, Blocks.COBBLESTONE);
		set(cx, y0 + 1, cz, Blocks.BELL);
		// the owner's flag on a post at the corner of the square
		for (int y = 1; y <= 3; y++) set(cx + 2, y0 + y, cz + 2, Blocks.OAK_FENCE);
		s.flag = new BlockPos(cx + 2, y0 + 4, cz + 2);
		setFlag(s);
		hut(s, cx - 8, cz - 7, 'E');
		hut(s, cx + 4, cz + 3, 'W');
		hut(s, cx - 7, cz + 4, 'N');
		set(cx + 5, y0 + 1, cz - 4, Blocks.HAY_BLOCK);
		set(cx + 6, y0 + 1, cz - 4, Blocks.HAY_BLOCK);
		set(cx + 5, y0 + 2, cz - 4, Blocks.HAY_BLOCK);
		set(cx + 6, y0 + 1, cz - 5, Blocks.COMPOSTER);
		s.footprints.add(new int[]{cx + 5, cz - 5, cx + 6, cz - 4});
		spawnDecor(s);
	}

	private void buildOutpost(Site s) {
		int cx = s.center.getX(), cz = s.center.getZ();
		int y0 = pad(s, cx - 2, cz - 2, 5, 5, Blocks.COBBLESTONE, Blocks.COBBLESTONE);
		s.center = new BlockPos(cx, y0, cz);
		for (int y = 1; y <= 8; y++) {
			set(cx - 2, y0 + y, cz - 2, Blocks.DARK_OAK_LOG);
			set(cx + 2, y0 + y, cz - 2, Blocks.DARK_OAK_LOG);
			set(cx - 2, y0 + y, cz + 2, Blocks.DARK_OAK_LOG);
			set(cx + 2, y0 + y, cz + 2, Blocks.DARK_OAK_LOG);
		}
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				set(cx + dx, y0 + 5, cz + dz, Blocks.DARK_OAK_PLANKS);
				boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				if (edge && Math.abs(dx) + Math.abs(dz) < 4) set(cx + dx, y0 + 6, cz + dz, Blocks.DARK_OAK_FENCE);
				set(cx + dx, y0 + 9, cz + dz, Blocks.DARK_OAK_SLAB);
			}
		}
		set(cx, y0 + 10, cz, Blocks.DARK_OAK_FENCE);
		set(cx, y0 + 11, cz, Blocks.DARK_OAK_FENCE);
		s.flag = new BlockPos(cx, y0 + 12, cz);
		setFlag(s);
		// the loot, and a target dummy, beside the tower
		int lx = cx + 4;
		int ly = pad(s, lx, cz - 1, 3, 3, Blocks.COARSE_DIRT, Blocks.DIRT);
		s.chest = new BlockPos(lx + 1, ly + 1, cz);
		match.level.setBlock(s.chest, Blocks.CHEST.defaultBlockState(), 2);
		set(lx + 1, ly + 1, cz + 1, Blocks.BARREL);
		set(lx + 1, ly + 1, cz - 1, Blocks.TARGET);
	}

	public static String time(int seconds) {
		return seconds == 60 ? "minute" : seconds % 60 == 0 ? seconds / 60 + " minutes" : seconds < 60 ? seconds + " seconds"
				: seconds / 60 + ":" + String.format("%02d", seconds % 60) + " minutes";
	}

	/** A low rocky mound with a hollow in it, open to the south; the ground in front of its mouth is what you hold. */
	private void buildDen(Site s) {
		int cx = s.center.getX(), cz = s.center.getZ();
		int y0 = pad(s, cx - 3, cz - 6, 7, 5, Blocks.COARSE_DIRT, Blocks.DIRT);
		Block[] rock = {Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.STONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE};
		int[] height = {2, 3, 4, 4, 4, 3, 1}; // west to east, uneven on purpose
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -6; dz <= -3; dz++) {
				boolean hollow = Math.abs(dx) <= 1 && dz > -6;
				int top = height[dx + 3] - (dz == -6 || dz == -3 && Math.abs(dx) > 1 ? 1 : 0);
				for (int y = 1; y <= top; y++) {
					if (hollow && y <= 2) continue;
					set(cx + dx, y0 + y, cz + dz, rock[Math.floorMod(dx * 7 + dz * 3 + y * 5, rock.length)]);
				}
			}
		}
		set(cx - 3, y0 + 1, cz - 2, Blocks.BONE_BLOCK);
		// the owner's flag on a post beside the mouth
		for (int y = 1; y <= 3; y++) set(cx + 3, y0 + y, cz - 2, Blocks.OAK_FENCE);
		s.flag = new BlockPos(cx + 3, y0 + 4, cz - 2);
		s.den = new BlockPos(cx, y0, cz - 4);
		dressDen(s);
		setFlag(s);
	}

	/** The den's bedding and a few blocks round its mouth show whose animals live in it. */
	private void dressDen(Site s) {
		if (s.den == null) return;
		int x = s.den.getX(), y = s.den.getY(), z = s.den.getZ();
		Block bed = s.owner == Side.HEARTH ? Blocks.HAY_BLOCK : s.owner == Side.BLIGHT ? Blocks.SCULK : s.owner == Side.NETHER ? Blocks.CRIMSON_NYLIUM : Blocks.COARSE_DIRT;
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 2; dz++) set(x + dx, y, z + dz, bed);
		Block side = s.owner == Side.HEARTH ? Blocks.HAY_BLOCK : s.owner == Side.BLIGHT ? Blocks.SCULK : s.owner == Side.NETHER ? Blocks.GILDED_BLACKSTONE : Blocks.MOSSY_COBBLESTONE;
		Block light = s.owner == Side.HEARTH ? Blocks.LANTERN : s.owner == Side.BLIGHT ? Blocks.COBWEB : s.owner == Side.NETHER ? Blocks.SHROOMLIGHT : Blocks.AIR;
		set(x - 2, y + 1, z + 2, side);
		set(x + 2, y + 1, z + 2, side);
		set(x - 2, y + 2, z + 2, light);
		set(x + 2, y + 2, z + 2, light);
	}

	private void setFlag(Site s) {
		if (s.flag == null) return;
		Block b = s.owner == Side.HEARTH ? Blocks.WOOL.yellow() : s.owner == Side.BLIGHT ? Blocks.WOOL.purple() : s.owner == Side.NETHER ? Blocks.WOOL.red()
				: s.kind == Kind.OUTPOST ? (s.ruinedBy == Side.BLIGHT ? Blocks.SCULK : s.ruinedBy != null ? Blocks.WOOL.black() : Blocks.WOOL.gray())
				: Blocks.WOOL.white();
		match.level.setBlock(s.flag, b.defaultBlockState(), 3);
	}

	/**
	 * Villagers standing about the square of a village nobody holds. Scenery, not units: they leave once a side takes it
	 * (v0.41). They used to stay, as zombie villagers for the Blight, and looked like units that wouldn't take orders.
	 */
	private void spawnDecor(Site s) {
		clearDecor(s);
		double[][] spots = {{-1.5, 1.5}, {1.5, -1.2}, {-0.5, -2.5}};
		for (double[] p : spots) {
			Mob m = EntityTypes.VILLAGER.create(match.level, EntitySpawnReason.COMMAND);
			if (m == null) continue;
			double x = s.center.getX() + 0.5 + p[0], z = s.center.getZ() + 0.5 + p[1];
			m.snapTo(new Vec3(x, match.surfaceY((int) Math.floor(x), (int) Math.floor(z)), z), (float) (Math.random() * 360), 0);
			m.setNoAi(true);
			m.setPersistenceRequired();
			m.setSilent(true);
			if (m.isBaby()) m.setBaby(false);
			match.level.addFreshEntity(m);
			s.decor.add(m);
			decorIds.add(m.getId());
		}
	}

	private void clearDecor(Site s) {
		for (Mob m : s.decor) {
			decorIds.remove(m.getId());
			m.discard();
		}
		s.decor.clear();
	}

	public void cleanup() {
		for (Site s : list) {
			for (Mob m : s.decor) m.discard();
			s.decor.clear();
		}
		decorIds.clear();
	}

	// =================================================================== holding the ground

	/** Units that hold ground: fighters, healers, engineers, sappers on foot. Not harvesters, transports or flyers. */
	private static boolean holds(Unit u) {
		if (!u.alive() || u.type.isFlyer()) return false;
		UnitType.Role r = u.type.role;
		return r != UnitType.Role.HARVESTER && r != UnitType.Role.DEPLOYER && r != UnitType.Role.TRANSPORT;
	}

	/** Called once a second. */
	public void tick() {
		for (Site s : list) tickSite(s);
		expireMercenaries();
	}

	private void tickSite(Site s) {
		s.guards.removeIf(u -> !u.alive() || u.faction != match.neutral);
		if (MatchManager.DIAG && s.kind == Kind.DEN) for (Unit u : s.volunteers) if (!u.alive()) {
			LightVsBlight.LOGGER.info("LVB AI: den {} lost its {} {} blocks away ({}): {} by {}, order {}", s.index, u.type, Math.round(s.distanceTo(u.pos())), u.mob.getRemovalReason(),
					u.mob.getLastDamageSource() == null ? "no damage" : u.mob.getLastDamageSource().getMsgId(), u.lastAttacker == null ? "nobody" : u.lastAttacker.type, u.order);
		}
		s.volunteers.removeIf(u -> !u.alive());
		if (s.kind == Kind.OUTPOST && !s.cleared && s.guards.isEmpty()) {
			s.cleared = true;
			clearOutpost(s, null);
		}
		if (s.kind == Kind.OUTPOST && !s.cleared) {
			// walking up opens talks (the Blight doesn't talk)
			for (Faction f : match.factions()) {
				if (f.side == Side.BLIGHT || s.contacted.contains(f.side) || s.provoked.contains(f.side)) continue;
				for (Unit u : f.units) {
					// (a Strider can do the talking: it's the Gilded's scout)
					if ((holds(u) || u.type == UnitType.STRIDER) && u.alive() && s.distanceTo(u.pos()) <= CONTACT_RANGE) {
						s.contacted.add(f.side);
						match.announce(f, "The pillagers will sell you their swords: hire a band from the Units tab and pick its target", "block.bell.use");
						LightVsBlight.LOGGER.info("LVB AI: {} made contact with outpost {}", f.side, s.index);
						break;
					}
				}
			}
		}

		java.util.EnumMap<Side, Integer> present = new java.util.EnumMap<>(Side.class);
		boolean cleric = false;
		for (Faction f : match.factions()) {
			for (Unit u : f.units) {
				if (!holds(u) || s.distanceTo(u.pos()) > s.kind.radius) continue;
				present.merge(f.side, 1, Integer::sum);
				if (u.type == UnitType.CLERIC) cleric = true;
			}
		}
		s.contested = present.size() > 1;
		Side taker = present.size() == 1 ? present.keySet().iterator().next() : null;
		if (s.kind == Kind.OUTPOST && (s.cleared || taker != Side.BLIGHT)) taker = null; // only the Blight consumes an outpost
		if (s.kind == Kind.VILLAGE && taker == Side.HEARTH && s.owner == Side.BLIGHT && !cleric) {
			taker = null;
			if (!s.clericHintGiven) {
				s.clericHintGiven = true;
				match.announce(match.faction(Side.HEARTH), "This village is infected: bring a Cleric to cure it", "");
			}
		}
		if (taker != null && taker != s.owner) {
			if (s.capturing != taker) {
				s.capturing = taker;
				s.progress = 0;
			}
			int n = present.get(taker);
			s.progress += Math.min(1.6, 1 + 0.15 * (n - 1));
			if (s.progress >= s.kind.seconds) capture(s, taker);
		} else if (!s.contested && s.capturing != null) {
			s.progress = Math.max(0, s.progress - 0.5);
			if (s.progress == 0) s.capturing = null;
		}

		if (s.kind == Kind.VILLAGE && s.owner != null) {
			Faction owner = match.faction(s.owner);
			owner.earn(VILLAGE_INCOME, "village");
			tickGifts(s, owner);
		}
		if (s.kind == Kind.DEN && s.owner != null && DENS) tickGifts(s, match.faction(s.owner));
	}

	/** Lab knobs den.leash, village.leash: 0 = every living unit the place gave counts against its limit, wherever it is. */
	private static final double DEN_LEASH = Tune.f("den.leash", 14f), VILLAGE_LEASH = Tune.f("village.leash", 16f);

	/** The units a den or village has given that still wait at it. Those sent off don't count, so it makes more (dens v0.39, villages v0.41, Zac). */
	private static int waiting(Site s) {
		double leash = s.kind == Kind.DEN ? DEN_LEASH : VILLAGE_LEASH;
		if (leash <= 0) return s.volunteers.size();
		int n = 0;
		for (Unit u : s.volunteers) if (u.alive() && s.distanceTo(u.pos()) <= leash) n++;
		return n;
	}

	/** What a village or den makes for its holder, how long each takes, and how many it has room for. */
	public static UnitType gift(Kind kind, Side side) {
		if (kind == Kind.DEN) return denAnimal(side);
		return side == Side.HEARTH ? UnitType.MILITIA : side == Side.NETHER ? UnitType.PIGLIN : UnitType.ZOMBIE;
	}

	public static int giftSeconds(Kind kind, Side side) {
		return kind == Kind.DEN ? denSeconds(side) : Math.round(VOLUNTEER_SECONDS * Tune.f(side + ".village", 1f));
	}

	public static int giftMax(Kind kind, Side side) {
		return kind == Kind.DEN ? denMax(side) : VILLAGE_VOLUNTEERS;
	}

	/** The wait only runs while there's room for another, so one that leaves or dies takes the full time to replace. */
	private void tickGifts(Site s, Faction owner) {
		boolean den = s.kind == Kind.DEN;
		UnitType t = gift(s.kind, owner.side);
		if (waiting(s) >= giftMax(s.kind, owner.side)) {
			s.nextVolunteerTick = match.tick + 20 * giftSeconds(s.kind, owner.side);
			return;
		}
		if (match.tick < s.nextVolunteerTick || owner.pop() + t.pop > Faction.POP_CAP) return;
		var r = match.level.getRandom();
		Unit u = match.spawnUnit(owner, t, den ? s.pos().add(r.nextDouble() * 2 - 1, 0, -1) : s.pos().add(r.nextDouble() * 4 - 2, 0, 3));
		if (u == null) return;
		s.nextVolunteerTick = match.tick + 20 * giftSeconds(s.kind, owner.side);
		s.volunteers.add(u);
		s.made++;
		if (!den) {
			u.anchor = s.pos().add(r.nextDouble() * 6 - 3, 0, r.nextDouble() * 6 - 3);
			volunteers.merge(owner.side, 1, Integer::sum);
			if (owner.side == Side.BLIGHT) {
				// the infected village's dead climb out of the ground
				Fx.burst(match.level, ParticleTypes.SCULK_SOUL, u.pos().add(0, 0.6, 0), 14, 0.4, 0.04);
				Fx.burst(match.level, ParticleTypes.LARGE_SMOKE, u.pos().add(0, 0.4, 0), 8, 0.4, 0.02);
				Fx.sound(match.level, u.pos(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 1.5f, 0.7f);
			}
			return;
		}
		u.anchor = s.pos().add(r.nextDouble() * 5 - 2.5, 0, r.nextDouble() * 3);
		animals.merge(owner.side, 1, Integer::sum);
		Fx.burst(match.level, ParticleTypes.POOF, u.pos().add(0, 0.6, 0), 12, 0.5, 0.03);
		Fx.sound(match.level, u.pos(), owner.side == Side.HEARTH ? SoundEvents.AMETHYST_BLOCK_CHIME
				: owner.side == Side.BLIGHT ? SoundEvents.SPIDER_AMBIENT : SoundEvents.HOGLIN_AMBIENT, 1.5f, 0.9f);
	}

	/** For the side that holds a den or village: seconds until its next unit, 0 when it has all it has room for. */
	public int giftWait(Site s) {
		if (s.kind == Kind.OUTPOST || s.owner == null || waiting(s) >= giftMax(s.kind, s.owner)) return 0;
		return Math.max(1, (s.nextVolunteerTick - match.tick + 19) / 20);
	}

	/** Self-test only: nobody holds the site again. */
	void release(Site s) {
		s.owner = null;
		s.capturing = null;
		s.progress = 0;
		if (s.kind == Kind.DEN) dressDen(s);
		setFlag(s);
	}

	/** Self-test only: as if one of the side's units had walked up to the outpost. */
	void forceContact(Site s, Side side) {
		s.contacted.add(side);
	}

	private void capture(Site s, Side side) {
		Side before = s.owner;
		s.owner = side;
		s.capturing = null;
		s.progress = 0;
		captures++;
		s.made = 0;
		s.volunteers.clear(); // the last holder keeps the units it was given; they don't count against the new one
		match.event(side + " took a " + s.kind + (before != null ? " from " + before : ""));
		Faction f = match.faction(side), enemy = f.enemy();
		ServerLevel level = match.level;
		Fx.burst(level, ParticleTypes.HAPPY_VILLAGER, s.pos().add(0, 1.5, 0), 20, 2.5, 0.05);
		switch (s.kind) {
			case VILLAGE -> {
				setFlag(s);
				clearDecor(s);
				s.nextVolunteerTick = match.tick + 20 * 20;
				s.clericHintGiven = false;
				if (side == Side.NETHER) {
					Fx.sound(level, s.pos(), SoundEvents.PIGLIN_CELEBRATE, 3f, 1.0f);
					Fx.burst(level, ParticleTypes.FLAME, s.pos().add(0, 1, 0), 30, 3, 0.03);
					match.announce(f, "Village taken: it barters with us, +1 Starshard a second, and piglins guard it (they're safe from turning there)",
							"entity.piglin.celebrate");
					if (enemy != null) match.announce(enemy, "The Gilded have taken a village", "");
				} else if (side == Side.HEARTH) {
					Fx.sound(level, s.pos(), before == Side.BLIGHT ? SoundEvents.ZOMBIE_VILLAGER_CURE : SoundEvents.BELL_BLOCK, 3f, 1.0f);
					match.announce(f, before == Side.BLIGHT ? "Village cured: it's ours again"
							: "Village recruited: +1 Starshard a second, light against the creep, and volunteers to defend it", "block.bell.use");
					if (enemy != null) match.announce(enemy, before == Side.BLIGHT ? "We've lost a village: the Hearth cured it" : "The Hearth has recruited a village", "");
				} else {
					Fx.sound(level, s.pos(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 3f, 0.8f);
					Fx.burst(level, ParticleTypes.SCULK_SOUL, s.pos().add(0, 1, 0), 30, 3, 0.03);
					match.announce(f, "Village infected: +1 Starshard a second, and its dead rise for us", "entity.zombie_villager.converted");
					if (enemy != null) match.announce(enemy, before == Side.HEARTH ? "We've lost a village: the Blight infected it" : "The Blight has infected a village", "");
				}
			}
			case OUTPOST -> {
				// the Blight consumes it: the raiders are gone and their Starshard is the Blight's
				s.owner = null;
				for (Unit g : new ArrayList<>(s.guards)) {
					if (!g.alive()) continue;
					Fx.burst(level, ParticleTypes.SCULK_SOUL, g.pos().add(0, 1, 0), 12, 0.4, 0.04);
					g.mob.discard();
				}
				s.guards.clear();
				s.cleared = true;
				s.ruinedBy = side;
				ruin(s);
				f.earn(OUTPOST_FEAST, "outpost");
				Fx.sound(level, s.pos(), SoundEvents.SCULK_CATALYST_BLOOM, 3f, 0.7f);
				Fx.burst(level, ParticleTypes.SCULK_SOUL, s.pos().add(0, 2, 0), 40, 3, 0.04);
				match.announce(f, "Pillager outpost consumed: +" + OUTPOST_FEAST + " Starshard", "entity.player.levelup");
				if (enemy != null) match.announce(enemy, "The Blight consumed a pillager outpost", "");
			}
			case DEN -> {
				dressDen(s);
				setFlag(s);
				s.nextVolunteerTick = match.tick + 20 * 20;
				UnitType t = denAnimal(side);
				Fx.burst(level, side == Side.HEARTH ? ParticleTypes.HEART : side == Side.BLIGHT ? ParticleTypes.SCULK_SOUL : ParticleTypes.FLAME, s.pos().add(0, 1, -2), 20, 2, 0.05);
				Fx.sound(level, s.pos(), side == Side.HEARTH ? SoundEvents.AMETHYST_BLOCK_CHIME : side == Side.BLIGHT ? SoundEvents.SPIDER_AMBIENT : SoundEvents.HOGLIN_ANGRY, 2.5f, 0.8f);
				match.announce(f, "Beast Den taken: it gives us a " + t.displayName + " every " + time(denSeconds(side)) + ", up to " + denMax(side) + " at a time", "entity.player.levelup");
				if (enemy != null) match.announce(enemy, before == enemy.side ? "We've lost a Beast Den: it works for the enemy now" : "The enemy has taken a Beast Den", "");
			}
		}
		LightVsBlight.LOGGER.info("LVB AI: {} took site {} ({}) from {}", side, s.index, s.kind, before == null ? "nobody" : before);
	}

	/** A neutral unit died: if it was an outpost's last guard, whoever killed it gets the loot. */
	public void onNeutralKilled(Unit victim, Faction killer) {
		for (Site s : list) {
			if (s.kind != Kind.OUTPOST || s.cleared || !s.guards.contains(victim)) continue;
			s.guards.remove(victim);
			s.guards.removeIf(u -> !u.alive());
			if (s.guards.isEmpty()) {
				s.cleared = true;
				clearOutpost(s, killer);
			}
		}
	}

	/** The outpost is finished: loot gone, flag down, no more mercenaries there. */
	private void ruin(Site s) {
		if (s.chest != null) {
			match.level.setBlock(s.chest, Blocks.AIR.defaultBlockState(), 3);
			Fx.burst(match.level, ParticleTypes.END_ROD, Vec3.atCenterOf(s.chest), 20, 0.6, 0.08);
		}
		setFlag(s);
		s.capturing = null;
		s.progress = 0;
	}

	private void clearOutpost(Site s, Faction killer) {
		s.ruinedBy = killer != null ? killer.side : Side.NEUTRAL;
		ruin(s);
		if (killer == null || killer.enemy() == null) return;
		int loot = killer.side == Side.BLIGHT ? OUTPOST_FEAST : OUTPOST_LOOT;
		killer.earn(loot, "outpost");
		match.announce(killer, "Outpost destroyed: +" + loot + " Starshard from the raiders' store", "entity.player.levelup");
		match.announce(killer.enemy(), "The enemy has destroyed a pillager outpost", "");
		LightVsBlight.LOGGER.info("LVB AI: {} cleared outpost {}", killer.side, s.index);
	}

	// =================================================================== mercenaries

	/**
	 * Hires a band at an outpost the faction has talked to, and sends it at {@code target} (attack-move); with no target it
	 * goes for the enemy building nearest the outpost. Returns an error message, or null when hired.
	 */
	public String hire(Faction f, Band band, Vec3 target) {
		if (f.side == Side.BLIGHT) return "The pillagers won't deal with the Blight";
		Site s = outpostFor(f, target);
		if (s == null) return "Send a unit to a pillager outpost to talk with the raiders first";
		int wait = hireWait(f, band);
		if (wait > 0) return "No more " + band.label + " to hire for another " + wait + " seconds";
		if (f.shards < band.cost) return "Not enough Starshard";
		if (f.pop() + band.pop() > Faction.POP_CAP) return "Not enough room in your army";
		f.shards -= band.cost;
		f.noteSpent("mercenaries", band.cost);
		Vec3 goal = target;
		if (goal == null && f.enemy() != null) {
			Building best = null;
			for (Building b : f.enemy().buildings) {
				if (!b.destroyed && !b.type.isWall() && (best == null || s.distanceTo(b.center()) < s.distanceTo(best.center()))) best = b;
			}
			if (best != null) goal = best.approachPoint(s.pos());
		}
		for (int i = 0; i < band.count; i++) {
			Unit u = match.spawnUnit(f, band.type, s.pos().add(i * 1.5 - 1.5, 0, 4));
			if (u == null) continue;
			u.expiresAt = match.tick + 20 * MERC_SECONDS;
			u.anchor = s.pos().add(i * 1.5 - 1.5, 0, 5);
			if (goal != null) u.orderMove(goal.add(i * 1.5 - 1.5, 0, 0), true);
		}
		hires++;
		hireAgain.computeIfAbsent(f.side, k -> new int[Band.values().length])[band.ordinal()] = match.tick + 20 * band.wait;
		Fx.sound(match.level, s.pos(), SoundEvents.RAID_HORN.value(), 2f, 1.0f);
		match.announce(f, band.label + " hired for " + MERC_SECONDS / 60 + " minutes: they're on their way", "");
		return null;
	}

	private void expireMercenaries() {
		for (Faction f : match.factions()) {
			int gone = 0;
			for (Unit u : new ArrayList<>(f.units)) {
				if (u.expiresAt < 0 || match.tick < u.expiresAt || !u.alive()) continue;
				Fx.burst(match.level, ParticleTypes.POOF, u.pos().add(0, 1, 0), 12, 0.5, 0.02);
				u.mob.discard();
				gone++;
			}
			if (gone > 0) match.announce(f, "Mercenary contract over: " + gone + (gone == 1 ? " raider has" : " raiders have") + " gone home", "");
		}
	}
}
