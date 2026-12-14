package de.blazetracker.gem;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * 3.5: Selbsttest ohne Spiel für die Gem-Ziel-Leiste: Zahlen lesen und eingeben, Scoreboard-Zeilen, stabiles Übernehmen
 * (Test-Uhr), Zusammenfassen, Meilensteine, Regen-Menge und -Vorrat (ohne neue Objekte), Anzeige-Zeitablauf und
 * Bossleisten. Start: {@code ./gradlew selbsttestGemZiel}
 */
public final class GemSelfTest {
	private static int checks;
	private static final List<String> FAILED = new ArrayList<>();
	private static final long MIO = 1_000_000L;

	static void check(boolean ok, String what) {
		checks++;
		System.out.println((ok ? "ok   " : "FEHLER: ") + what);
		if (!ok) FAILED.add(what);
	}

	public static void main(String[] args) {
		parse();
		format();
		scoreboard();
		tracker();
		logic();
		rainAmount();
		rainPool();
		display();
		bossBars();
		System.out.println();
		System.out.println(checks + " Prüfungen");
		if (FAILED.isEmpty()) {
			System.out.println("ALLE TESTS OK");
		} else {
			System.out.println("FEHLGESCHLAGEN: " + FAILED.size());
			for (String f : FAILED) System.out.println("  - " + f);
			System.exit(1);
		}
	}

	// ================================================================== Eingabe

	static void parse() {
		System.out.println("== Eingabe des Ziels");
		String[] same = {"121,4 Mio", "121,4mio", "121.4M", "121,4m", "121.400.000", "121400000", "121 400 000", "121,4 Millionen",
				"121,4 MIO", " 121,4 Mio ", "121 400 000", "121,4 Mio Gems"};
		for (String s : same) check(GemNumber.parse(s) == 121_400_000L, "„" + s + "“ → 121.400.000");
		for (String s : new String[]{"1,2 Mrd", "1.2B", "1,2 Milliarden", "1,2 mrd", "1.200.000.000"}) {
			check(GemNumber.parse(s) == 1_200_000_000L, "„" + s + "“ → 1.200.000.000");
		}
		for (String s : new String[]{"500k", "500 Tsd", "500K", "500 tausend", "500.000"}) {
			check(GemNumber.parse(s) == 500_000L, "„" + s + "“ → 500.000");
		}
		check(GemNumber.parse("1,25 Mrd") == 1_250_000_000L && GemNumber.parse("2,5k") == 2_500 && GemNumber.parse("45") == 45,
				"„1,25 Mrd“, „2,5k“, „45“");
		check(GemNumber.parse("121.400") == 121_400 && GemNumber.parse("1.500 Mio") == 1_500_000L,
				"„121.400“ = 121.400 (Tausenderpunkt); mit Einheit ist ein einzelner Punkt ein Komma: „1.500 Mio“ = 1,5 Mio (wie „121.4M“)");
		String[] bad = {"abc", "", "   ", "12,3,4", "45,3", "1,2,3 Mio", "Mio", "12 Äpfel", "-5", "1e9", "121,4 Mio 5", "5 Mio Mio"};
		for (String s : bad) check(GemNumber.parse(s) == GemNumber.INVALID, "Unlesbar: „" + s + "“");
		check(GemNumber.parse(null) == GemNumber.INVALID, "null → unlesbar");
		check(GemNumber.parse("99999999 Mrd") == GemNumber.INVALID, "Riesenzahl über der Grenze → unlesbar");
	}

