package de.blazetracker.anim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 3.3: Wann startet die Buch-Animation? Vergleicht Bücher (mit Name und Stufe) im Inventar und am Maus-Cursor,
 * 4× pro Sekunde – mit denselben Regeln wie der Island-Tracker: nur im Bereich Island, nicht aus Enderkiste,
 * Werkbank, Shop, Handel, Verkauf, Auktion oder Rucksack. Ohne Minecraft-Klassen (Selbsttest).
 * <ul>
 *   <li>Nicht in den ersten 3 s nach Join/Weltwechsel (das Inventar wird neu geladen).</li>
 *   <li>Verschieben im eigenen Inventar ändert die Summe nicht → nichts.</li>
 *   <li>Dasselbe Buch (Name + Stufe) in den letzten 60 s abgegeben/weggeworfen und wieder aufgehoben → nichts.</li>
 * </ul>
 */
public final class BookTrigger {
	public static final long GRACE_MS = 3_000L;
	public static final long RECENT_MS = 60_000L;

	/** Ein Buch im Inventar: Verzauberung (die gewählte bzw. höchste), Stufe und Schriftfarbe (RGB, -1 = keine). */
	public record Book(String name, int level, int rgb) {
		String key() {
			return name.toLowerCase(Locale.ROOT) + "|" + level;
		}
	}

	/** Welche Bücher auslösen. */
	public record Rules(List<String> books, int minLevel) {
		public boolean matches(Book b) {
			if (b == null || b.level() < minLevel) return false;
			for (String s : books) if (s != null && s.equalsIgnoreCase(b.name())) return true;
			return false;
		}
	}

	private Map<String, Integer> prev;
	private long graceUntil;
	/** Abgegebene Bücher: Schlüssel → Zeitpunkte (je Stück einer). */
	private final Map<String, List<Long>> lost = new HashMap<>();

	/** Join, Weltwechsel, Tod: Vergleich neu beginnen und 3 s nichts auslösen. */
	public void reset(long nowMs) {
		prev = null;
		graceUntil = nowMs + GRACE_MS;
		lost.clear();
	}

	/**
	 * Neuer Stand. {@code books} = alle Bücher in Inventar + Cursor (eins je Stück, Duplikate erlaubt).
	 * @param areaOk     im Bereich Island (oder „Auch außerhalb der Islands“)
	 * @param excluded   gerade ist ein ausgeschlossenes Menü offen (Enderkiste, Shop …)
	 * @return neu bekommene Bücher, die die Animation auslösen (in Reihenfolge)
	 */
	public List<Book> update(List<Book> books, long nowMs, boolean areaOk, boolean excluded, Rules rules) {
		Map<String, Integer> now = new HashMap<>();
		Map<String, Book> info = new HashMap<>();
		for (Book b : books) {
			now.merge(b.key(), 1, Integer::sum);
			info.putIfAbsent(b.key(), b);
		}
		List<Book> out = new ArrayList<>();
		// alte „abgegeben“-Einträge vergessen
		for (Iterator<Map.Entry<String, List<Long>>> it = lost.entrySet().iterator(); it.hasNext(); ) {
			List<Long> l = it.next().getValue();
			l.removeIf(t -> nowMs - t > RECENT_MS);
			if (l.isEmpty()) it.remove();
		}
		if (prev == null || nowMs < graceUntil) {
			prev = now;
			return out;
		}
		for (Map.Entry<String, Integer> e : prev.entrySet()) {
			int d = now.getOrDefault(e.getKey(), 0) - e.getValue();
			for (int i = 0; i < -d; i++) lost.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(nowMs);
		}
		for (Map.Entry<String, Integer> e : now.entrySet()) {
			int d = e.getValue() - prev.getOrDefault(e.getKey(), 0);
			for (int i = 0; i < d; i++) {
				List<Long> l = lost.get(e.getKey());
				if (l != null && !l.isEmpty()) {          // dasselbe Buch kam zurück → keine zweite Animation
					l.removeFirst();
					continue;
				}
				Book b = info.get(e.getKey());
				if (areaOk && !excluded && rules.matches(b)) out.add(b);
			}
		}
		prev = now;
		return out;
	}

	/** Titel der Animation: „+ II Löwenherz“ (Plus, römische Stufe, Name). */
	public static String title(String name, int level) {
		return "+ " + de.blazetracker.books.Roman.toRoman(Math.max(1, level)) + " " + name;
	}

	/** Menüs, aus denen nichts zählt (wie beim Island-Tracker, dazu Auktion und Rucksack). */
	public static boolean excludedTitle(String title) {
		if (title == null || title.isEmpty()) return false;
		String t = title.toLowerCase(Locale.ROOT);
		for (String w : new String[]{"ender", "werkbank", "handwerk", "rezept", "shop", "handel", "verkauf", "auktion", "rucksack", "backpack"}) {
			if (t.contains(w)) return true;
		}
		return false;
	}
}
