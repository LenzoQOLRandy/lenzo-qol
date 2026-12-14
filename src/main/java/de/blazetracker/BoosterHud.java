package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Anzeige: Status des zuletzt aktivierten Boosters. */
public final class BoosterHud extends HudBox {
	public static final BoosterHud INSTANCE = new BoosterHud();
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

	private BoosterHud() {}

	@Override
	public String name() {
		return "Booster-Anzeige";
	}

	/** Ausblenden, wenn der letzte Booster länger als die eingestellte Zeit vorbei ist (bzw. noch keiner war). */
	@Override
	public boolean visible() {
		if (!enabled()) return false;
		BlazeConfig cfg = BlazeConfig.get();
		if (cfg.boosterHideMinutes <= 0) return true;
		if (!BoosterTracker.seen()) return false;
		return System.currentTimeMillis() - cfg.boosterEnd <= cfg.boosterHideMinutes * 60_000L;
	}

	@Override
	public String key() {
		return "booster";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().boosterHud;
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		List<List<Seg>> l = new ArrayList<>();
		if (!BoosterTracker.seen()) {
			l.add(List.of(new Seg("Kein Booster", Role.MUTED)));
			l.add(List.of(new Seg("Status: ", Role.MUTED), new Seg("Bereit", Role.SUCCESS)));
			return l;
		}
		String end = CLOCK.format(Instant.ofEpochMilli(cfg.boosterEnd)) + " Uhr";
		if (BoosterTracker.active()) {
			long s = (BoosterTracker.remainingMs() + 999) / 1000;
			l.add(List.of(new Seg("Aktiviert", Role.SUCCESS)));
			l.add(List.of(new Seg("Status: ", Role.MUTED), new Seg("Aktiv", Role.SUCCESS)));
			l.add(List.of(new Seg("Verbleibende Zeit: ", Role.MUTED), new Seg(String.format("%02d:%02d", s / 60, s % 60), Role.TIME)));
			l.add(List.of(new Seg("Läuft bis: ", Role.MUTED), new Seg(end, Role.TIME)));
		} else {
			l.add(List.of(new Seg("Abgelaufen", Role.WARN)));
			l.add(List.of(new Seg("Status: ", Role.MUTED), new Seg("Bereit", Role.SUCCESS)));
			l.add(List.of(new Seg("Abgelaufen um: ", Role.MUTED), new Seg(end, Role.TIME)));
		}
		l.add(List.of());
		l.add(List.of(new Seg("Zünder: ", Role.MUTED), new Seg(cfg.boosterBy == null ? "?" : cfg.boosterBy, Role.NAME)));
		return l;
	}
}