	static void format() {
		System.out.println("== Zahlen anzeigen");
		check(GemNumber.format(45 * MIO).equals("45,0 Mio") && GemNumber.format(121_400_000L).equals("121,4 Mio"),
				"45,0 Mio · 121,4 Mio");
		check(GemNumber.format(76_400_000L).equals("76,4 Mio") && GemNumber.plus(2_400_000L).equals("+2,4 Mio"), "76,4 Mio · +2,4 Mio");
		check(GemNumber.format(1_200_000_000L).equals("1,2 Mrd") && GemNumber.format(1_250_000_000L).equals("1,25 Mrd"),
				"1,2 Mrd · 1,25 Mrd");
		check(GemNumber.format(812_000L).equals("812 Tsd") && GemNumber.format(999).equals("999") && GemNumber.format(2_500).equals("2,5 Tsd"),
				"812 Tsd · 999 · 2,5 Tsd");
		check(GemNumber.format(999_500L).equals("1,0 Mio"), "999.500 rundet auf 1,0 Mio (nicht „1000 Tsd“)");
		check(GemNumber.full(121_400_000L).equals("121.400.000") && GemNumber.full(0).equals("0"), "121.400.000 ausgeschrieben");
		check(GemNumber.percent(45 * MIO, 121_400_000L).equals("37,1 %"), "45 Mio von 121,4 Mio = 37,1 %");
		check(GemNumber.percent(47_400_000L, 121_400_000L).equals("39,0 %"), "47,4 Mio von 121,4 Mio = 39,0 %");
		check(GemNumber.percent(GemNumber.permille(0.9999, false)).equals("99,9 %"), "Knapp darunter: 99,9 % (nie 100 % vor dem Ziel)");
		check(GemNumber.percent(GemNumber.permille(1.0, true)).equals("100,0 %") && GemNumber.percent(0).equals("0,0 %"), "100,0 % · 0,0 %");
		// Format → Eingabe ergibt denselben Wert (das Menü schreibt so ins Feld)
		boolean round = true;
		for (long v : new long[]{121_400_000L, 812_000L, 1_200_000_000L, 1_250_000_000L, 45 * MIO, 999}) round &= GemNumber.parse(GemNumber.format(v)) == v;
		check(round, "Angezeigte Zahl lässt sich wieder eingeben (121,4 Mio, 812 Tsd, 1,25 Mrd …)");
	}

	// ================================================================== Scoreboard

	static long read(String... lines) {
		GemNumber.Found f = GemNumber.find(List.of(lines));
		return f == null ? -2 : f.value();
	}

	static void scoreboard() {
		System.out.println("== Scoreboard-Zeilen");
		check(read("RandyMC", "", "Gems: 45.312.884", "Rang: Spieler") == 45_312_884L, "„Gems: 45.312.884“");
		check(read("✦ Gems: 45,3M") == 45_300_000L, "„✦ Gems: 45,3M“ (Symbol davor)");
		check(read("Gems » 812k") == 812_000L, "„Gems » 812k“");
		check(read("GEMS: 5 MIO") == 5 * MIO && read("gems: 7mio") == 7 * MIO, "Groß-/Kleinschreibung egal");
		check(read("Gems:", "45.312.884") == 45_312_884L, "Zahl in der nächsten Zeile");
		check(read("Gems : 45 312 884") == 45_312_884L, "Geschützte Leerzeichen (NBSP)");
		check(read("💎 Gems: 1,2B") == 1_200_000_000L && read("⛃ 45,3M Gems") == 45_300_000L, "Emoji davor, Zahl vor dem Wort");
		check(read("Gemeinschaft 5", "Gem-Booster: 2x", "Gems/h: 5", "Gems: 1.000") == 1_000, "„Gemeinschaft“, „Gem-Booster“, „Gems/h“ zählen nicht");
		check(read("Top 3 Gems") == -1, "„Top 3 Gems“: Zeile gefunden, aber keine Gem-Zahl");
		check(read("Kills: 5", "Tode: 3") == -2, "Keine Gems-Zeile → nichts gefunden");
		check(read("Gems: 45.312.884 ⛃") == 45_312_884L, "Symbol dahinter");
		GemNumber.Found f = GemNumber.find(List.of("Name", "Gems:", "45.312.884"));
		check(f != null && f.ok() && f.line().contains("Gems:") && f.line().contains("45.312.884"), "Diagnose zeigt beide Zeilen: " + (f == null ? "-" : f.line()));
	}

	// ================================================================== Stabil übernehmen

