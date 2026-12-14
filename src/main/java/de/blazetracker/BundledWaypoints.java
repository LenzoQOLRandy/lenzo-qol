package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

/**
 * Mit dem Mod mitgelieferte Waypoints: Datei {@value #RESOURCE} im Jar (Format wie „Alle Welten exportieren“).
 * <p>
 * Beim Start einmalig in die Config übernommen – nur Waypoints, die noch fehlen (gleiche Stelle ±1 Block
 * wird übersprungen), eigene Waypoints bleiben unangetastet. Eine eigene Route wird nur gesetzt, wenn es in der
 * Welt noch keine gibt. Jede angebotene Stelle wird gemerkt ({@code bundledSeen}): Gelöschte kommen nie wieder,
 * auch nicht mit einer neueren Mod-Version – die bringt nur wirklich neue Stellen mit.
 */
public final class BundledWaypoints {
	public static final String RESOURCE = "/blazetracker/mitgelieferte-waypoints.json";
	/** Anzahl neu übernommener Waypoints, die beim Betreten einer Welt einmal gemeldet wird (0 = nichts). */
	private static volatile int pendingMessage;

	private BundledWaypoints() {}

	/** Beim Start (nach dem Laden der Config) aufrufen. Darf nie abstürzen. */
	public static void applyFromJar(BlazeConfig cfg) {
		try (InputStream in = BundledWaypoints.class.getResourceAsStream(RESOURCE)) {
			if (in == null) return;                                  // diese Mod-Version liefert keine Waypoints mit
			byte[] data = in.readNBytes(WaypointShare.MAX_FILE_CHARS * 4);
			int n = apply(cfg, data);
			if (n > 0) {
				pendingMessage = n;
				BlazeTrackerClient.LOGGER.info("{} mitgelieferte Waypoints übernommen", n);
			}
		} catch (Exception e) {
			BlazeTrackerClient.LOGGER.warn("Mitgelieferte Waypoints konnten nicht gelesen werden: {}", e.toString());
		}
	}

	/**
	 * Übernimmt die Waypoints aus {@code data}, falls diese Datei noch nicht übernommen wurde.
	 * @return Anzahl neu hinzugefügter Waypoints
	 */
	public static int apply(BlazeConfig cfg, byte[] data) throws WaypointShare.ShareException {
		String hash = hash(data);
		if (hash.equals(cfg.bundledWaypoints)) return 0;
		WaypointShare.Bundle b = WaypointShare.parseBundle(new String(data, StandardCharsets.UTF_8), Integer.MAX_VALUE);
		int added = 0;
		java.util.Set<String> seen = new java.util.HashSet<>(cfg.bundledSeen);
		for (WaypointShare.Payload p : b.worlds) {
			String key = WaypointShare.worldKeyOf(p);
			WaypointShare.Preview pv = WaypointShare.preview(p, Waypoints.current0(cfg, key), key);
			for (BlazeConfig.Waypoint w : pv.all) {
				String spot = key + "|" + w.x + "|" + w.y + "|" + w.z;
				boolean known = !seen.add(spot);
				if (known) continue;                                      // schon einmal angeboten (evtl. bewusst gelöscht)
				cfg.bundledSeen.add(spot);
				if (pv.dupes.contains(w)) continue;                       // steht schon da
				cfg.waypoints.add(w);
				added++;
			}
			List<int[]> own = cfg.routeOrder.get(key);
			if (pv.route != null && (own == null || own.size() < 2)) cfg.routeOrder.put(key, pv.route);
		}
		cfg.bundledWaypoints = hash;
		cfg.save();
		return added;
	}

	static String hash(byte[] data) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
			return HexFormat.of().formatHex(d, 0, 12);
		} catch (java.security.NoSuchAlgorithmException e) {
			return Integer.toHexString(java.util.Arrays.hashCode(data));
		}
	}

	/** Im Client-Tick: einmal kurz melden, sobald man in einer Welt ist. */
	public static void tick(Minecraft mc) {
		int n = pendingMessage;
		if (n <= 0 || mc.player == null) return;
		pendingMessage = 0;
		mc.player.sendOverlayMessage(Component.literal("Lenzo QOL: " + n + (n == 1 ? " mitgelieferter Waypoint" : " mitgelieferte Waypoints")
				+ " übernommen").withStyle(ChatFormatting.GOLD));
	}
}
