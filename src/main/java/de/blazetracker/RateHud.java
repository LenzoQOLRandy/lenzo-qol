package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Anzeige links: Items pro Stunde je Sorte (Angelmine bzw. Island). */
public final class RateHud extends HudBox {
	public static final RateHud FISHING = new RateHud(ItemRateTracker.FISHING, "fishing");
	public static final RateHud ISLAND = new RateHud(ItemRateTracker.ISLAND, "island");

	private final ItemRateTracker tr;
	private final String key;

	private RateHud(ItemRateTracker tr, String key) {
		this.tr = tr;
		this.key = key;
	}

	@Override
	public String name() {
		return tr.title;
	}

	@Override
	public String key() {
		return key;
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return tr == ItemRateTracker.FISHING ? BlazeConfig.get().fishHud : BlazeConfig.get().islandHud;
	}

	private static String ph(long v) {
		return v < 0 ? "–" : Fmt.num(v);
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		List<List<Seg>> l = new ArrayList<>();
		l.add(List.of(new Seg(tr.title, Role.LABEL)));
		var list = tr.sorted();
		if (list.isEmpty()) {
			l.add(List.of(new Seg(tr == ItemRateTracker.FISHING ? "Noch nichts geangelt" : "Noch keine Belohnung", Role.MUTED)));
		}
		int shown = 0;
		long rest = 0;
		for (Map.Entry<String, Long> e : list) {
			if (shown >= cfg.rateMaxLines) { rest += e.getValue(); continue; }
			l.add(List.of(new Seg(tr.label(e.getKey()) + ": ", Role.NAME, tr.color(e.getKey())),
					new Seg(ph(tr.perHour(e.getValue())), Role.VALUE), new Seg("/h", Role.MUTED),
					new Seg("  (" + Fmt.num(e.getValue()) + ")", Role.MUTED)));
			shown++;
		}
		if (rest > 0) l.add(List.of(new Seg("Rest: ", Role.MUTED), new Seg(ph(tr.perHour(rest)), Role.VALUE), new Seg("/h", Role.MUTED)));
		if (cfg.rateShowTotal && !list.isEmpty()) {
			long t = tr.total();
			l.add(List.of(new Seg("Gesamt: ", Role.LABEL), new Seg(ph(tr.perHour(t)), Role.VALUE), new Seg("/h", Role.MUTED),
					new Seg("  (" + Fmt.num(t) + ")", Role.MUTED)));
		}
		l.add(List.of(new Seg("Zeit: ", Role.MUTED), new Seg(Fmt.duration(tr.data().ms), Role.VALUE), new Seg(tr.statusText(), Role.MUTED)));
		return l;
	}
}