	static void tracker() {
		System.out.println("== Stabil übernehmen (Test-Uhr, alle 250 ms gelesen)");
		Object world = new Object();
		GemTracker t = new GemTracker();
		check(t.update(0, 45 * MIO, world) == GemTracker.Event.NONE && t.update(250, 45 * MIO, world) == GemTracker.Event.NONE,
				"Erste Lesung: noch nicht übernommen (wartet 0,5 s)");
		check(t.update(500, 45 * MIO, world) == GemTracker.Event.FIRST && t.value() == 45 * MIO, "Nach 0,5 s: übernommen, ohne Animation (FIRST)");
		check(t.update(1000, 47_400_000L, world) == GemTracker.Event.NONE && t.update(1400, 47_400_000L, world) == GemTracker.Event.NONE,
				"Neuer Wert: 0,4 s reichen nicht");
		check(t.update(1500, 47_400_000L, world) == GemTracker.Event.GAIN && t.from() == 45 * MIO && t.to() == 47_400_000L,
				"Zweimal gleich mit 0,5 s Abstand → Anstieg 45 → 47,4 Mio");
		// Flackern: kurz ein anderer Wert, dann wieder der alte
		check(t.update(2000, 99_000_000L, world) == GemTracker.Event.NONE && t.update(2250, 47_400_000L, world) == GemTracker.Event.NONE
				&& t.update(2750, 99_000_000L, world) == GemTracker.Event.NONE && t.value() == 47_400_000L, "Flackernde Zeile löst nichts aus");
		// Unplausibler Sprung (Faktor 10): erst nach 3 s
		GemTracker j = new GemTracker();
		j.update(0, 45 * MIO, world);
		j.update(500, 45 * MIO, world);
		boolean early = false;
		for (long ms = 1000; ms < 4000; ms += 250) early |= j.update(ms, 450 * MIO, world) != GemTracker.Event.NONE;
		check(!early && j.value() == 45 * MIO, "45 Mio → 450 Mio: in den ersten 3 s nicht übernommen");
		check(j.update(4000, 450 * MIO, world) == GemTracker.Event.GAIN && j.rejectedJumps() == 1, "… nach 3 s stabil doch übernommen");
		check(GemTracker.implausible(45 * MIO, 450 * MIO) && !GemTracker.implausible(45 * MIO, 47 * MIO) && !GemTracker.implausible(500, 9000),
				"Faktor 10 ist unplausibel, kleine Startwerte nicht");
		// Abnahme
		check(t.update(3000, 20 * MIO, world) == GemTracker.Event.NONE && t.update(3500, 20 * MIO, world) == GemTracker.Event.LOSS,
				"47,4 → 20 Mio: Abnahme (LOSS)");
		// Lücke: kurz → „zuletzt“, lang (Lobby) → nächste Lesung ohne Animation
		t.update(4000, -1, world);
		check(!t.stale(), "Gems-Zeile kurz weg: noch nicht grau");
		t.update(5600, -1, world);
		check(t.stale() && t.value() == 20 * MIO, "Nach 1,5 s ohne Zeile: grau mit „zuletzt“ (Wert bleibt)");
		t.update(9100, -1, world);
		t.update(9300, 25 * MIO, world);
		check(t.update(9800, 25 * MIO, world) == GemTracker.Event.FIRST && !t.stale(), "Zurück aus der Lobby (> 5 s weg): ohne Animation");
		// Welt-/Server-Wechsel
		Object other = new Object();
		t.update(10_000, 30 * MIO, other);
		check(t.update(10_500, 30 * MIO, other) == GemTracker.Event.FIRST, "Welt-/Server-Wechsel: ohne Animation");
		t.reset();
		t.update(11_000, 30 * MIO, other);
		check(t.update(11_500, 30 * MIO, other) == GemTracker.Event.FIRST, "Nach dem Laden der Config: ohne Animation");
	}

	// ================================================================== Zusammenfassen, Meilensteine

