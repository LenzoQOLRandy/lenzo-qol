package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Links: wer die letzten Chest-Booster gezündet hat (Uhrzeit, Spieler, Booster) – neueste oben. */
public final class ChestHistoryHud extends HudBox {
	public static final ChestHistoryHud INSTANCE = new ChestHistoryHud();
	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

	private ChestHistoryHud() {}

	@Override
	public String name() {
		return "Chest-Booster-History";
	}

	@Override
	public String key() {
		return "chesthistory";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().chestHistoryHud;
	}

	/** Eintrag merken (doppelte Chat-Nachricht innerhalb von 5 s wird ignoriert). */
	public static void record(String player, String booster) {
		BlazeConfig cfg = BlazeConfig.get();
		long now = System.currentTimeMillis();
		if (!cfg.chestHistory.isEmpty()) {
			BlazeConfig.BoosterUse last = cfg.chestHistory.get(cfg.chestHistory.size() - 1);
			if (last.player.equalsIgnoreCase(player) && now - last.at < 5000) return;
		}
		BlazeConfig.BoosterUse u = new BlazeConfig.BoosterUse();
		u.at = now;
		u.player = player;
		u.booster = booster;
		cfg.chestHistory.add(u);
		while (cfg.chestHistory.size() > 50) cfg.chestHistory.remove(0);
		cfg.save();
		INSTANCE.invalidate();
	}

	public static void clear() {
		BlazeConfig.get().chestHistory.clear();
		BlazeConfig.get().save();
		INSTANCE.invalidate();
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		List<List<Seg>> l = new ArrayList<>();
		l.add(List.of(new Seg("Chest-Booster", Role.LABEL), new Seg("  (letzte " + cfg.chestHistoryLines + ")", Role.MUTED)));
		var h = cfg.chestHistory;
		if (h.isEmpty()) {
			l.add(List.of(new Seg("Noch keiner gezündet", Role.MUTED)));
			return l;
		}
		int shown = 0;
		for (int i = h.size() - 1; i >= 0 && shown < cfg.chestHistoryLines; i--, shown++) {
			BlazeConfig.BoosterUse u = h.get(i);
			List<Seg> line = new ArrayList<>();
			line.add(new Seg((shown + 1) + ". ", Role.MUTED));
			line.add(new Seg(HM.format(Instant.ofEpochMilli(u.at)) + "  ", Role.TIME));
			BlazeConfig.EnemyTeam enemy = Enemies.teamOf(u.player);
			int col = enemy != null ? enemy.color : Enemies.inMyTeam(u.player) ? Enemies.myTeam().color : -1;
			line.add(col >= 0 ? new Seg(u.player, Role.NAME, col) : new Seg(u.player, Role.VALUE));
			// nur zeigen, wenn es nicht der normale „Chest Booster“ ist (z. B. andere Größe/Art)
			if (cfg.chestHistoryShowType && u.booster != null && !u.booster.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]", "").equals("chestbooster")) {
				line.add(new Seg("  " + u.booster, Role.MUTED));
			}
			l.add(line);
		}
		return l;
	}
}
