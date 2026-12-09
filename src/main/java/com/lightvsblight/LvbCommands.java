package com.lightvsblight;

import com.lightvsblight.game.Faction;
import com.lightvsblight.game.Match;
import com.lightvsblight.game.MatchManager;
import com.lightvsblight.game.Side;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class LvbCommands {
	private LvbCommands() {}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("lvb")
						.executes(LvbCommands::help)
						.then(Commands.literal("help").executes(LvbCommands::help))
						.then(Commands.literal("skirmish")
								.then(Commands.literal("hearth").executes(ctx -> skirmish(ctx, Side.HEARTH)))
								.then(Commands.literal("blight").executes(ctx -> skirmish(ctx, Side.BLIGHT))))
						.then(Commands.literal("leave").executes(ctx -> {
							ServerPlayer p = ctx.getSource().getPlayerOrException();
							MatchManager.leave(p);
							return Command.SINGLE_SUCCESS;
						}))
						.then(Commands.literal("fog")
								.then(Commands.literal("on").executes(ctx -> fog(ctx, true)))
								.then(Commands.literal("off").executes(ctx -> fog(ctx, false))))
						.then(Commands.literal("time")
								.then(Commands.literal("day").executes(ctx -> time(ctx, 1000)))
								.then(Commands.literal("night").executes(ctx -> time(ctx, 14000))))
						.then(Commands.literal("shards")
								.then(Commands.argument("amount", IntegerArgumentType.integer(0, 1_000_000)).executes(ctx -> {
									Match m = MatchManager.current();
									ServerPlayer p = ctx.getSource().getPlayerOrException();
									if (m == null || !m.commanders.containsKey(p.getUUID())) return 0;
									Faction f = m.faction(m.commanders.get(p.getUUID()));
									f.shards += IntegerArgumentType.getInteger(ctx, "amount");
									return Command.SINGLE_SUCCESS;
								})))
		));
	}

	private static int help(CommandContext<CommandSourceStack> ctx) {
		ctx.getSource().sendSystemMessage(Component.literal(String.join("\n",
				"Light vs. Blight",
				"/lvb skirmish hearth|blight - start a match against the AI",
				"/lvb leave - end the match and go home",
				"/lvb fog on|off - fog of war for the next match (on by default)",
				"/lvb time day|night - (testing) change the time of day",
				"/lvb shards <n> - (testing) give yourself Starshard",
				"Press K in a match to reopen the commander view.")));
		return Command.SINGLE_SUCCESS;
	}

	private static int skirmish(CommandContext<CommandSourceStack> ctx, Side side) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer p = ctx.getSource().getPlayerOrException();
		String err = MatchManager.start(p, side);
		if (err != null) {
			ctx.getSource().sendSystemMessage(Component.literal(err));
			return 0;
		}
		ctx.getSource().sendSystemMessage(Component.literal("Starting a skirmish as the " + side.displayName + "..."));
		return Command.SINGLE_SUCCESS;
	}

	private static int fog(CommandContext<CommandSourceStack> ctx, boolean on) {
		MatchManager.fogOfWar = on;
		ctx.getSource().sendSystemMessage(Component.literal("Fog of war is " + (on ? "on" : "off") + " for the next match."));
		return Command.SINGLE_SUCCESS;
	}

	private static int time(CommandContext<CommandSourceStack> ctx, int t) {
		Match m = MatchManager.current();
		if (m == null) return 0;
		m.command("time set " + t);
		return Command.SINGLE_SUCCESS;
	}
}
