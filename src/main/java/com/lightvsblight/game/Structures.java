package com.lightvsblight.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Procedural block templates for every building. Coordinates are relative to the building's minimum corner;
 * y = 0 is the floor layer (it replaces the top soil), y >= 1 stands above ground.
 * Templates are returned bottom-up so construction visibly rises layer by layer.
 */
public final class Structures {
	private Structures() {}

	public record Placement(int dx, int dy, int dz, BlockState state) {}

	private static final class T {
		final List<Placement> list = new ArrayList<>();
		final int sx;
		final int sz;

		T(int sx, int sz) {
			this.sx = sx;
			this.sz = sz;
		}

		T set(int x, int y, int z, Block b) {
			list.add(new Placement(x, y, z, b.defaultBlockState()));
			return this;
		}

		T put(int x, int y, int z, BlockState state) {
			list.add(new Placement(x, y, z, state));
			return this;
		}

		T fill(int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
			for (int y = y1; y <= y2; y++)
				for (int x = x1; x <= x2; x++)
					for (int z = z1; z <= z2; z++)
						set(x, y, z, b);
			return this;
		}

		/** Hollow ring of walls from y1 to y2 inside the box (x1..x2, z1..z2). */
		T walls(int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
			for (int y = y1; y <= y2; y++)
				for (int x = x1; x <= x2; x++)
					for (int z = z1; z <= z2; z++)
						if (x == x1 || x == x2 || z == z1 || z == z2) set(x, y, z, b);
			return this;
		}

		T floor(Block b) {
			return fill(0, 0, 0, sx - 1, 0, sz - 1, b);
		}

		T corners(int y1, int y2, Block b) {
			fill(0, y1, 0, 0, y2, 0, b);
			fill(sx - 1, y1, 0, sx - 1, y2, 0, b);
			fill(0, y1, sz - 1, 0, y2, sz - 1, b);
			fill(sx - 1, y1, sz - 1, sx - 1, y2, sz - 1, b);
			return this;
		}

		/** Later placements at the same spot win (lets us cut doors and windows). */
		List<Placement> done() {
			java.util.LinkedHashMap<Long, Placement> unique = new java.util.LinkedHashMap<>();
			for (Placement p : list) {
				long key = (((long) p.dx & 0xFFFF) << 32) | (((long) p.dy & 0xFFFF) << 16) | ((long) p.dz & 0xFFFF);
				unique.remove(key);
				unique.put(key, p);
			}
			List<Placement> out = new ArrayList<>(unique.values());
			out.sort(Comparator.comparingInt(Placement::dy));
			return out;
		}
	}

	/** A building's blocks in its faction's look at a tech level (see Tech): same positions, different materials. */
	public static List<Placement> template(BuildingType type, Side side, int level) {
		List<Placement> base = template(type);
		if (side == Side.NEUTRAL) return base;
		List<Placement> out = new ArrayList<>(base.size());
		for (Placement p : base) out.add(new Placement(p.dx(), p.dy(), p.dz(), styled(type, side, level, p.state())));
		return out;
	}

	private static boolean is(BlockState s, Block b) {
		return s.getBlock() == b;
	}

	private static BlockState st(Block b) {
		return b.defaultBlockState();
	}

