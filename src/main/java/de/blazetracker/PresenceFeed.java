package de.blazetracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Merkt sich, wann Gegner oder Teammates online kommen bzw. offline gehen (für das zweite Chatfenster). */
public final class PresenceFeed {
	public record Entry(String time, String name, boolean online, boolean enemy, String team, int color, long at) {}

	private static final int MAX = 8;
	private static final ArrayDeque<Entry> ENTRIES = new ArrayDeque<>();
	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
	private static Set<String> last;
	/** Wie viele Prüfungen (1/s) ein Spieler schon fehlt – erst nach 10 s gilt er als offline. */
	private static final java.util.Map<String, Integer> MISSING = new java.util.HashMap<>();
	private static final Set<String> CONFIRMED = new HashSet<>();
	private static Player lastPlayer;
	private static int tick;

	private PresenceFeed() {}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.getConnection() == null) { last = null; return; }
		if (mc.player != lastPlayer) { lastPlayer = mc.player; last = null; CONFIRMED.clear(); MISSING.clear(); }   // neuer Server/Welt: still neu einlesen
		if (tick++ % Perf.interval(20) != 0) return;
		Set<String> now = new HashSet<>();
		for (PlayerInfo p : mc.getConnection().getListedOnlinePlayers()) now.add(Enemies.nameOf(p).toLowerCase(Locale.ROOT));
		boolean first = last == null;
		for (String n : allTracked()) {
			String k = n.toLowerCase(Locale.ROOT);
			if (now.contains(k)) {
				MISSING.remove(k);
				if (CONFIRMED.add(k) && !first) add(n, true);
			} else if (CONFIRMED.contains(k)) {
				int miss = MISSING.merge(k, 1, Integer::sum);
				if (miss >= 10) { CONFIRMED.remove(k); MISSING.remove(k); add(n, false); }
			}
		}
		last = now;
	}

	private static List<String> allTracked() {
		List<String> l = new java.util.ArrayList<>(Enemies.myTeam().players);
		for (BlazeConfig.EnemyTeam t : Enemies.teams()) l.addAll(t.players);
		return l;
	}

	private static void add(String name, boolean online) {
		BlazeConfig.EnemyTeam enemy = Enemies.teamOf(name);
		boolean isEnemy = enemy != null;
		BlazeConfig.EnemyTeam team = isEnemy ? enemy : Enemies.myTeam();
		ENTRIES.addLast(new Entry(LocalTime.now().format(HM), name, online, isEnemy, team.name, team.color, System.currentTimeMillis()));
		while (ENTRIES.size() > MAX) ENTRIES.removeFirst();
	}

	/** Nur Meldungen, die jünger als die eingestellte Anzeigedauer sind. */
	public static List<Entry> entries() {
		long max = BlazeConfig.get().presenceSeconds * 1000L, now = System.currentTimeMillis();
		ENTRIES.removeIf(e -> now - e.at() > max);
		return List.copyOf(ENTRIES);
	}

	public static void clear() {
		ENTRIES.clear();
	}
}