	/** Wert setzen und so oft lesen, bis er übernommen ist. */
	static GemLogic.Result feed(GemLogic l, long[] clock, long value, Object world) {
		GemLogic.Result r = GemLogic.Result.NONE;
		for (int i = 0; i < 3 && r == GemLogic.Result.NONE; i++) {
			r = l.update(clock[0], value, world);
			clock[0] += 250;
		}
		return r;
	}

	static void logic() {
		System.out.println("== Zusammenfassen und Meilensteine");
		Object w = new Object();
		long[] clock = {0};
		GemLogic l = new GemLogic();
		l.setGoal(121_400_000L, 0);
		check(feed(l, clock, 45 * MIO, w) == GemLogic.Result.FIRST && l.milestone() == -1, "Erste Lesung 45 Mio: keine Feier");
		clock[0] += 3000;
		check(feed(l, clock, 47_400_000L, w) == GemLogic.Result.GAIN && l.gain() == 2_400_000L && !l.merged() && l.plusSum() == 2_400_000L,
				"+2,4 Mio: eigener Anstieg");
		check(feed(l, clock, 48 * MIO, w) == GemLogic.Result.GAIN && l.merged() && l.plusSum() == 3 * MIO,
				"Noch einer innerhalb von 1 s: zusammengefasst „+3,0 Mio“ (kein neuer Ton)");
		clock[0] += 1500;
		check(feed(l, clock, 49 * MIO, w) == GemLogic.Result.GAIN && !l.merged() && l.plusSum() == MIO, "Nach mehr als 1 s: neuer „+“-Text");
		check(feed(l, clock, 61 * MIO, w) == GemLogic.Result.GAIN && l.milestone() == 50 && !l.goalReached(), "61 Mio = 50,2 %: Meilenstein 50 %");
		clock[0] += 1500;
		feed(l, clock, 59 * MIO, w);
		clock[0] += 1500;
		check(feed(l, clock, 62 * MIO, w) == GemLogic.Result.GAIN && l.milestone() == -1, "Unter 50 % und wieder drüber: kein zweites Mal");
		clock[0] += 1500;
		check(feed(l, clock, 125 * MIO, w) == GemLogic.Result.GAIN && l.milestone() == 100 && l.goalReached(),
				"125 Mio: 75 % und 90 % übersprungen → nur „Ziel erreicht“ (der höchste)");
		check(l.doneMask() == 0x1E, "50/75/90/100 % als gefeiert gemerkt (25 % lag schon vor der ersten Lesung)");
		clock[0] += 1500;
		check(feed(l, clock, 130 * MIO, w) == GemLogic.Result.GAIN && l.milestone() == -1, "Über dem Ziel weiter steigen: keine neue Feier");
		clock[0] += 1500;
		check(feed(l, clock, 20 * MIO, w) == GemLogic.Result.LOSS && (l.doneMask() & GemLogic.GOAL_BIT) == 0,
				"Abnahme auf 20 Mio (Mine gekauft): „Ziel erreicht“ darf wieder feiern");
		clock[0] += 1500;
		check(feed(l, clock, 122 * MIO, w) == GemLogic.Result.GAIN && l.milestone() == 100, "Wieder über 100 %: feiert noch einmal");
		l.setGoal(250 * MIO, 0);
		clock[0] += 1500;
		check(feed(l, clock, 130 * MIO, w) == GemLogic.Result.GAIN && l.milestone() == 50, "Neues Ziel 250 Mio: Meilensteine wieder offen (52 % → 50 %)");
		GemLogic none = new GemLogic();
		long[] c2 = {0};
		feed(none, c2, 10 * MIO, w);
		c2[0] += 2000;
		check(feed(none, c2, 20 * MIO, w) == GemLogic.Result.GAIN && none.milestone() == -1 && none.gain() == 10 * MIO,
				"Ohne Ziel: Anstieg wird erkannt, aber nie ein Meilenstein");
	}

	// ================================================================== Regen

