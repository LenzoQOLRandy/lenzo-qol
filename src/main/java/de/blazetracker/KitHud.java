package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Anzeige: Countdown bis das Kit wieder abgeholt werden kann, danach „Ready“. */
public final class KitHud extends HudBox {
	public static final KitHud INSTANCE = new KitHud();

	private KitHud() {}

	@Override
	public String name() {
		return "Kit-Timer";
	}

	@Override
	public String key() {
		return "kit";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().kitHud;
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		List<Seg> line = new ArrayList<>();
		line.add(new Seg("Kit: ", Role.LABEL));
		long ms = KitTracker.remainingMs();
		if (ms > 0) {
			long s = (ms + 999) / 1000;
			line.add(new Seg(String.format("%02d:%02d", s / 60, s % 60), Role.TIME));
			if (cfg.kitName != null && !cfg.kitName.isEmpty()) line.add(new Seg("  " + cfg.kitName, Role.MUTED));
		} else {
			line.add(new Seg("Ready", Role.SUCCESS));
		}
		return List.of(line);
	}
}
