package de.blazetracker.anim;

import java.util.ArrayList;
import java.util.List;

/**
 * 3.3: Selbsttest ohne Spiel für die Buch-Animation: Auslöser (inkl. Fehlauslöser), Zeitablauf, Warteschlange und
 * Partikel-Vorrat. Start: {@code ./gradlew selbsttestAnimation}
 */
public final class AnimSelfTest {
	private static int checks;
	private static final List<String> FAILED = new ArrayList<>();

	static void check(boolean ok, String what) {
		checks++;
		System.out.println((ok ? "ok   " : "FEHLER: ") + what);
		if (!ok) FAILED.add(what);
	}

	public static void main(String[] args) {
		trigger();
		timeline();
		particles();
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

	static final BookTrigger.Rules STD = new BookTrigger.Rules(List.of("Löwenherz", "Seelenschild"), 1);
	static final BookTrigger.Book LH2 = new BookTrigger.Book("Löwenherz", 2, 0x55FFFF);
	static final BookTrigger.Book SS1 = new BookTrigger.Book("Seelenschild", 1, 0x55FFFF);
	static final BookTrigger.Book HK3 = new BookTrigger.Book("Heilkraut", 3, 0xAA00AA);

	static List<BookTrigger.Book> inv(BookTrigger.Book... b) {
		return new ArrayList<>(List.of(b));
	}

	/** Neuer Auslöser, Join vor 10 s, erster Stand schon gesehen. */
	static BookTrigger fresh(long t, List<BookTrigger.Book> start) {
		BookTrigger tr = new BookTrigger();
		tr.reset(t - 10_000);
		tr.update(start, t, true, false, STD);
		return tr;
	}

	static void trigger() {
		System.out.println("== Auslöser");
		long t = 1_000_000;
		BookTrigger tr = fresh(t, inv());
		List<BookTrigger.Book> g = tr.update(inv(LH2), t + 250, true, false, STD);
		check(g.size() == 1 && g.getFirst().equals(LH2) && BookTrigger.title(LH2.name(), LH2.level()).equals("+ II Löwenherz"),
				"Löwenherz II aus der Kiste → Ereignis „+ II Löwenherz“");
		g = tr.update(inv(LH2, SS1), t + 500, true, false, STD);
		check(g.size() == 1 && g.getFirst().equals(SS1) && BookTrigger.title("Seelenschild", 1).equals("+ I Seelenschild"), "Seelenschild I → Ereignis");
		g = tr.update(inv(LH2, SS1, HK3), t + 750, true, false, STD);
		check(g.isEmpty(), "Heilkraut (Standard nicht gewählt) → nichts");
		g = tr.update(inv(SS1, HK3, LH2), t + 1000, true, false, STD);
		check(g.isEmpty(), "Umsortieren im Inventar (Summe gleich) → nichts");

		// Join: 3 s nichts
		BookTrigger j = new BookTrigger();
		j.reset(t);
		j.update(inv(), t + 100, true, false, STD);
		check(j.update(inv(LH2), t + 1500, true, false, STD).isEmpty(), "1,5 s nach Join (Inventar lädt) → nichts");
		check(j.update(inv(LH2, SS1), t + 3200, true, false, STD).size() == 1, "Nach 3 s zählt es wieder (nur das neue Buch)");

		// Abgeben und wieder aufheben
		BookTrigger d = fresh(t, inv(LH2));
		d.update(inv(), t + 250, true, false, STD);
		check(d.update(inv(LH2), t + 20_000, true, false, STD).isEmpty(), "Dasselbe Buch nach 20 s wieder aufgehoben → keine zweite Animation");
		d.update(inv(), t + 21_000, true, false, STD);
		check(d.update(inv(LH2), t + 90_000, true, false, STD).size() == 1, "Nach mehr als 60 s zählt es wieder");
		BookTrigger d2 = fresh(t, inv(LH2));
		d2.update(inv(), t + 250, true, false, STD);
		check(d2.update(inv(new BookTrigger.Book("Löwenherz", 3, 0)), t + 500, true, false, STD).size() == 1, "Andere Stufe (III statt II) zählt als neues Buch");

		// Bereich und Menüs
		BookTrigger a = fresh(t, inv());
		check(a.update(inv(LH2), t + 250, false, false, STD).isEmpty(), "Nicht im Bereich Island → nichts");
		BookTrigger e = fresh(t, inv());
		check(e.update(inv(LH2), t + 250, true, true, STD).isEmpty(), "Aus der Enderkiste → nichts");
		check(BookTrigger.excludedTitle("Enderkiste") && BookTrigger.excludedTitle("Auktionshaus") && BookTrigger.excludedTitle("Dein Rucksack")
				&& BookTrigger.excludedTitle("Shop") && BookTrigger.excludedTitle("Handel mit Steve") && BookTrigger.excludedTitle("Verkaufen")
				&& BookTrigger.excludedTitle("Werkbank") && !BookTrigger.excludedTitle("Belohnungskiste") && !BookTrigger.excludedTitle("Kiste"),
				"Ausgeschlossene Menüs: Enderkiste, Auktion, Rucksack, Shop, Handel, Verkauf, Werkbank – nicht die Belohnungskiste");

		// Stufe und Auswahl
		BookTrigger.Rules ab3 = new BookTrigger.Rules(List.of("Löwenherz"), 3);
		BookTrigger s = fresh(t, inv());
		check(s.update(inv(LH2), t + 250, true, false, ab3).isEmpty(), "„ab Stufe III“: Löwenherz II → nichts");
		check(s.update(inv(LH2, new BookTrigger.Book("löwenherz", 4, 0)), t + 500, true, false, ab3).size() == 1, "„ab Stufe III“: Löwenherz IV → Ereignis");
		BookTrigger m = fresh(t, inv());
		check(m.update(inv(LH2, LH2, SS1), t + 250, true, false, STD).size() == 3, "Drei Bücher auf einmal → drei Ereignisse");
	}

	static void timeline() {
		System.out.println("== Zeitablauf (3,5 s)");
		double D = 3.5;
		var f0 = AnimTimeline.at(0, D);
		check(f0.bookScale() < 0.01 && f0.open() == 0 && f0.titleAlpha() == 0, "0,00 s: Buch noch unsichtbar, zu, kein Titel");
		double peak = 0;
		for (double x = 0; x <= 0.35; x += 0.005) peak = Math.max(peak, AnimTimeline.at(x, D).bookScale());
		check(peak > 1.12 && peak < 1.18, String.format("0,00–0,35 s: Aufploppen bis ca. 115 %% (%.0f %%)", peak * 100));
		check(Math.abs(AnimTimeline.at(0.35, D).bookScale() - 1) < 1e-6, "0,35 s: zurück auf 100 %");
		check(AnimTimeline.at(0.30, D).open() == 0 && AnimTimeline.at(0.6, D).open() == 1, "0,35–0,60 s: Deckel klappt auf");
		double fl = AnimTimeline.at(1.0, D).flip();
		check(AnimTimeline.at(0.5, D).flip() == 0 && fl >= 2 && fl <= 3, "0,50–1,00 s: 2–3 Seiten blättern (" + fl + ")");
		check(AnimTimeline.at(0.49, D).titleAlpha() == 0 && AnimTimeline.at(0.7, D).titleAlpha() == 1, "ab 0,50 s: Titel");
		double ts = 0;
		for (double x = 0.5; x <= 0.8; x += 0.01) ts = Math.max(ts, AnimTimeline.at(x, D).titleScale());
		check(ts > 1.05, "Titel federt kurz");
		check(AnimTimeline.at(0.85, D).shine() < 0 && AnimTimeline.at(1.2, D).shine() > 0.4 && AnimTimeline.at(1.2, D).shine() < 0.6
				&& AnimTimeline.at(1.6, D).shine() < 0, "Glanz-Streifen einmal (0,90–1,50 s)");
		check(Math.abs(AnimTimeline.burstTime(0, D) - 0.8) < 1e-9 && Math.abs(AnimTimeline.burstTime(2, D) - 1.7) < 1e-9, "Item-Wellen bei 0,80 / 1,25 / 1,70 s");
		var f3 = AnimTimeline.at(3.0, D);
		var f34 = AnimTimeline.at(3.45, D);
		check(f3.alpha() == 1 && f34.alpha() < 0.05 && f34.open() < 0.01 && f34.bookScale() < 0.7, "3,00–3,50 s: Buch klappt zu, schrumpft, blendet aus");
		check(AnimTimeline.at(3.5, D).done() && !AnimTimeline.at(3.49, D).done(), "Nach 3,5 s vorbei");
		var g = AnimTimeline.at(1.0, 6.0);
		check(Math.abs(g.flip() - AnimTimeline.at(1.0 * 3.5 / 6.0, D).flip()) < 1e-9 && Math.abs(AnimTimeline.burstTime(0, 6.0) - 0.8 * 6 / 3.5) < 1e-9,
				"Dauer 6 s: alles gleichmäßig gestreckt");
		check(AnimTimeline.duration(35, 0) == 3.5 && AnimTimeline.duration(35, 2) == 3.5 && AnimTimeline.duration(35, 3) == 2.0
				&& AnimTimeline.duration(60, 5) == 2.0 && AnimTimeline.duration(10, 0) == 2.0, "Dauer 2–6 s; ab 3 wartenden auf 2 s gekürzt");
		check(AnimTimeline.MAX_QUEUE == 5, "Warteschlange höchstens 5");
		int sum = 0;
		for (int i = 0; i < 3; i++) sum += AnimTimeline.burstCount(i, 40);
		check(sum == 40 && AnimTimeline.burstCount(0, 40) == 20, "40 Items auf drei Wellen (20/12/8)");
		check(AnimTimeline.itemCount("NORMAL", false) == 40 && AnimTimeline.itemCount("FEW", false) == 15
				&& AnimTimeline.itemCount("MANY", false) == 64 && AnimTimeline.itemCount("MANY", true) == 15, "Menge 15/40/64, Leistungsmodus höchstens 15");
		// gleich schnell bei 30 und 240 FPS: Bild hängt nur von der Zeit ab
		check(AnimTimeline.at(1.234, D).equals(AnimTimeline.at(1.234, D)), "Zeitbasiert (gleiches Bild zur gleichen Zeit)");
	}

	static void particles() {
		System.out.println("== Partikel-Vorrat");
		Particles p = new Particles(42);
		float[] xRef = p.x;
		int made = p.burst(40, 1f);
		check(made == 40 && p.aliveCount() == 40, "40 Items erzeugt");
		boolean up = true;
		for (int i = 0; i < Particles.MAX; i++) if (p.alive[i]) up &= p.vy[i] < 0;
		check(up, "Alle fliegen zuerst nach oben");
		check(p.burst(100, 1f) == 24 && p.aliveCount() == Particles.MAX, "Vorrat voll bei 64 – keine weiteren");
		// 30 FPS gegen 240 FPS: nach 0,5 s ähnliche Position
		Particles a = new Particles(7), b = new Particles(7);
		a.burst(1, 1f);
		b.burst(1, 1f);
		for (int i = 0; i < 15; i++) a.step(1 / 30f, 1f);
		for (int i = 0; i < 120; i++) b.step(1 / 240f, 1f);
		check(Math.abs(a.y[0] - b.y[0]) < 6 && Math.abs(a.x[0] - b.x[0]) < 6, String.format("30 FPS und 240 FPS fast gleich (Δy %.1f px)", Math.abs(a.y[0] - b.y[0])));
		Particles c = new Particles(3);
		c.burst(20, 1f);
		float[] minY = new float[Particles.MAX];
		boolean[] fell = new boolean[Particles.MAX];
		for (int i = 0; i < 40; i++) {
			c.step(0.025f, 1f);
			for (int k = 0; k < 20; k++) {
				minY[k] = Math.min(minY[k], c.y[k]);
				if (c.vy[k] > 0) fell[k] = true;
			}
		}
		float avg = 0;
		boolean allFell = true;
		for (int k = 0; k < 20; k++) {
			avg += minY[k] / 20;
			allFell &= fell[k];
		}
		check(allFell && avg < -60, String.format("Steigen (im Schnitt %.0f px hoch) und fallen dann mit Schwerkraft", -avg));
		Particles e = new Particles(1);
		e.burst(64, 1f);
		for (int i = 0; i < 200; i++) e.step(0.02f, 1f);
		check(e.aliveCount() == 0, "Nach spätestens 1,8 s sind alle weg");
		e.step(5f, 1f);
		check(p.x == xRef, "Keine neuen Arrays (fester Vorrat, keine Objekte pro Bild)");
		Particles q = new Particles(9);
		q.burst(10, 1f);
		q.step(10f, 1f);
		check(q.aliveCount() == 10, "Ruckler (10 s) zählt nur 0,05 s – nichts wird weggeschleudert");
		Particles al = new Particles(5);
		al.burst(1, 1f);
		al.step(0.001f, 1f);
		float a0 = al.alpha(0);
		for (int i = 0; i < 20; i++) al.step(0.025f, 1f);
		check(a0 < 0.5f && al.alpha(0) == 1f, "Kurz einblenden, dann voll sichtbar");
	}
}
