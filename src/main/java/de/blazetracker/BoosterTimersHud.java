package de.blazetracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Anzeige: alle laufenden Booster mit Restzeit (Minen, Angel, Insel, Doppel-XP, Chest). */
public final class BoosterTimersHud extends HudBox {
	public static final BoosterTimersHud INSTANCE = new BoosterTimersHud();

	private BoosterTimersHud() {}

	@Override
	public String name() {
		return "Booster-Timer";
	}

	@Override
	public String key() {
		return "boostertimers";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().boosterTimersHud;
	}

	/** Nur zeigen, wenn mindestens ein Booster läuft. */
	@Override
	public boolean visible() {
		return enabled() && !BoosterTimers.active().isEmpty();
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		List<List<Seg>> l = new ArrayList<>();
		l.add(List.of(new Seg("Booster", Role.LABEL)));
		List<BoosterTimers.Type> act = BoosterTimers.active();
		if (act.isEmpty()) {
			l.add(List.of(new Seg("keiner aktiv", Role.MUTED)));
			return l;
		}
		for (BoosterTimers.Type t : act) {
			long ms = BoosterTimers.remainingMs(t);
			l.add(List.of(new Seg(t.shortLabel + ": ", Role.MUTED), new Seg(BoosterTimers.mmss(ms), ms < 60_000 ? Role.WARN : Role.TIME)));
		}
		return l;
	}
}
