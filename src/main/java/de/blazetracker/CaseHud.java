package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Liste links: wie viele Cases je Seltenheit + Total. */
public final class CaseHud extends HudBox {
	public static final CaseHud INSTANCE = new CaseHud();

	private CaseHud() {}

	@Override
	public String name() {
		return "Case-Tracker";
	}

	@Override
	public String key() {
		return "cases";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().caseHud;
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		List<List<Seg>> l = new ArrayList<>();
		l.add(List.of(new Seg("Cases", Role.LABEL)));
		for (CaseTracker.Rarity r : CaseTracker.Rarity.values()) {
			if (!CaseTracker.shown(r)) continue;
			l.add(List.of(new Seg(r.label + ": ", Role.NAME, r.color), new Seg(Fmt.num(CaseTracker.count(r)), Role.VALUE)));
		}
		l.add(List.of(new Seg("Total: ", Role.LABEL), new Seg(Fmt.num(CaseTracker.total()), Role.VALUE)));
		// geöffnete Kisten in der Warzone
		BlazeConfig cfg = BlazeConfig.get();
		int opened = cfg.wzChestsOpened + cfg.wzEnderOpened;
		if (cfg.caseShowChests || cfg.caseShowEnder || (cfg.caseShowPerChest && opened > 0)) l.add(List.of(new Seg(" ", Role.MUTED)));
		if (cfg.caseShowChests) l.add(List.of(new Seg("Kisten geöffnet: ", Role.MUTED), new Seg(Fmt.num(cfg.wzChestsOpened), Role.VALUE)));
		if (cfg.caseShowEnder) l.add(List.of(new Seg("Enderkisten geöffnet: ", Role.MUTED), new Seg(Fmt.num(cfg.wzEnderOpened), Role.VALUE)));
		if (cfg.caseShowPerChest && opened > 0) {
			String per = String.format(java.util.Locale.GERMANY, "%.2f", CaseTracker.total() / (double) opened);
			l.add(List.of(new Seg("Cases pro Kiste: ", Role.MUTED), new Seg(per, Role.VALUE)));
		}
		return l;
	}
}
