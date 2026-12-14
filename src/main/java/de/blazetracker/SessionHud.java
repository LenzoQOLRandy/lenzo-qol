package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Anzeige rechts oben: Gems/h, Session-Gems, Schatzkisten, Zeit. */
public final class SessionHud extends HudBox {
	public static final SessionHud INSTANCE = new SessionHud();

	private SessionHud() {}

	@Override
	public String name() {
		return "Mining-Session";
	}

	@Override
	public String key() {
		return "session";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().sessionHud;
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		List<List<Seg>> l = new ArrayList<>();
		l.add(List.of(new Seg("Mining-Session", Role.LABEL)));
		long ph = MiningSession.gemsPerHour();
		l.add(List.of(new Seg("Gems/h: ", Role.MUTED), new Seg(ph < 0 ? "–" : Fmt.num(ph), Role.VALUE)));
		// Aufschlüsselung: welches Erz wie viel pro Stunde bringt
		if (cfg.sessionBreakdown && !cfg.sessionByItem.isEmpty()) {
			var list = new ArrayList<>(cfg.sessionByItem.entrySet());
			list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
			long total = 0, rest = 0;
			for (var e : list) total += e.getValue();
			for (int i = 0; i < list.size(); i++) {
				var e = list.get(i);
				if (i >= cfg.sessionBreakdownLines) { rest += e.getValue(); continue; }
				long eph = MiningSession.perHour(e.getValue());
				List<Seg> line = new ArrayList<>();
				line.add(new Seg("  " + MiningSession.itemName(e.getKey()) + ": ", Role.MUTED));
				line.add(new Seg(eph < 0 ? "–" : Fmt.num(eph), Role.VALUE));
				line.add(new Seg("/h", Role.MUTED));
				if (cfg.sessionBreakdownPercent && total > 0) line.add(new Seg("  " + Math.round(e.getValue() * 100.0 / total) + "%", Role.MUTED));
				l.add(line);
			}
			if (rest > 0 && cfg.sessionBreakdownRest) {
				long rph = MiningSession.perHour(rest);
				l.add(List.of(new Seg("  Rest: ", Role.MUTED), new Seg(rph < 0 ? "–" : Fmt.num(rph), Role.VALUE), new Seg("/h", Role.MUTED)));
			}
		}
		l.add(List.of(new Seg("Session: ", Role.MUTED), new Seg(Fmt.num(cfg.sessionGems), Role.VALUE), new Seg(" Gems", Role.MUTED)));
		l.add(List.of(new Seg("Schatzkisten: ", Role.MUTED), new Seg(String.valueOf(cfg.sessionChests), Role.TIME)));
		String st = switch (MiningSession.status()) {
			case WAITING -> "  (wartet)";
			case AFK -> "  (inaktiv)";
			case PAUSED -> "  ⏸ pausiert";
			case RUNNING -> "";
		};
		l.add(List.of(new Seg("Zeit: ", Role.MUTED), new Seg(Fmt.duration(cfg.sessionMs), Role.VALUE), new Seg(st, Role.MUTED)));
		return l;
	}
}
