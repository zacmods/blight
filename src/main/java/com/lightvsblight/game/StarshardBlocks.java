package com.lightvsblight.game;

import java.util.function.Function;

import com.lightvsblight.LightVsBlight;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Starshard's own blocks, so it doesn't look like amethyst. They behave like the amethyst blocks they replaced (size,
 * light, sound); only the look differs. The textures are drawn by tools/textures/starshard.py.
 */
public final class StarshardBlocks {
	public static final Block SMALL = register("starshard_small", Blocks.SMALL_AMETHYST_BUD, p -> new AmethystClusterBlock(3, 8, p));
	public static final Block MEDIUM = register("starshard_medium", Blocks.MEDIUM_AMETHYST_BUD, p -> new AmethystClusterBlock(4, 10, p));
	public static final Block LARGE = register("starshard_large", Blocks.LARGE_AMETHYST_BUD, p -> new AmethystClusterBlock(5, 10, p));
	public static final Block CLUSTER = register("starshard_cluster", Blocks.AMETHYST_CLUSTER, p -> new AmethystClusterBlock(7, 10, p));
	public static final Block BLOCK = register("starshard_block", Blocks.AMETHYST_BLOCK, Block::new);
	public static final Block METEOR_CORE = register("meteor_core", Blocks.CRYING_OBSIDIAN, Block::new);

	private StarshardBlocks() {
	}

	private static Block register(String name, Block like, Function<BlockBehaviour.Properties, Block> make) {
		Identifier id = LightVsBlight.id(name);
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
		return Registry.register(BuiltInRegistries.BLOCK, key, make.apply(BlockBehaviour.Properties.ofFullCopy(like).setId(key)));
	}

	/** A growing or ripe crystal (not the solid blocks). */
	public static boolean isCrystal(BlockState s) {
		return s.is(SMALL) || s.is(MEDIUM) || s.is(LARGE) || s.is(CLUSTER);
	}

	/** Loads the class so the blocks register during mod init. */
	public static void init() {
	}
}
