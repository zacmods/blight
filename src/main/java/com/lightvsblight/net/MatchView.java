package com.lightvsblight.net;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * Everything the commander UI needs to draw, in one snapshot. Built on the server, mirrored on the client.
 * Unit positions are NOT included: the client reads them from the real entities.
 */
public class MatchView {
	public int arenaMinX;
	public int arenaMinZ;
	public int arenaSize;
	public int baseY;
	/** Ordinal of the viewer's side. */
	public int side;
	public String phase = "";
	public int shards;
	public int powerMade;
	public int powerUsed;
	public boolean night;
	public int timeSeconds;
	public int popUsed;
	public int popCap;
	/** 0..100 superweapon charge; -1 when you have no superweapon. */
	public int superCharge = -1;
	/** Ticks until your charging superweapon is ready; -1 when none is charging (none built, offline, or ready). */
	public int superTicksLeft = -1;
	/** The same for the enemy's superweapon (used by the music, which announces it like C&C does). */
	public int enemySuperTicksLeft = -1;
	/** The enemy's side (Side ordinal), or -1; the music picks the enemy's superweapon cue by it. */
	public int enemySide = -1;
	/** Rainstorms called so far this match (only the Hearth calls them); the music warns a Nether player when it rises. */
	public int rainstorms;
	/** Enemy powers that have hit the viewer's side (Faction.powersAgainst); the music warns when it rises. */
	public int powersAgainst;
	public String readyBuilding = "";
	public String buildingInProgress = "";
	public float buildingProgress;
	public final List<String> research = new ArrayList<>();
	public final List<String> researching = new ArrayList<>();
	public final List<String> availableBuildings = new ArrayList<>();
	public final List<String> availableUnits = new ArrayList<>();
	public final List<QueueEntry> unitQueues = new ArrayList<>();
	public final List<UnitEntry> units = new ArrayList<>();
	public final List<BuildingEntry> buildings = new ArrayList<>();
	public final List<FieldEntry> fields = new ArrayList<>();
	/** Villages, outposts and Beast Dens. */
	public final List<SiteEntry> sites = new ArrayList<>();
	/** Game speed (1 = normal) and whether the match is paused. */
	public float speed = 1f;
	/** Tech level (see Tech), progress toward the next (-1 when not upgrading). */
	public int level;
	public float levelProgress = -1f;
	/** Blight Storm Call: seconds until ready (0 = ready, -1 = not available yet). */
	public int stormSeconds = -1;
	/** Charged creepers alive. */
	public int charged;
	/** Hearth Rainstorm: seconds until ready (0 = ready, -1 = not available). */
	public int rainSeconds = -1;
	/** Nether Portal Breach: seconds until ready (0 = ready, -1 = not available). */
	public int breachSeconds = -1;
	/** Cells of the side's own ground (creep or netherrack). */
	public int groundCells;
	public boolean paused;
	/** Who paused it, or who everybody is waiting for ("" = nothing to say). */
	public String pauseNote = "";
	/** The match stands still for a player who lost connection: nobody can resume it by hand. */
	public boolean waiting;
	/** The other player's name in a one-on-one match; "" against the AI. */
	public String enemyName = "";
	/** You hold a pillager outpost: mercenaries can be hired. */
	public boolean mercs;
	/** Seconds until each mercenary band can be hired again, in the order of Sites.Band. */
	public int[] mercWait = new int[0];
	/** Harvesters alive or in training, and how many our Depots or Bastion Vaults have room for (0 = no limit). */
	public int harvesters, harvesterRoom;
	/** Eclipse circles: where the Hearth's lights are out (and the dark drains its units), and for how long. */
	public final List<DarkZoneEntry> darkZones = new ArrayList<>();
	/** Fog of war: fogCells x fogCells cells of 4 blocks, 2 bits each (0 unexplored, 1 explored, 2 visible). Empty = no fog. */
	public byte[] fog = new byte[0];
	public int fogCells;

	/** Fog state at a world position: 0 unexplored, 1 explored, 2 visible (always 2 with fog off). */
	public int fogAt(double x, double z) {
		if (fogCells == 0 || fog.length == 0) return 2;
		int cx = (int) Math.floor((x - arenaMinX) / 4.0), cz = (int) Math.floor((z - arenaMinZ) / 4.0);
		if (cx < 0 || cz < 0 || cx >= fogCells || cz >= fogCells) return 0;
		int i = cx * fogCells + cz;
		return (fog[i >> 2] >> ((i & 3) * 2)) & 3;
	}

	/** One line per unit type being trained: how many are queued and the progress of the front one. */
	public record QueueEntry(String unitType, int count, float progress) {}

	public record UnitEntry(int entityId, int type, int side) {}