	static void rainAmount() {
		System.out.println("== Regen-Menge");
		GemRain.Plan tiny = GemRain.plan(0.0005, GemRain.Kind.GAIN, "NORMAL", false, false);
		check(tiny.items() >= 4 && tiny.items() <= 6 && tiny.blocks() == 0 && !tiny.wide(), "< 0,1 %: 4–6 kleine Items, keine Blöcke (" + tiny + ")");
		GemRain.Plan one = GemRain.plan(0.01, GemRain.Kind.GAIN, "NORMAL", false, false);
		check(one.items() >= 13 && one.items() <= 17 && one.blocks() >= 1 && one.blocks() <= 2, "1 %: ≈ 15 mit 1–2 Blöcken (" + one + ")");
		GemRain.Plan five = GemRain.plan(0.05, GemRain.Kind.GAIN, "NORMAL", false, false);
		check(five.items() >= 32 && five.items() <= 38, "5 %: ≈ 35 (" + five + ")");
		GemRain.Plan ten = GemRain.plan(0.10, GemRain.Kind.GAIN, "NORMAL", false, false);
		check(ten.items() >= 55 && ten.items() <= 65 && ten.wide(), "ab 10 %: ≈ 60 über die ganze Breite (" + ten + ")");
		GemRain.Plan real = GemRain.plan(2.4 / 121.4, GemRain.Kind.GAIN, "NORMAL", false, false);
		check(real.items() >= 15 && real.items() <= 30 && !real.wide(), "45 → 47,4 Mio (2 %): " + real.items() + " Items");
		boolean mono = true;
		int prev = 0;
		for (double s = 0.0001; s < 0.5; s *= 1.3) {
			int n = GemRain.baseItems(s);
			mono &= n >= prev;
			prev = n;
		}
		check(mono, "Mehr Gewinn → nie weniger Items");
		GemRain.Plan ms = GemRain.plan(0.112, GemRain.Kind.MILESTONE, "NORMAL", false, false);
		check(ms.items() == GemRain.MAX && ms.blocks() > ten.blocks(), "Meilenstein: doppelt (gedeckelt bei 80), mehr Blöcke (" + ms + ")");
		GemRain.Plan goal = GemRain.plan(0.01, GemRain.Kind.GOAL, "NORMAL", false, false);
		check(goal.items() >= 72 && goal.blocks() >= 12 && goal.wide(), "Ziel erreicht: großer Regen über die ganze Breite (" + goal + ")");
		GemRain.Plan low = GemRain.plan(0.5, GemRain.Kind.GOAL, "MANY", true, false);
		check(low.items() == GemRain.MAX_LOW, "Leistungsmodus: höchstens 20");
		check(GemRain.plan(0.5, GemRain.Kind.GOAL, "MANY", false, false).items() == GemRain.MAX, "Höchstens 80");
		GemRain.Plan menu = GemRain.plan(0.05, GemRain.Kind.GAIN, "NORMAL", false, true);
		check(Math.abs(menu.items() - five.items() / 2.0) <= 1, "Menü offen: halb so viel (" + menu.items() + " statt " + five.items() + ")");
		check(GemRain.plan(0.05, GemRain.Kind.GAIN, "FEW", false, false).items() < five.items()
				&& GemRain.plan(0.05, GemRain.Kind.GAIN, "MANY", false, false).items() > five.items(), "Menge: Wenig < Normal < Viel");
		check(GemRain.plan(0, GemRain.Kind.GAIN, "NORMAL", false, false).items() == 0, "Kein Gewinn → kein Regen");
	}

