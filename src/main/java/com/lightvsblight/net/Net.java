package com.lightvsblight.net;

import com.lightvsblight.LightVsBlight;
import com.lightvsblight.game.MatchManager;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public final class Net {
	private Net() {}

	/** Client -> server: every commander order (move, attack, build, place, ...). */
	public record ActionPayload(String action, String arg, int[] ids, double x, double y, double z, int target, int building)
			implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<ActionPayload> TYPE = new CustomPacketPayload.Type<>(LightVsBlight.id("action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = CustomPacketPayload.codec(ActionPayload::write, ActionPayload::new);

		public ActionPayload(RegistryFriendlyByteBuf buf) {
			this(buf.readUtf(), buf.readUtf(), readIds(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readInt(), buf.readInt());
		}

		private static int[] readIds(RegistryFriendlyByteBuf buf) {
			int n = Math.min(buf.readVarInt(), 512);
			int[] ids = new int[n];
			for (int i = 0; i < n; i++) ids[i] = buf.readVarInt();
			return ids;
		}

		public void write(RegistryFriendlyByteBuf buf) {
			buf.writeUtf(action);
			buf.writeUtf(arg);
			buf.writeVarInt(ids.length);
			for (int id : ids) buf.writeVarInt(id);
			buf.writeDouble(x);
			buf.writeDouble(y);
			buf.writeDouble(z);
			buf.writeInt(target);
			buf.writeInt(building);
		}

		public static ActionPayload simple(String action, String arg) {
			return new ActionPayload(action, arg, new int[0], 0, 0, 0, -1, -1);
		}

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Server -> client: full match snapshot for the commander UI, sent every half second. */
	public record StatePayload(MatchView view) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<StatePayload> TYPE = new CustomPacketPayload.Type<>(LightVsBlight.id("state"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StatePayload> CODEC = CustomPacketPayload.codec(StatePayload::write, StatePayload::read);

		public static StatePayload read(RegistryFriendlyByteBuf buf) {
			return new StatePayload(MatchView.read(buf));
		}

		public void write(RegistryFriendlyByteBuf buf) {
			view.write(buf);
		}

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Server -> client: one-off events. kind = "announce" (text + sound), "start" (open commander view, x/z = camera focus),
	 * "focus" (move camera), "end" (text = VICTORY / DEFEAT), "closed" (match is over, close the view), "lobby" (text = the
	 * one-on-one lobby, see Lobby.encode; "" = none), "notice" (a line for the lobby screen), "preparing" (the match both
	 * players agreed to is being made: close the lobby screen).
	 */
	public record EventPayload(String kind, String text, String sound, double x, double z) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<EventPayload> TYPE = new CustomPacketPayload.Type<>(LightVsBlight.id("event"));
		public static final StreamCodec<RegistryFriendlyByteBuf, EventPayload> CODEC = CustomPacketPayload.codec(EventPayload::write, EventPayload::new);

		public EventPayload(RegistryFriendlyByteBuf buf) {
			this(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readDouble(), buf.readDouble());
		}

		public void write(RegistryFriendlyByteBuf buf) {
			buf.writeUtf(kind);
			buf.writeUtf(text);
			buf.writeUtf(sound);
			buf.writeDouble(x);
			buf.writeDouble(z);
		}

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void registerCommon() {
		PayloadTypeRegistry.serverboundPlay().registerLarge(ActionPayload.TYPE, ActionPayload.CODEC, 1 << 16);
		PayloadTypeRegistry.clientboundPlay().registerLarge(StatePayload.TYPE, StatePayload.CODEC, 1 << 20);
		PayloadTypeRegistry.clientboundPlay().register(EventPayload.TYPE, EventPayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MatchManager.handleAction(player, payload);
		});
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}