	public record BuildingEntry(int id, int type, int side, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
			int hp, int maxHp, float progress, int status, int queueSize, float queueProgress, int charge, int flags) {
		public static final int FLAG_GREEDY = 1;
		public static final int FLAG_LOCKED = 2;
		public static final int FLAG_RELIGHTING = 4;
		public static final int FLAG_REPAIRING = 8;

		public static final int STATUS_OK = 0;
		public static final int STATUS_OFFLINE = 1;
		public static final int STATUS_BUILDING = 2;

		public double centerX() {
			return (minX + maxX + 1) / 2.0;
		}

		public double centerZ() {
			return (minZ + maxZ + 1) / 2.0;
		}
	}

	public record FieldEntry(int x, int y, int z, int ripe, int total, boolean dormant) {}

	/**
	 * A neutral site. kind = Sites.Kind ordinal; owner and capturing = Side ordinal or -1; progress 0..1 toward the
	 * capturing side taking it; guards = outpost guards left, or for a den or village you hold the seconds until its next unit (0 = it has no room for more); radius = how close units must be to hold it.
	 */
	public record DarkZoneEntry(float x, float z, float radius, int secondsLeft) {}

	public record SiteEntry(int kind, int x, int y, int z, int owner, int capturing, float progress, boolean contested, int guards, float radius, int flags) {
		/** Outposts, from the viewer's side: talked to (can hire), at war with us, and destroyed or consumed. */
		public static final int TALKED = 1, HOSTILE = 2, RUINED = 4;
	}

	public void write(RegistryFriendlyByteBuf buf) {
		buf.writeInt(arenaMinX);
		buf.writeInt(arenaMinZ);
		buf.writeVarInt(arenaSize);
		buf.writeInt(baseY);
		buf.writeVarInt(side);
		buf.writeUtf(phase);
		buf.writeVarInt(shards);
		buf.writeVarInt(powerMade);
		buf.writeVarInt(powerUsed);
		buf.writeBoolean(night);
		buf.writeVarInt(timeSeconds);
		buf.writeVarInt(popUsed);
		buf.writeVarInt(popCap);
		buf.writeInt(superCharge);
		buf.writeInt(superTicksLeft);
		buf.writeInt(enemySuperTicksLeft);
		buf.writeInt(enemySide);
		buf.writeVarInt(rainstorms);
		buf.writeVarInt(powersAgainst);
		buf.writeUtf(readyBuilding);
		buf.writeUtf(buildingInProgress);
		buf.writeFloat(buildingProgress);
		writeStrings(buf, research);
		writeStrings(buf, researching);
		writeStrings(buf, availableBuildings);
		writeStrings(buf, availableUnits);
		buf.writeVarInt(unitQueues.size());
		for (QueueEntry q : unitQueues) {
			buf.writeUtf(q.unitType());
			buf.writeVarInt(q.count());
			buf.writeFloat(q.progress());
		}
		buf.writeVarInt(units.size());
		for (UnitEntry u : units) {
			buf.writeVarInt(u.entityId());
			buf.writeVarInt(u.type());
			buf.writeVarInt(u.side());
		}
		buf.writeVarInt(buildings.size());
		for (BuildingEntry b : buildings) {
			buf.writeVarInt(b.id());
			buf.writeVarInt(b.type());
			buf.writeVarInt(b.side());
			buf.writeInt(b.minX());
			buf.writeInt(b.minY());
			buf.writeInt(b.minZ());
			buf.writeInt(b.maxX());
			buf.writeInt(b.maxY());
			buf.writeInt(b.maxZ());
			buf.writeVarInt(b.hp());
			buf.writeVarInt(b.maxHp());
			buf.writeFloat(b.progress());
			buf.writeVarInt(b.status());
			buf.writeVarInt(b.queueSize());
			buf.writeFloat(b.queueProgress());
			buf.writeInt(b.charge());
			buf.writeVarInt(b.flags());
		}
		buf.writeVarInt(fields.size());
		for (FieldEntry f : fields) {
			buf.writeInt(f.x());
			buf.writeInt(f.y());
			buf.writeInt(f.z());
			buf.writeVarInt(f.ripe());
			buf.writeVarInt(f.total());
			buf.writeBoolean(f.dormant());
		}
		buf.writeVarInt(sites.size());
		for (SiteEntry s : sites) {
			buf.writeVarInt(s.kind());
			buf.writeInt(s.x());
			buf.writeInt(s.y());
			buf.writeInt(s.z());
			buf.writeInt(s.owner());
			buf.writeInt(s.capturing());
			buf.writeFloat(s.progress());
			buf.writeBoolean(s.contested());
			buf.writeVarInt(s.guards());
			buf.writeFloat(s.radius());
			buf.writeVarInt(s.flags());
		}
		buf.writeBoolean(mercs);
		buf.writeVarIntArray(mercWait);
		buf.writeVarInt(harvesters);
		buf.writeVarInt(harvesterRoom);
		buf.writeFloat(speed);
		buf.writeBoolean(paused);
		buf.writeVarInt(darkZones.size());
		for (DarkZoneEntry d : darkZones) {
			buf.writeFloat(d.x());
			buf.writeFloat(d.z());
			buf.writeFloat(d.radius());
			buf.writeVarInt(d.secondsLeft());
		}
		buf.writeVarInt(level);
		buf.writeFloat(levelProgress);
		buf.writeInt(stormSeconds);
		buf.writeVarInt(charged);
		buf.writeInt(rainSeconds);
		buf.writeInt(breachSeconds);
		buf.writeVarInt(groundCells);
		buf.writeVarInt(fogCells);
		buf.writeByteArray(fog);
		buf.writeUtf(pauseNote);
		buf.writeUtf(enemyName);
		buf.writeBoolean(waiting);
	}