	/**
	 * The base templates show the Hearth at Stone and the Blight at Caves. Lower levels swap stone for wood (or
	 * deepslate for moss and cobble); higher levels add iron bars and trim, then copper roofs and redstone lamps
	 * (Hearth) or sculk and reinforced deepslate (Blight).
	 */
	static BlockState styled(BuildingType type, Side side, int level, BlockState s) {
		if (side == Side.HEARTH) {
			if (level == 0) {
				if (type == BuildingType.WALL) {
					if (is(s, Blocks.STONE_BRICKS)) return st(Blocks.SPRUCE_LOG);
					if (is(s, Blocks.STONE_BRICK_WALL)) return st(Blocks.SPRUCE_FENCE);
				}
				if (is(s, Blocks.COBBLESTONE)) return st(Blocks.OAK_PLANKS);
				if (is(s, Blocks.STONE_BRICKS)) return st(Blocks.OAK_PLANKS);
				if (is(s, Blocks.DEEPSLATE_TILES)) return st(Blocks.SPRUCE_PLANKS);
				if (is(s, Blocks.BRICKS)) return st(Blocks.DARK_OAK_PLANKS);
				if (is(s, Blocks.STONE_BRICK_WALL)) return st(Blocks.OAK_FENCE);
				if (is(s, Blocks.POLISHED_ANDESITE)) return st(Blocks.OAK_PLANKS);
				return s;
			}
			// Stone and up: the wooden walls of the early buildings turn to stone
			if (is(s, Blocks.OAK_PLANKS)) s = st(Blocks.COBBLESTONE);
			else if (is(s, Blocks.SPRUCE_PLANKS)) s = st(Blocks.STONE_BRICKS);
			else if (is(s, Blocks.SPRUCE_SLAB)) s = st(Blocks.COBBLESTONE_SLAB);
			if (level >= 2) {
				// Iron: iron bars on the walls, iron-bound corners, dressed stone floors
				if (is(s, Blocks.STONE_BRICK_WALL)) s = st(Blocks.IRON_BARS);
				else if (is(s, Blocks.OAK_LOG) || is(s, Blocks.SPRUCE_LOG) || is(s, Blocks.STRIPPED_SPRUCE_LOG)) s = st(Blocks.IRON_BLOCK);
				else if (is(s, Blocks.COBBLESTONE) && type != BuildingType.WALL) s = st(Blocks.POLISHED_ANDESITE);
			}
			if (level >= 3) {
				// Redstone: copper roofs and redstone lamps
				if (is(s, Blocks.DEEPSLATE_TILES) || is(s, Blocks.BRICKS)) s = st(Blocks.CUT_COPPER.weathering().unaffected());
				else if (is(s, Blocks.GLOWSTONE)) s = Blocks.REDSTONE_LAMP.defaultBlockState().setValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT, true);
			}
			return s;
		}
		if (side == Side.NETHER) {
			// base templates show the Fortress level: Wastes is cruder (netherrack, wart), Soul Valley darker (blackstone, soul fire)
			if (level == 0) {
				if (is(s, Blocks.NETHER_BRICKS)) return st(Blocks.NETHERRACK);
				if (is(s, Blocks.RED_NETHER_BRICKS)) return st(Blocks.NETHER_WART_BLOCK);
				if (is(s, Blocks.POLISHED_BLACKSTONE_BRICKS)) return st(Blocks.BLACKSTONE);
				return s;
			}
			if (level >= 2) {
				if (is(s, Blocks.NETHER_BRICKS)) return st(Blocks.POLISHED_BLACKSTONE_BRICKS);
				if (is(s, Blocks.RED_NETHER_BRICKS)) return st(Blocks.CRYING_OBSIDIAN);
				if (is(s, Blocks.SHROOMLIGHT)) return st(Blocks.SOUL_LANTERN);
				if (is(s, Blocks.NETHERRACK)) return st(Blocks.SOUL_SOIL);
			}
			return s;
		}
		// Blight
		if (level == 0) {
			if (is(s, Blocks.DEEPSLATE)) return st(Blocks.COARSE_DIRT);
			if (is(s, Blocks.DEEPSLATE_BRICKS)) return st(Blocks.MOSSY_COBBLESTONE);
			if (is(s, Blocks.DEEPSLATE_TILES)) return st(Blocks.MOSSY_STONE_BRICKS);
			if (is(s, Blocks.DEEPSLATE_TILE_SLAB)) return st(Blocks.MOSSY_COBBLESTONE_SLAB);
			return s;
		}
		// Caves and down: deepslate and dripstone
		if (is(s, Blocks.MOSSY_COBBLESTONE)) s = st(Blocks.COBBLED_DEEPSLATE);
		else if (is(s, Blocks.DIRT)) s = st(Blocks.DRIPSTONE_BLOCK);
		else if (is(s, Blocks.COARSE_DIRT) || is(s, Blocks.PODZOL)) s = st(Blocks.TUFF);
		if (level >= 2) {
			// Deep Dark: sculk floors, reinforced deepslate
			if (is(s, Blocks.DEEPSLATE) || is(s, Blocks.TUFF) || is(s, Blocks.COBBLED_DEEPSLATE)) s = st(Blocks.SCULK);
			else if (is(s, Blocks.DEEPSLATE_BRICKS)) s = st(Blocks.REINFORCED_DEEPSLATE);
			else if (is(s, Blocks.DARK_OAK_PLANKS)) s = st(Blocks.DEEPSLATE_TILES);
		}
		return s;
	}

	public static List<Placement> template(BuildingType type) {
		T t = new T(type.sizeX, type.sizeZ);
		switch (type) {
			case TOWN_HALL -> {
				t.floor(Blocks.COBBLESTONE);
				t.walls(1, 1, 1, 7, 4, 7, Blocks.STONE_BRICKS);
				t.corners(1, 5, Blocks.OAK_LOG);
				// windows and door (door faces +z, the "front")
				t.set(1, 2, 4, Blocks.GLASS_PANE).set(7, 2, 4, Blocks.GLASS_PANE).set(4, 2, 1, Blocks.GLASS_PANE);
				t.set(4, 1, 7, Blocks.AIR).set(4, 2, 7, Blocks.AIR);
				// stepped roof
				t.fill(1, 5, 1, 7, 5, 7, Blocks.DEEPSLATE_TILES);
				t.fill(2, 6, 2, 6, 6, 6, Blocks.DEEPSLATE_TILES);
				t.fill(3, 7, 3, 5, 7, 5, Blocks.DEEPSLATE_TILES);
				t.set(4, 8, 4, Blocks.GLOWSTONE);
				t.set(0, 6, 0, Blocks.LANTERN).set(8, 6, 0, Blocks.LANTERN).set(0, 6, 8, Blocks.LANTERN).set(8, 6, 8, Blocks.LANTERN);
			}
			case GENERATOR -> {
				t.floor(Blocks.STONE_BRICKS);
				t.fill(1, 1, 1, 3, 1, 3, Blocks.COPPER_BLOCK.weathering().unaffected());
				t.fill(2, 2, 2, 2, 7, 2, Blocks.SPRUCE_LOG);
				// windmill blades in the x/y plane at z = 1
				for (int i = 1; i <= 2; i++) {
					t.set(2, 6 + i, 1, Blocks.WOOL.white());
					t.set(2, 6 - i, 1, Blocks.WOOL.white());
					t.set(2 + i, 6, 1, Blocks.WOOL.white());
					t.set(2 - i, 6, 1, Blocks.WOOL.white());
				}
				t.set(2, 6, 1, Blocks.OAK_PLANKS);
				t.set(0, 1, 0, Blocks.OAK_FENCE).set(4, 1, 0, Blocks.OAK_FENCE).set(0, 1, 4, Blocks.OAK_FENCE).set(4, 1, 4, Blocks.OAK_FENCE);
			}
			case PYLON -> {
				t.set(0, 0, 0, Blocks.STONE_BRICKS);
				t.fill(0, 1, 0, 0, 3, 0, Blocks.OAK_FENCE);
				t.set(0, 4, 0, Blocks.CUT_COPPER.weathering().unaffected());
				t.set(0, 5, 0, Blocks.LIGHTNING_ROD.weathering().unaffected());
			}
			case WALL -> {
				t.set(0, 0, 0, Blocks.STONE_BRICKS);
				t.set(0, 1, 0, Blocks.STONE_BRICKS);
				t.set(0, 2, 0, Blocks.STONE_BRICKS);
				t.set(0, 3, 0, Blocks.STONE_BRICK_WALL);
			}
			case GATE -> {
				// Only the threshold is built; the bars that open and close are managed by the match.
				t.set(0, 0, 0, Blocks.POLISHED_ANDESITE);
			}
			case STABLES -> {
				t.floor(Blocks.COARSE_DIRT);
				t.walls(0, 1, 0, 6, 1, 6, Blocks.OAK_FENCE);
				t.set(3, 1, 6, Blocks.AIR);
				t.corners(1, 3, Blocks.SPRUCE_LOG);
				t.fill(1, 1, 1, 2, 1, 1, Blocks.HAY_BLOCK);
				t.set(5, 1, 1, Blocks.HAY_BLOCK).set(5, 2, 1, Blocks.HAY_BLOCK);
				t.fill(0, 4, 0, 6, 4, 2, Blocks.SPRUCE_SLAB);
				t.fill(0, 4, 4, 6, 4, 6, Blocks.SPRUCE_SLAB);
			}
			case GHAST_DOCK -> {
				t.floor(Blocks.STONE_BRICKS);
				t.corners(1, 6, Blocks.SPRUCE_LOG);
				t.fill(0, 6, 0, 6, 6, 0, Blocks.SPRUCE_PLANKS);
				t.fill(0, 6, 6, 6, 6, 6, Blocks.SPRUCE_PLANKS);
				t.fill(0, 6, 1, 0, 6, 5, Blocks.SPRUCE_PLANKS);
				t.fill(6, 6, 1, 6, 6, 5, Blocks.SPRUCE_PLANKS);
				t.fill(2, 1, 2, 4, 1, 4, Blocks.HAY_BLOCK);
				t.set(3, 2, 3, Blocks.SCAFFOLDING).set(3, 3, 3, Blocks.SCAFFOLDING).set(3, 4, 3, Blocks.SCAFFOLDING);
				t.set(1, 7, 1, Blocks.LANTERN).set(5, 7, 5, Blocks.LANTERN);
			}
			case WEB_NEST -> {
				t.floor(Blocks.COARSE_DIRT);
				t.corners(1, 2, Blocks.DARK_OAK_LOG);
				t.set(1, 1, 1, Blocks.COBWEB).set(1, 2, 1, Blocks.COBWEB).set(0, 3, 1, Blocks.COBWEB).set(2, 3, 1, Blocks.COBWEB);
				t.set(1, 3, 0, Blocks.COBWEB).set(1, 3, 2, Blocks.COBWEB).set(1, 4, 1, Blocks.COBWEB);
			}
			case DEPOT -> {
				t.floor(Blocks.COBBLESTONE);
				t.walls(0, 1, 0, 6, 2, 6, Blocks.OAK_PLANKS);
				t.corners(1, 3, Blocks.SPRUCE_LOG);
				t.set(3, 1, 6, Blocks.AIR).set(3, 2, 6, Blocks.AIR);
				t.fill(1, 1, 1, 2, 1, 2, Blocks.BARREL);
				t.fill(4, 1, 1, 5, 2, 2, Blocks.AMETHYST_BLOCK);
				t.set(3, 1, 3, Blocks.AMETHYST_BLOCK);
				t.fill(0, 4, 0, 6, 4, 2, Blocks.SPRUCE_SLAB);
			}
			case MILITIA_HALL -> {
				t.floor(Blocks.COBBLESTONE);
				t.walls(0, 1, 0, 6, 3, 6, Blocks.SPRUCE_PLANKS);
				t.corners(1, 4, Blocks.STRIPPED_SPRUCE_LOG);
				t.set(3, 1, 6, Blocks.AIR).set(3, 2, 6, Blocks.AIR);
				t.set(0, 2, 3, Blocks.GLASS_PANE).set(6, 2, 3, Blocks.GLASS_PANE);
				t.fill(0, 4, 0, 6, 4, 6, Blocks.BRICKS);
				t.fill(1, 5, 1, 5, 5, 5, Blocks.BRICKS);
				t.set(1, 1, 1, Blocks.FLETCHING_TABLE).set(5, 1, 1, Blocks.SMITHING_TABLE).set(3, 6, 3, Blocks.TARGET);
				t.set(1, 1, 5, Blocks.HAY_BLOCK);
			}
			case LANTERN_TOWER -> {
				t.floor(Blocks.STONE_BRICKS);
				t.fill(0, 1, 0, 2, 1, 2, Blocks.STONE_BRICKS);
				t.corners(2, 5, Blocks.STONE_BRICKS);
				t.fill(1, 2, 1, 1, 5, 1, Blocks.CHISELED_STONE_BRICKS);
				t.fill(0, 6, 0, 2, 6, 2, Blocks.STONE_BRICKS);
				t.set(1, 7, 1, Blocks.GLOWSTONE);
				t.set(0, 7, 0, Blocks.LANTERN).set(2, 7, 0, Blocks.LANTERN).set(0, 7, 2, Blocks.LANTERN).set(2, 7, 2, Blocks.LANTERN);
			}
			case GOLEM_FORGE -> {
				t.floor(Blocks.SMOOTH_STONE);
				t.walls(0, 1, 0, 6, 3, 6, Blocks.STONE_BRICKS);
				t.corners(1, 4, Blocks.IRON_BLOCK);
				t.set(3, 1, 6, Blocks.AIR).set(3, 2, 6, Blocks.AIR).set(2, 1, 6, Blocks.AIR).set(2, 2, 6, Blocks.AIR);
				t.set(1, 1, 1, Blocks.BLAST_FURNACE).set(5, 1, 1, Blocks.BLAST_FURNACE).set(3, 1, 2, Blocks.ANVIL);
				t.fill(0, 4, 0, 6, 4, 6, Blocks.SMOOTH_STONE_SLAB);
				t.fill(3, 4, 3, 3, 4, 3, Blocks.CAMPFIRE);
				t.set(5, 4, 5, Blocks.IRON_BLOCK).set(1, 4, 5, Blocks.IRON_BLOCK);
			}
			case REDSTONE_ENGINE -> {
				t.floor(Blocks.POLISHED_ANDESITE);
				t.fill(1, 1, 1, 3, 1, 3, Blocks.REDSTONE_BLOCK);
				t.walls(0, 1, 0, 4, 1, 4, Blocks.CUT_COPPER.weathering().unaffected());
				t.fill(1, 2, 1, 3, 2, 3, Blocks.POLISHED_DEEPSLATE);
				t.set(2, 3, 2, Blocks.REDSTONE_BLOCK);
				t.put(2, 4, 2, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT, true));
				t.corners(2, 3, Blocks.CUT_COPPER.weathering().unaffected());
				t.set(0, 4, 0, Blocks.LIGHTNING_ROD.weathering().unaffected()).set(4, 4, 4, Blocks.LIGHTNING_ROD.weathering().unaffected());
			}
			case WELL -> {
				t.floor(Blocks.COBBLESTONE);
				t.walls(0, 1, 0, 2, 1, 2, Blocks.MOSSY_COBBLESTONE);
				t.put(1, 1, 1, Blocks.WATER.defaultBlockState());
				t.corners(2, 3, Blocks.OAK_FENCE);
				t.fill(0, 4, 0, 2, 4, 2, Blocks.SPRUCE_SLAB);
			}
			case BEACON_LANCE -> {
				t.floor(Blocks.POLISHED_ANDESITE);
				t.fill(1, 1, 1, 3, 1, 3, Blocks.IRON_BLOCK);
				t.set(2, 2, 2, Blocks.BEACON);
				t.corners(1, 3, Blocks.CUT_COPPER.weathering().unaffected());
				t.set(0, 4, 0, Blocks.END_ROD).set(4, 4, 0, Blocks.END_ROD).set(0, 4, 4, Blocks.END_ROD).set(4, 4, 4, Blocks.END_ROD);
			}
			case GREAT_PORTAL -> {
				t.floor(Blocks.NETHER_BRICKS);
				t.fill(1, 1, 3, 5, 1, 3, Blocks.OBSIDIAN);
				t.fill(1, 2, 3, 1, 5, 3, Blocks.OBSIDIAN);
				t.fill(5, 2, 3, 5, 5, 3, Blocks.OBSIDIAN);
				t.fill(1, 6, 3, 5, 6, 3, Blocks.OBSIDIAN);
				t.fill(2, 2, 3, 4, 5, 3, Blocks.STAINED_GLASS.purple());
				t.set(1, 6, 3, Blocks.CRYING_OBSIDIAN).set(5, 6, 3, Blocks.CRYING_OBSIDIAN);
				t.corners(1, 3, Blocks.NETHER_BRICK_FENCE);
				t.set(0, 4, 0, Blocks.SHROOMLIGHT).set(6, 4, 0, Blocks.SHROOMLIGHT).set(0, 4, 6, Blocks.SHROOMLIGHT).set(6, 4, 6, Blocks.SHROOMLIGHT);
				t.fill(1, 1, 1, 2, 1, 1, Blocks.RED_NETHER_BRICKS).fill(4, 1, 5, 5, 1, 5, Blocks.RED_NETHER_BRICKS);
			}
			case PORTAL -> {
				t.floor(Blocks.NETHER_BRICKS);
				t.fill(0, 1, 1, 2, 1, 1, Blocks.OBSIDIAN);
				t.fill(0, 2, 1, 0, 3, 1, Blocks.OBSIDIAN);
				t.fill(2, 2, 1, 2, 3, 1, Blocks.OBSIDIAN);
				t.fill(0, 4, 1, 2, 4, 1, Blocks.OBSIDIAN);
				t.set(1, 2, 1, Blocks.STAINED_GLASS.purple()).set(1, 3, 1, Blocks.STAINED_GLASS.purple());
			}
			case PORTAL_FRAME -> {
				t.floor(Blocks.NETHER_BRICKS);
				t.fill(0, 1, 1, 2, 1, 1, Blocks.OBSIDIAN);
				t.fill(0, 2, 1, 0, 3, 1, Blocks.OBSIDIAN);
				t.set(2, 2, 1, Blocks.CRYING_OBSIDIAN);
				t.set(0, 4, 1, Blocks.OBSIDIAN);
			}
			case BASTION_VAULT -> {
				t.floor(Blocks.POLISHED_BLACKSTONE_BRICKS);
				t.walls(0, 1, 0, 4, 2, 4, Blocks.BLACKSTONE);
				t.fill(1, 1, 1, 3, 1, 3, Blocks.GOLD_BLOCK);
				t.set(2, 2, 2, Blocks.GILDED_BLACKSTONE);
				t.set(2, 1, 4, Blocks.AIR).set(2, 2, 4, Blocks.AIR);
				t.fill(0, 3, 0, 4, 3, 4, Blocks.POLISHED_BLACKSTONE_BRICKS);
				t.set(2, 4, 2, Blocks.SHROOMLIGHT);
			}
			case BASTION -> {
				t.floor(Blocks.BLACKSTONE);
				t.walls(0, 1, 0, 6, 3, 6, Blocks.POLISHED_BLACKSTONE_BRICKS);
				t.corners(1, 5, Blocks.BASALT);
				t.set(3, 1, 6, Blocks.AIR).set(3, 2, 6, Blocks.AIR);
				t.set(0, 2, 3, Blocks.GILDED_BLACKSTONE).set(6, 2, 3, Blocks.GILDED_BLACKSTONE);
				t.fill(0, 4, 0, 6, 4, 6, Blocks.BLACKSTONE);
				t.set(3, 5, 3, Blocks.GOLD_BLOCK);
				t.set(1, 1, 1, Blocks.RED_NETHER_BRICKS).set(5, 1, 1, Blocks.RED_NETHER_BRICKS);
			}
			case HOGLIN_PEN -> {
				t.floor(Blocks.NETHERRACK);
				t.walls(0, 1, 0, 6, 1, 6, Blocks.CRIMSON_FENCE);
				t.set(3, 1, 6, Blocks.AIR);
				t.corners(1, 3, Blocks.CRIMSON_STEM);
				t.fill(1, 1, 1, 2, 1, 1, Blocks.NETHER_WART_BLOCK);
				t.set(5, 1, 1, Blocks.SHROOMLIGHT);
				t.fill(0, 4, 0, 6, 4, 2, Blocks.CRIMSON_SLAB);
			}
			case BRAZIER -> {
				t.floor(Blocks.NETHER_BRICKS);
				t.fill(0, 1, 0, 2, 1, 2, Blocks.NETHER_BRICKS);
				t.set(1, 2, 1, Blocks.NETHER_BRICK_FENCE).set(1, 3, 1, Blocks.NETHER_BRICK_FENCE);
				t.set(1, 4, 1, Blocks.MAGMA_BLOCK);
				t.set(0, 2, 0, Blocks.NETHER_BRICK_FENCE).set(2, 2, 2, Blocks.NETHER_BRICK_FENCE);
				t.set(0, 2, 2, Blocks.SHROOMLIGHT).set(2, 2, 0, Blocks.SHROOMLIGHT);
			}
			case FORTRESS -> {
				t.floor(Blocks.NETHER_BRICKS);
				t.walls(0, 1, 0, 6, 4, 6, Blocks.NETHER_BRICKS);
				t.set(0, 2, 3, Blocks.NETHER_BRICK_FENCE).set(6, 2, 3, Blocks.NETHER_BRICK_FENCE).set(3, 2, 0, Blocks.NETHER_BRICK_FENCE);
				t.set(3, 1, 6, Blocks.AIR).set(3, 2, 6, Blocks.AIR);
				t.corners(1, 6, Blocks.RED_NETHER_BRICKS);
				t.fill(0, 5, 0, 6, 5, 6, Blocks.NETHER_BRICK_SLAB);
				t.set(3, 6, 3, Blocks.WITHER_SKELETON_SKULL);
				t.set(1, 1, 1, Blocks.SOUL_SAND).set(5, 1, 5, Blocks.SOUL_SAND);
			}
			case GHAST_ROOST -> {
				t.floor(Blocks.POLISHED_BASALT);
				t.corners(1, 7, Blocks.BASALT);
				t.fill(0, 7, 0, 6, 7, 0, Blocks.BONE_BLOCK).fill(0, 7, 6, 6, 7, 6, Blocks.BONE_BLOCK);
				t.fill(0, 7, 1, 0, 7, 5, Blocks.BONE_BLOCK).fill(6, 7, 1, 6, 7, 5, Blocks.BONE_BLOCK);
				t.fill(2, 1, 2, 4, 1, 4, Blocks.SOUL_SAND);
				t.set(3, 2, 3, Blocks.SOUL_CAMPFIRE);
				t.set(0, 8, 0, Blocks.SHROOMLIGHT).set(6, 8, 6, Blocks.SHROOMLIGHT);
			}
			case WITHER_ALTAR -> {
				t.floor(Blocks.SOUL_SOIL);
				t.corners(1, 3, Blocks.CHISELED_POLISHED_BLACKSTONE);
				t.set(2, 1, 2, Blocks.SOUL_SAND).set(2, 2, 2, Blocks.SOUL_SAND).set(1, 2, 2, Blocks.SOUL_SAND).set(3, 2, 2, Blocks.SOUL_SAND);
				// two skulls, not three: a full wither pattern could summon a real Wither
				t.set(1, 3, 2, Blocks.WITHER_SKELETON_SKULL).set(3, 3, 2, Blocks.WITHER_SKELETON_SKULL);
				t.set(0, 4, 0, Blocks.SOUL_LANTERN).set(4, 4, 4, Blocks.SOUL_LANTERN);
			}
			case HEART -> {
				t.floor(Blocks.DEEPSLATE);
				t.fill(1, 1, 1, 5, 1, 5, Blocks.SCULK);
				t.walls(2, 1, 2, 4, 2, 4, Blocks.CRYING_OBSIDIAN);
				t.set(3, 1, 3, Blocks.CRYING_OBSIDIAN).set(3, 2, 3, Blocks.SCULK_CATALYST);
				t.corners(1, 5, Blocks.BONE_BLOCK);
				t.set(1, 5, 0, Blocks.BONE_BLOCK).set(5, 5, 0, Blocks.BONE_BLOCK).set(1, 5, 6, Blocks.BONE_BLOCK).set(5, 5, 6, Blocks.BONE_BLOCK);
				t.set(0, 6, 0, Blocks.SOUL_LANTERN).set(6, 6, 0, Blocks.SOUL_LANTERN).set(0, 6, 6, Blocks.SOUL_LANTERN).set(6, 6, 6, Blocks.SOUL_LANTERN);
				t.set(3, 3, 3, Blocks.SOUL_CAMPFIRE);
			}
			case HEART_NODE -> {
				t.floor(Blocks.DEEPSLATE);
				t.set(1, 1, 1, Blocks.BONE_BLOCK).set(1, 2, 1, Blocks.BONE_BLOCK).set(1, 3, 1, Blocks.SCULK_CATALYST);
				t.set(0, 1, 0, Blocks.SCULK).set(2, 1, 2, Blocks.SCULK).set(0, 1, 2, Blocks.SCULK).set(2, 1, 0, Blocks.SCULK);
			}
			case TAP -> {
				t.floor(Blocks.BLACKSTONE);
				t.walls(0, 1, 0, 2, 1, 2, Blocks.POLISHED_BLACKSTONE);
				t.fill(1, 1, 1, 1, 3, 1, Blocks.CRYING_OBSIDIAN);
				t.set(1, 4, 1, Blocks.SOUL_CAMPFIRE);
			}
			case GRAVEYARD -> {
				t.floor(Blocks.PODZOL);
				t.walls(0, 1, 0, 6, 1, 6, Blocks.MOSSY_COBBLESTONE);
				t.set(3, 1, 6, Blocks.AIR);
				t.fill(1, 0, 1, 5, 0, 5, Blocks.COARSE_DIRT);
				t.set(1, 1, 2, Blocks.COBBLESTONE_WALL).set(1, 1, 4, Blocks.COBBLESTONE_WALL).set(5, 1, 2, Blocks.COBBLESTONE_WALL).set(5, 1, 4, Blocks.COBBLESTONE_WALL);
				t.fill(2, 1, 1, 4, 3, 3, Blocks.DEEPSLATE_BRICKS);
				t.fill(2, 4, 1, 4, 4, 3, Blocks.DEEPSLATE_TILE_SLAB);
				t.set(3, 1, 3, Blocks.AIR).set(3, 2, 3, Blocks.AIR);
				t.set(3, 5, 2, Blocks.SKELETON_SKULL);
				t.set(0, 2, 0, Blocks.SOUL_LANTERN).set(6, 2, 6, Blocks.SOUL_LANTERN);
			}
			case BROOD_NEST -> {
				t.floor(Blocks.COARSE_DIRT);
				t.fill(1, 1, 1, 3, 1, 3, Blocks.DIRT);
				t.fill(2, 2, 2, 2, 2, 2, Blocks.DIRT);
				t.corners(1, 3, Blocks.STRIPPED_DARK_OAK_LOG);
				t.set(1, 2, 1, Blocks.COBWEB).set(3, 2, 3, Blocks.COBWEB).set(1, 2, 3, Blocks.COBWEB).set(3, 2, 1, Blocks.COBWEB);
				t.set(2, 3, 2, Blocks.COBWEB).set(0, 4, 0, Blocks.COBWEB).set(4, 4, 4, Blocks.COBWEB);
			}
			case BONE_SPIRE -> {
				t.floor(Blocks.DEEPSLATE);
				t.fill(0, 1, 0, 2, 1, 2, Blocks.DEEPSLATE_BRICKS);
				t.fill(1, 2, 1, 1, 7, 1, Blocks.BONE_BLOCK);
				t.set(1, 8, 1, Blocks.SKELETON_SKULL);
				t.set(0, 2, 0, Blocks.SOUL_LANTERN).set(2, 2, 2, Blocks.SOUL_LANTERN);
				t.set(0, 5, 1, Blocks.BONE_BLOCK).set(2, 6, 1, Blocks.BONE_BLOCK);
			}
			case COVEN -> {
				t.floor(Blocks.MUD);
				t.walls(0, 1, 0, 6, 3, 6, Blocks.DARK_OAK_PLANKS);
				t.corners(1, 4, Blocks.STRIPPED_DARK_OAK_LOG);
				t.set(3, 1, 6, Blocks.AIR).set(3, 2, 6, Blocks.AIR);
				t.set(0, 2, 3, Blocks.STAINED_GLASS.purple()).set(6, 2, 3, Blocks.STAINED_GLASS.purple()).set(3, 2, 0, Blocks.STAINED_GLASS.purple());
				t.set(3, 1, 3, Blocks.CAULDRON).set(1, 1, 1, Blocks.BREWING_STAND);
				t.fill(0, 4, 0, 6, 4, 6, Blocks.DARK_OAK_SLAB);
				t.fill(2, 5, 2, 4, 5, 4, Blocks.STAINED_GLASS.purple());
			}
			case SHRIEKER -> {
				t.floor(Blocks.DEEPSLATE);
				t.fill(0, 1, 0, 2, 1, 2, Blocks.SCULK);
				t.fill(1, 1, 1, 1, 4, 1, Blocks.DEEPSLATE_TILES);
				t.set(1, 5, 1, Blocks.SCULK_SHRIEKER);
				t.set(0, 2, 1, Blocks.SCULK_VEIN).set(2, 3, 1, Blocks.SCULK_VEIN);
				t.set(0, 1, 0, Blocks.SCULK_SENSOR).set(2, 1, 2, Blocks.SCULK_SENSOR);
			}
			case DEEP_SHRIEKER -> {
				t.floor(Blocks.DEEPSLATE_TILES);
				t.fill(1, 1, 1, 3, 1, 3, Blocks.SCULK);
				t.corners(1, 4, Blocks.REINFORCED_DEEPSLATE);
				t.set(2, 2, 2, Blocks.SCULK_SHRIEKER).set(1, 2, 2, Blocks.SCULK_SHRIEKER).set(3, 2, 2, Blocks.SCULK_SHRIEKER);
				t.set(2, 2, 1, Blocks.SCULK_SHRIEKER).set(2, 2, 3, Blocks.SCULK_SHRIEKER);
			}
			case ECLIPSE_ALTAR -> {
				t.floor(Blocks.OBSIDIAN);
				t.corners(1, 4, Blocks.CRYING_OBSIDIAN);
				t.fill(1, 1, 1, 3, 1, 3, Blocks.BLACKSTONE);
				t.set(2, 2, 2, Blocks.RESPAWN_ANCHOR);
				t.set(2, 3, 2, Blocks.SOUL_CAMPFIRE);
				t.set(0, 5, 0, Blocks.STAINED_GLASS.black()).set(4, 5, 0, Blocks.STAINED_GLASS.black()).set(0, 5, 4, Blocks.STAINED_GLASS.black()).set(4, 5, 4, Blocks.STAINED_GLASS.black());
			}
		}
		// Height marker so every building has at least something above the floor.
		if (t.list.isEmpty()) t.fill(0, 0, 0, type.sizeX - 1, 0, type.sizeZ - 1, Blocks.COBBLESTONE);
		return t.done();
	}

	/** Tallest dy in the template, used for clearing space and client hitboxes. */
	public static int height(BuildingType type) {
		int h = 0;
		for (Placement p : template(type)) h = Math.max(h, p.dy());
		return h;
	}
}
