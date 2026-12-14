package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Anzeige „Wellen-Tracker“ (Standard nur auf der Island). */
public final class WaveHud extends HudBox {
	public static final WaveHud INSTANCE = new WaveHud();

	private WaveHud() {}

	@Override
	public String name() {
		return "Wellen-Tracker";
	}

	@Override
	public String key() {
		return "waves";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().waveHud;
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		BlazeConfig.WaveStats s = cfg.waveSession;
		WaveMachine m = WaveTracker.machine();
		long now = WaveTracker.now();
		List<List<Seg>> out = new ArrayList<>();

		List<Seg> head = new ArrayList<>();
		head.add(new Seg("Wellen-Tracker", Role.LABEL));
		if (WaveTracker.island() > 0) head.add(new Seg(" · Insel " + WaveTracker.island(), Role.MUTED));
		if (cfg.wavePaused) head.add(new Seg("  ❚❚ pausiert", Role.WARN));
		out.add(head);

		if (cfg.waveLineCurrent) {
			List<Seg> l = new ArrayList<>();
			switch (m.state()) {
				case WELLE -> {
					l.add(new Seg("▶ ", Role.SUCCESS));
					l.add(new Seg("Welle " + m.wave() + (m.total() > 0 ? "/" + m.total() : ""), Role.VALUE));
					l.add(new Seg(" · ", Role.MUTED));
					l.add(new Seg(Fmt.clock(m.waveElapsed(now) / 1_000_000L), Role.TIME));
					if (m.mobsLeft() >= 0) l.add(new Seg("   (" + m.mobsLeft() + "/" + m.mobsTotal() + " Mobs)", Role.MUTED));
				}
				case GESCHAFFT -> {
					l.add(new Seg("✔ Geschafft", Role.SUCCESS));
					if (m.lastRunNanos() > 0 && s.lastRunMs > 0) {
						l.add(new Seg(" in ", Role.MUTED));
						l.add(new Seg(Fmt.clock(s.lastRunMs), better(s) ? Role.SUCCESS : Role.WARN));
					}
					int next = m.nextInSec(now);
					if (next >= 0) {
						l.add(new Seg(" · nächster in ", Role.MUTED));
						l.add(new Seg(Fmt.clock(next * 1000L), Role.TIME));
					}
				}
				default -> l.add(new Seg("Warte auf Welle 1 …", Role.MUTED));
			}
			out.add(l);
		}
		if (cfg.waveLineRun) {
			List<Seg> l = new ArrayList<>();
			l.add(new Seg("Run ", Role.LABEL));
			long run = m.runElapsed(now) / 1_000_000L;
			if (run > 0) l.add(new Seg(Fmt.clock(run), Role.TIME));
			else if (s.lastRunMs > 0) l.add(new Seg(Fmt.clock(s.lastRunMs), better(s) ? Role.SUCCESS : Role.WARN));
			else l.add(new Seg("–", Role.MUTED));
			l.add(new Seg(" · Ø ", Role.MUTED));
			l.add(new Seg(s.runs > 0 ? Fmt.clock(s.avgRunMs()) : "–", Role.VALUE));
			l.add(new Seg(" · Best ", Role.MUTED));
			l.add(new Seg(s.bestRunMs > 0 ? Fmt.clock(s.bestRunMs) : "–", Role.VALUE));
			out.add(l);
		}
		if (cfg.waveLineWaves) {
			List<Seg> l = new ArrayList<>();
			int n = Math.max(3, Math.max(m.total(), lastWaveWithData(s)));
			for (int i = 0; i < n && i < WaveMachine.MAX_WAVES; i++) {
				if (i > 0) l.add(new Seg(" · ", Role.MUTED));
				l.add(new Seg("W" + (i + 1) + " Ø ", Role.LABEL));
				l.add(new Seg(s.waveCount[i] > 0 ? Fmt.clock(s.avgWaveMs(i)) : "–", Role.VALUE));
			}
			out.add(l);
		}
		if (cfg.waveLineTotals) {
			List<Seg> l = new ArrayList<>();
			l.add(new Seg("Runs ", Role.LABEL));
			l.add(new Seg(Fmt.num(s.runs), Role.VALUE));
			l.add(new Seg(" · Wellen ", Role.LABEL));
			l.add(new Seg(Fmt.num(s.waves), Role.VALUE));
			if (s.activeMs > 60_000 && s.runs > 0) {
				l.add(new Seg(" · ", Role.MUTED));
				l.add(new Seg(Fmt.dec(s.runs * 3_600_000.0 / s.activeMs, 1) + " Runs/h", Role.VALUE));
			}
			if (s.aborts > 0) l.add(new Seg(" · " + s.aborts + " abgebr.", Role.WARN));
			out.add(l);
		}
		return out;
	}

	/** Letzter Run besser (schneller) als der Durchschnitt? */
	private static boolean better(BlazeConfig.WaveStats s) {
		return s.runs <= 1 || s.lastRunMs <= s.avgRunMs();
	}

	private static int lastWaveWithData(BlazeConfig.WaveStats s) {
		int n = 0;
		for (int i = 0; i < s.waveCount.length; i++) if (s.waveCount[i] > 0) n = i + 1;
		return n;
	}
}