	public static MatchView read(RegistryFriendlyByteBuf buf) {
		MatchView v = new MatchView();
		v.arenaMinX = buf.readInt();
		v.arenaMinZ = buf.readInt();
		v.arenaSize = buf.readVarInt();
		v.baseY = buf.readInt();
		v.side = buf.readVarInt();
		v.phase = buf.readUtf();
		v.shards = buf.readVarInt();
		v.powerMade = buf.readVarInt();
		v.powerUsed = buf.readVarInt();
		v.night = buf.readBoolean();
		v.timeSeconds = buf.readVarInt();
		v.popUsed = buf.readVarInt();
		v.popCap = buf.readVarInt();
		v.superCharge = buf.readInt();
		v.superTicksLeft = buf.readInt();
		v.enemySuperTicksLeft = buf.readInt();
		v.enemySide = buf.readInt();
		v.rainstorms = buf.readVarInt();
		v.powersAgainst = buf.readVarInt();
		v.readyBuilding = buf.readUtf();
		v.buildingInProgress = buf.readUtf();
		v.buildingProgress = buf.readFloat();
		readStrings(buf, v.research);
		readStrings(buf, v.researching);
		readStrings(buf, v.availableBuildings);
		readStrings(buf, v.availableUnits);
		int nq = buf.readVarInt();
		for (int i = 0; i < nq; i++) {
			v.unitQueues.add(new QueueEntry(buf.readUtf(), buf.readVarInt(), buf.readFloat()));
		}
		int nu = buf.readVarInt();
		for (int i = 0; i < nu; i++) {
			v.units.add(new UnitEntry(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
		}
		int nb = buf.readVarInt();
		for (int i = 0; i < nb; i++) {
			v.buildings.add(new BuildingEntry(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
					buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
					buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readInt(), buf.readVarInt()));
		}
		int nf = buf.readVarInt();
		for (int i = 0; i < nf; i++) {
			v.fields.add(new FieldEntry(buf.readInt(), buf.readInt(), buf.readInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
		}
		int ns = buf.readVarInt();
		for (int i = 0; i < ns; i++) {
			v.sites.add(new SiteEntry(buf.readVarInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readFloat(),
					buf.readBoolean(), buf.readVarInt(), buf.readFloat(), buf.readVarInt()));
		}
		v.mercs = buf.readBoolean();
		v.mercWait = buf.readVarIntArray();
		v.harvesters = buf.readVarInt();
		v.harvesterRoom = buf.readVarInt();
		v.speed = buf.readFloat();
		v.paused = buf.readBoolean();
		int nd = buf.readVarInt();
		for (int i = 0; i < nd; i++) v.darkZones.add(new DarkZoneEntry(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt()));
		v.level = buf.readVarInt();
		v.levelProgress = buf.readFloat();
		v.stormSeconds = buf.readInt();
		v.charged = buf.readVarInt();
		v.rainSeconds = buf.readInt();
		v.breachSeconds = buf.readInt();
		v.groundCells = buf.readVarInt();
		v.fogCells = buf.readVarInt();
		v.fog = buf.readByteArray();
		v.pauseNote = buf.readUtf();
		v.enemyName = buf.readUtf();
		v.waiting = buf.readBoolean();
		return v;
	}

	private static void writeStrings(RegistryFriendlyByteBuf buf, List<String> list) {
		buf.writeVarInt(list.size());
		for (String s : list) buf.writeUtf(s);
	}

	private static void readStrings(RegistryFriendlyByteBuf buf, List<String> out) {
		int n = buf.readVarInt();
		for (int i = 0; i < n; i++) out.add(buf.readUtf());
	}
}