	static void rainPool() {
		System.out.println("== Regen-Vorrat");
		int sw = 480, sh = 270;
		GemRain r = new GemRain(42);
		r.source(140, 340, 20, sw, sh, 1f);
		r.cap(GemRain.MAX);
		r.queue(200, 20, true, 0.5f);
		int maxAlive = 0;
		boolean centerFree = true, blocksSeen = false;
		float cx = sw / 2f, cy = sh / 2f;
		for (int i = 0; i < 600; i++) {
			r.step(1 / 60f);
			maxAlive = Math.max(maxAlive, r.aliveCount());
			for (int k = 0; k < GemRain.MAX; k++) {
				if (!r.alive[k]) continue;
				if (r.kind[k] >= GemRain.FIRST_BLOCK) blocksSeen = true;
				if (r.drawScale(k) > 0.05f && Math.abs(r.x[k] - cx) < GemRain.CROSSHAIR && Math.abs(r.y[k] - cy) < GemRain.CROSSHAIR) centerFree = false;
			}
		}
		check(maxAlive <= GemRain.MAX && maxAlive > 40, "Nie mehr als 80 gleichzeitig (höchstens " + maxAlive + ")");
		check(centerFree, "Fadenkreuz (±40 px) bleibt frei");
		check(blocksSeen, "Blöcke sind dabei");
		check(!r.active(), "Nach 10 s ist alles weg");

		GemRain lowR = new GemRain(7);
		lowR.source(140, 340, 20, sw, sh, 1f);
		lowR.cap(GemRain.MAX_LOW);
		lowR.queue(80, 8, true, 0.3f);
		int lowMax = 0;
		for (int i = 0; i < 300; i++) {
			lowR.step(1 / 60f);
			lowMax = Math.max(lowMax, lowR.aliveCount());
		}
		check(lowMax <= GemRain.MAX_LOW, "Leistungsmodus: höchstens 20 gleichzeitig (" + lowMax + ")");

		GemRain shortR = new GemRain(3);
		shortR.source(140, 340, 20, sw, sh, 1f);
		shortR.fall(GemRain.Fall.SHORT);
		shortR.protectCenter(false);
		shortR.queue(30, 0, false, 0.3f);
		float lowest = 0;
		for (int i = 0; i < 400; i++) {
			shortR.step(1 / 60f);
			for (int k = 0; k < GemRain.MAX; k++) if (shortR.alive[k] && shortR.drawScale(k) > 0.05f) lowest = Math.max(lowest, shortR.y[k]);
		}
		check(lowest <= 20 + sh * 0.25f * 1.15f + 2, "Fallhöhe „Kurz“: sichtbar höchstens ein Viertel des Bildschirms tief (" + Math.round(lowest) + " px)");

		// Regen kommt unten aus der Leiste: kaum Schwung nach oben, die Zahlen darüber bleiben frei
		GemRain up = new GemRain(4);
		up.source(140, 340, 60, sw, sh, 1f);
		up.queue(60, 8, false, 0.5f);
		float highest = Float.MAX_VALUE, topEdge = Float.MAX_VALUE, rise = 0;
		float[] start = new float[GemRain.MAX];
		boolean[] seen = new boolean[GemRain.MAX];
		for (int i = 0; i < 300; i++) {
			up.step(1 / 60f);
			for (int k = 0; k < GemRain.MAX; k++) {
				if (!up.alive[k]) { seen[k] = false; continue; }
				if (!seen[k]) { seen[k] = true; start[k] = up.y[k]; }
				rise = Math.max(rise, start[k] - up.y[k]);
				highest = Math.min(highest, up.y[k]);
				// gezeichnet wird ein gedrehtes 16-px-Quadrat um (x, y): halbe Höhe = 8·Größe·(|cos| + |sin|)
				float half = 8 * up.drawScale(k) * (Math.abs((float) Math.cos(up.rot[k])) + Math.abs((float) Math.sin(up.rot[k])));
				topEdge = Math.min(topEdge, up.y[k] - half);
			}
		}
		check(rise <= 6, "Items steigen höchstens ~5 px über ihren Start (größter Anstieg " + Math.round(rise * 10) / 10f + " px)");
		check(topEdge >= 60 - GemBar.RAIN_GAP, "Regen kommt unter der Leiste heraus: kein Item (auch gedreht) ragt in die Box (oberster Rand "
				+ Math.round((topEdge - (60 - GemBar.RAIN_GAP)) * 10) / 10f + " px unter der Box)");
		check(shortR.spawnedTotal() == 30, "Bestellte Menge kommt an (30)");

		// Laufender Regen bekommt Nachschub statt neu zu starten
		GemRain add = new GemRain(5);
		add.source(140, 340, 20, sw, sh, 1f);
		add.queue(20, 0, false, 0.5f);
		for (int i = 0; i < 10; i++) add.step(1 / 60f);
		int before = add.spawnedTotal();
		add.queue(10, 0, false, 0.5f);
		for (int i = 0; i < 120; i++) add.step(1 / 60f);
		check(before > 0 && before < 20 && add.spawnedTotal() == 30, "Zweiter Anstieg während des Regens: 10 kommen dazu (zusammen 30)");

		// dt-Begrenzung: ein Ruckler (1 s) schleudert nichts weg
		GemRain lag = new GemRain(9);
		lag.source(140, 340, 20, sw, sh, 1f);
		lag.queue(10, 0, false, 0.2f);
		for (int i = 0; i < 20; i++) lag.step(1 / 60f);
		float maxY = 0;
		lag.step(1.0f);
		for (int k = 0; k < GemRain.MAX; k++) if (lag.alive[k]) maxY = Math.max(maxY, lag.y[k]);
		check(maxY < 120, "Ruckler von 1 s wird wie 0,05 s gerechnet");

		// Keine neuen Objekte pro Bild
		com.sun.management.ThreadMXBean mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		GemRain a = new GemRain(11);
		a.source(140, 340, 20, sw, sh, 1f);
		for (int i = 0; i < 20_000; i++) {                // aufwärmen (JIT)
			if (i % 90 == 0) a.queue(40, 4, i % 180 == 0, 0.5f);
			a.step(1 / 60f);
			a.aliveCount();
			for (int k = 0; k < GemRain.MAX; k++) if (a.alive[k]) {
				a.drawScale(k);
				a.sparkleAmount(k);
			}
		}
		long b0 = mx.getCurrentThreadAllocatedBytes();
		for (int i = 0; i < 10_000; i++) {
			if (i % 90 == 0) a.queue(40, 4, i % 180 == 0, 0.5f);
			a.step(1 / 60f);
			for (int k = 0; k < GemRain.MAX; k++) if (a.alive[k]) {
				a.drawScale(k);
				a.sparkleAmount(k);
			}
		}
		long bytes = mx.getCurrentThreadAllocatedBytes() - b0;
		check(bytes < 16_384, "10.000 Bilder Regen ohne neue Objekte (" + bytes + " Bytes)");
	}

