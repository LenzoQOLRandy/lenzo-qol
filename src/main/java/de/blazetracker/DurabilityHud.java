package de.blazetracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Anzeige: Haltbarkeit des Werkzeugs in der Hand und wie lange es beim aktuellen Verschleiß noch hält.
 *
 * Gemessen wird nur „aktive“ Zeit: Lücken zwischen zwei Haltbarkeitsverlusten zählen höchstens 10 s,
 * Pausen (z. B. Laufen, Chatten) ziehen die Schätzung also nicht in die Länge.
 */
public final class DurabilityHud extends HudBox {
	public static final DurabilityHud INSTANCE = new DurabilityHud();

	private static final long MAX_GAP_MS = 10_000;
	private static final int WINDOW = 80;          // letzte 80 Verluste

	private record Sample(long time, int lost) {}

	private static final ArrayDeque<Sample> SAMPLES = new ArrayDeque<>();
	private static String trackedKey;
	private static int lastDamage = -1;

	// Blöcke, bei denen das Werkzeug keine Haltbarkeit verloren hat (Enchant-Proc)
	private static final long SAVE_TIMEOUT_MS = 1500;
	private static final ArrayDeque<Long> PENDING = new ArrayDeque<>();
	private static int savedBlocks, brokenBlocks;

	/** Vom Client gemeldeter Blockabbau. */
	public static void onBlockBroken(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || p.isCreative() || trackedKey == null) return;
		if (!p.getMainHandItem().isDamageableItem()) return;
		PENDING.addLast(System.currentTimeMillis());
		brokenBlocks++;
	}

	public static void resetSaved() {
		savedBlocks = 0;
		brokenBlocks = 0;
		PENDING.clear();
	}

	private DurabilityHud() {}

	@Override
	public String name() {
		return "Haltbarkeit";
	}

	@Override
	public String key() {
		return "durability";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().durabilityHud;
	}

	/** Nur zeigen, wenn ein Werkzeug mit Haltbarkeit in der Hand ist. */
	@Override
	public boolean visible() {
		if (!enabled()) return false;
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && p.getMainHandItem().isDamageableItem();
	}

	public static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null) { reset(null); return; }
		ItemStack st = p.getMainHandItem();
		if (!st.isDamageableItem()) { reset(null); return; }
		String key = p.getInventory().getSelectedSlot() + "|" + BuiltInRegistries.ITEM.getKey(st.getItem()) + "|" + st.getMaxDamage();
		if (!key.equals(trackedKey)) { reset(key); lastDamage = st.getDamageValue(); return; }

		int dmg = st.getDamageValue();
		if (dmg < lastDamage) {             // repariert → neu messen
			SAMPLES.clear();
		} else if (dmg > lastDamage) {
			SAMPLES.addLast(new Sample(System.currentTimeMillis(), dmg - lastDamage));
			while (SAMPLES.size() > WINDOW) SAMPLES.removeFirst();
			for (int i = 0; i < dmg - lastDamage && !PENDING.isEmpty(); i++) PENDING.removeFirst();
		}
		lastDamage = dmg;
		// Abbau ohne Haltbarkeitsverlust innerhalb des Zeitfensters → repariert
		long now = System.currentTimeMillis();
		while (!PENDING.isEmpty() && now - PENDING.peekFirst() > SAVE_TIMEOUT_MS) {
			PENDING.removeFirst();
			savedBlocks++;
		}
	}

	private static void reset(String key) {
		trackedKey = key;
		SAMPLES.clear();
		PENDING.clear();
		lastDamage = -1;
	}

	/** Verlust pro Sekunde aktiver Nutzung, oder -1 wenn noch zu wenig Daten. */
	static double lossPerSecond() {
		if (SAMPLES.size() < 3) return -1;
		long active = 0;
		int lost = 0;
		Sample prev = null;
		for (Sample s : SAMPLES) {
			if (prev != null) {
				active += Math.min(MAX_GAP_MS, s.time() - prev.time());
				lost += s.lost();
			}
			prev = s;
		}
		if (active < 1500 || lost <= 0) return -1;
		return lost / (active / 1000.0);
	}

	private static String mmss(double seconds) {
		long s = Math.max(0, Math.round(seconds));
		if (s >= 3600) return String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
		return String.format("%d:%02d", s / 60, s % 60);
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		List<List<Seg>> l = new ArrayList<>();
		LocalPlayer p = mc.player;
		ItemStack st = p == null ? ItemStack.EMPTY : p.getMainHandItem();
		if (!st.isDamageableItem()) {           // z. B. Vorschau im Menü
			l.add(List.of(new Seg("Haltbarkeit: ", Role.LABEL), new Seg("kein Werkzeug", Role.MUTED)));
			l.add(List.of(new Seg("Hält noch: ", Role.MUTED), new Seg("–", Role.VALUE)));
			l.add(savedLine());
			return l;
		}
		int max = st.getMaxDamage(), left = max - st.getDamageValue();
		int pct = (int) Math.round(left * 100.0 / max);
		Role pctRole = pct <= 10 ? Role.WARN : pct <= 30 ? Role.TIME : Role.SUCCESS;
		l.add(List.of(new Seg("Haltbarkeit: ", Role.LABEL), new Seg(Fmt.num(left) + " / " + Fmt.num(max), Role.VALUE),
				new Seg("  " + pct + "%", pctRole)));

		double rate = lossPerSecond();
		if (rate <= 0) {
			l.add(List.of(new Seg("Hält noch: ", Role.MUTED), new Seg("misst … (weiter abbauen)", Role.MUTED)));
			l.add(savedLine());
			return l;
		}
		l.add(List.of(new Seg("Hält noch: ", Role.MUTED), new Seg("~" + mmss(left / rate), pctRole), new Seg(" min", Role.MUTED)));
		// Ist der Slot gesperrt, zusätzlich die Zeit bis zum Tool-Schutz
		if (p != null && ItemLock.isLocked(p.getInventory().getSelectedSlot())) {
			int limit = (int) Math.max(1, Math.ceil(max * BlazeConfig.get().lockMinDurability / 100.0));
			l.add(List.of(new Seg("Bis Tool-Schutz: ", Role.MUTED), new Seg("~" + mmss(Math.max(0, left - limit) / rate), Role.TIME),
					new Seg(" min", Role.MUTED)));
		}
		l.add(savedLine());
		return l;
	}

	private static List<Seg> savedLine() {
		List<Seg> line = new ArrayList<>();
		line.add(new Seg("Reparatur ausgelöst: ", Role.LABEL));
		line.add(new Seg(Fmt.num(savedBlocks), Role.SUCCESS));
		if (brokenBlocks > 0)
			line.add(new Seg("  (" + Math.round(savedBlocks * 100.0 / brokenBlocks) + "% von " + Fmt.num(brokenBlocks)
					+ (brokenBlocks == 1 ? " Block)" : " Blöcken)"), Role.MUTED));
		return line;
	}
}