	// ================================================================== Anzeige

	static final long S = GemDisplay.NS;

	static void display() {
		System.out.println("== Anzeige (Hochzählen, Pop, Banner, Vorschau)");
		long t0 = 1000 * S, goal = 121_400_000L;
		GemDisplay d = new GemDisplay();
		d.snap(45 * MIO, goal, t0);
		check(d.value(t0) == 45 * MIO && !d.busy(t0 + 1) && Math.abs(d.fill(t0) - 45.0 / 121.4) < 1e-9, "Erste Lesung: steht sofort, nichts läuft");
		d.gain(47_400_000L, 2_400_000L, false, t0);
		double mid = d.value(t0 + S / 2);
		check(mid > 45 * MIO && mid < 47_400_000L && mid > 46 * MIO, "Nach 0,5 s: zählt hoch (" + GemNumber.format(Math.round(mid)) + ", ease-out)");
		check(d.value(t0 + COUNT()) == 47_400_000L && !d.counting(t0 + COUNT() + 1), "Nach 1,2 s genau 47,4 Mio");
		check(d.pop(t0 + GemDisplay.POP / 2) > 1.05f && d.pop(t0 + GemDisplay.POP) == 1f, "Pop: +6 % für 0,25 s");
		check(d.plusAge(t0 + S) >= 0 && d.plusAge(t0 + GemDisplay.PLUS_LIFE) < 0 && d.plusAmount() == 2_400_000L, "„+2,4 Mio“ steht 1,5 s");
		d.gain(48 * MIO, 600_000L, true, t0 + S / 2);
		check(d.plusAmount() == 3 * MIO, "Zweiter Anstieg in 1 s: „+3,0 Mio“");
		d.snap(130 * MIO, goal, t0 + 10 * S);
		check(d.fill(t0 + 10 * S) == 1.0, "Über dem Ziel: Leiste voll, nie mehr als 100 %");
		d.loss(20 * MIO, 110 * MIO, true, t0 + 11 * S);
		check(d.value(t0 + 11 * S + GemDisplay.DOWN) == 20 * MIO && d.minusAlpha(t0 + 11 * S + S / 10) > 0
				&& d.minusAlpha(t0 + 11 * S + GemDisplay.MINUS_LIFE) == 0 && !d.counting(t0 + 11 * S + 1), "Abnahme: 0,6 s ruhig zurück, „−X“ kurz");
		d.goal(250 * MIO, t0 + 20 * S);
		double gMid = d.goalShown(t0 + 20 * S + GemDisplay.GOAL_CHANGE / 2);
		check(gMid > goal && gMid < 250 * MIO && d.goalShown(t0 + 20 * S + GemDisplay.GOAL_CHANGE) == 250 * MIO
				&& d.value(t0 + 20 * S + 1) == 20 * MIO, "Neues Ziel: Leiste gleitet in 0,4 s, Zahl bleibt (keine Geld-Animation)");
		d.milestone(50, t0 + 30 * S);
		check(d.bannerTime(t0 + 30 * S + S) >= 0 && d.bannerTime(t0 + 30 * S + GemDisplay.BANNER) < 0 && d.rays(t0 + 30 * S + S / 2) > 0,
				"Meilenstein-Banner 2 s mit Strahlen");
		d.milestone(100, t0 + 40 * S);
		check(d.goalBanner() && d.bannerTime(t0 + 40 * S + 3 * S) >= 0 && d.bannerTime(t0 + 40 * S + GemDisplay.GOAL_BANNER) < 0,
				"„Ziel erreicht“-Banner 3,6 s");
		// Vorschau: zeigt Beispielwerte, danach ruhig zurück auf den echten Wert
		long tp = t0 + 50 * S;
		d.snap(47_400_000L, goal, tp);
		d.previewStart(45 * MIO, goal, tp);
		d.gain(57_140_000L, 12_140_000L, false, tp);
		check(d.previewing() && !d.previewOver(tp + S), "Vorschau läuft");
		check(d.previewOver(tp + GemDisplay.PREVIEW_HOLD), "… und ist nach 3,4 s vorbei");
		d.previewEnd(47_400_000L, goal, tp + GemDisplay.PREVIEW_HOLD);
		check(!d.previewing() && d.target() == 47_400_000L && d.value(tp + GemDisplay.PREVIEW_HOLD + GemDisplay.DOWN) == 47_400_000L,
				"Danach zurück auf den echten Wert 47,4 Mio");
		GemDisplay unknown = new GemDisplay();
		unknown.snap(-1, goal, t0);
		check(!unknown.known() && unknown.fill(t0) == 0, "Noch nie gelesen: leer, „Gems nicht im Scoreboard“");
	}

	static long COUNT() {
		return GemDisplay.COUNT_UP;
	}

	// ================================================================== Bossleisten

	static void bossBars() {
		System.out.println("== Platz unter Bossleisten");
		check(GemDisplay.visibleBossBars(0, 240) == 0 && GemDisplay.bossOffset(0) == 0, "Keine Bossleiste: oben bleiben");
		check(GemDisplay.visibleBossBars(1, 240) == 1 && GemDisplay.bossOffset(1) == 18, "Eine Bossleiste (endet bei 17): 18 px tiefer");
		check(GemDisplay.visibleBossBars(9, 240) == 4, "GUI-Höhe 240: Minecraft zeigt höchstens 4 Bossleisten");
		check(GemDisplay.visibleBossBars(9, 540) == 9, "GUI-Höhe 540: 9 Bossleisten");
		check(GemDisplay.visibleBossBars(2, 1080) == 2 && GemDisplay.bossOffset(2) == 37, "Zwei Bossleisten: 37 px tiefer (3 px Luft)");
	}
}
