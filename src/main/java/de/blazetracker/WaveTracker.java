package de.blazetracker;

import de.blazetracker.mixin.BossHealthOverlayAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Insel-Wellen-Tracker: liest die Bossleiste („Welle 2/3 » 4/5 Mobs“, „Geschafft » Neuer Kampf in 0:18“) und die
 * Chat-Zeile „Welle 3 beginnt!“ und misst Wellen- und Run-Zeiten. Nur lesen – nichts wird gesendet oder geklickt.
 */
public final class WaveTracker {
	private static final long AFK_NANOS = 120 * WaveMachine.SEC;
	private static final Pattern ISLAND_NO = Pattern.compile("(?i)\\b(?:insel|island)[\\s_#-]*(\\d{1,2})\\b");

	private static final WaveMachine MACHINE = new WaveMachine(new Stats());
	/** Uhr in Nanosekunden, die bei pausiertem Spiel steht. */
	private static long clock, lastNano;
	private static long lastChange;
	private static String lastText = "";
	private static int tick, island;
	private static final Set<String> UNKNOWN = new HashSet<>();

	private WaveTracker() {}

	public static WaveMachine machine() {
		return MACHINE;
	}

	/** Aktuelle Uhrzeit des Trackers (auch zwischen zwei Ticks). */
	public static long now() {
		Minecraft mc = Minecraft.getInstance();
		return lastNano == 0 || mc.isPaused() ? clock : clock + Math.min(System.nanoTime() - lastNano, WaveMachine.SEC);
	}

	public static int island() {
		return island;
	}

	public static void tick(Minecraft mc) {
		long n = System.nanoTime();
		long dt = lastNano == 0 ? 0 : Math.min(n - lastNano, 60 * WaveMachine.SEC);
		lastNano = n;
		boolean paused = mc.isPaused();
		if (!paused) clock += dt;
		if (mc.player == null || mc.level == null) return;
		boolean onIsland = Areas.current() == Areas.Area.ISLAND;

		// aktive Zeit (Kampf + Wartezeit, ohne AFK) für Runs/h
		if (!paused && onIsland && MACHINE.state() != WaveMachine.State.BEREIT && clock - lastChange < AFK_NANOS) {
			long ms = dt / 1_000_000L;
			BlazeConfig cfg = BlazeConfig.get();
			if (!cfg.wavePaused) cfg.waveSession.activeMs += ms;
			cfg.waveTotal.activeMs += ms;
			BlazeConfig.WaveStats is = islandStats();
			if (is != null) is.activeMs += ms;
		}

		// höchstens 4× pro Sekunde lesen (Leistungsmodus: 2×)
		if (tick++ % Perf.interval(5) != 0) return;
		if (onIsland) island = detectIsland(mc);
		boolean bar = false;
		try {
			var events = ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).blazetracker$getEvents();
			for (LerpingBossEvent e : List.copyOf(events.values())) {
				String text = strip(e.getName().getString());
				if (text.isEmpty()) continue;
				if (MACHINE.onBar(text, clock)) {
					bar = true;
					if (!text.equals(lastText)) { lastText = text; lastChange = clock; }
				} else if (onIsland) {
					logUnknown(text);
				}
			}
		} catch (Exception ignored) {
		}
		MACHINE.tick(clock, bar, onIsland, mc.player.isDeadOrDying());
	}

	/** Chat-Zeile „Welle 3 beginnt!“ als genauerer Startzeitpunkt. */
	public static void onChat(Component message) {
		String t = strip(message.getString());
		if (!t.contains("elle")) return;
		MACHINE.onChat(t, now());
		lastChange = now();
	}

	public static void onDisconnect() {
		MACHINE.abort("Verbindung getrennt");
	}

	private static void logUnknown(String text) {
		if (text.startsWith("Boss-Chance")) return;
		String key = text.replaceAll("\\d+", "#");
		if (UNKNOWN.size() < 200 && UNKNOWN.add(key)) BlazeTrackerClient.LOGGER.info("[Wellen] unbekannt: {}", text);
	}

	static String strip(String s) {
		String t = ChatFormatting.stripFormatting(s);
		return t == null ? "" : t.replace(' ', ' ').strip();
	}

	/** Insel-Nummer aus dem Biom (z. B. randy:island_5) oder der Sidebar („Insel 5“), sonst 0. */
	private static int detectIsland(Minecraft mc) {
		Matcher m = ISLAND_NO.matcher(Areas.biomeId().replace(':', ' ').replace('/', ' '));
		if (m.find()) return Integer.parseInt(m.group(1));
		for (String l : Sidebar.lines(mc)) {
			m = ISLAND_NO.matcher(l);
			if (m.find()) return Integer.parseInt(m.group(1));
		}
		return 0;
	}

	private static BlazeConfig.WaveStats islandStats() {
		if (island <= 0) return null;
		return BlazeConfig.get().waveByIsland.computeIfAbsent(String.valueOf(island), k -> {
			BlazeConfig.WaveStats w = new BlazeConfig.WaveStats();
			w.fix();
			return w;
		});
	}

	public static void resetSession() {
		BlazeConfig cfg = BlazeConfig.get();
		cfg.waveSession = new BlazeConfig.WaveStats();
		cfg.save();
	}

	public static boolean togglePause() {
		BlazeConfig cfg = BlazeConfig.get();
		cfg.wavePaused = !cfg.wavePaused;
		cfg.save();
		return cfg.wavePaused;
	}

	/** Alle Statistiken (Session, gesamt, je Insel, Verlauf) löschen. */
	public static void resetAll() {
		BlazeConfig cfg = BlazeConfig.get();
		cfg.waveSession = new BlazeConfig.WaveStats();
		cfg.waveTotal = new BlazeConfig.WaveStats();
		cfg.waveByIsland.clear();
		cfg.waveHistory.clear();
		cfg.save();
	}

	// ------------------------------------------------------------------ Statistik

	private static final class Stats implements WaveMachine.Listener {
		private static List<BlazeConfig.WaveStats> targets() {
			BlazeConfig cfg = BlazeConfig.get();
			java.util.ArrayList<BlazeConfig.WaveStats> l = new java.util.ArrayList<>();
			if (!cfg.wavePaused) l.add(cfg.waveSession);
			l.add(cfg.waveTotal);
			BlazeConfig.WaveStats is = islandStats();
			if (is != null) l.add(is);
			return l;
		}

		@Override
		public void waveDone(int n, long nanos) {
			for (BlazeConfig.WaveStats s : targets()) s.waves++;
			BlazeConfig.get().saveLater();
		}

		@Override
		public void runDone(long nanos, long[] waveNanos) {
			BlazeConfig cfg = BlazeConfig.get();
			long ms = nanos / 1_000_000L;
			boolean newBest = cfg.waveTotal.bestRunMs == 0 || ms < cfg.waveTotal.bestRunMs;
			for (BlazeConfig.WaveStats s : targets()) {
				s.runs++;
				s.lastRunMs = ms;
				s.sumRunMs += ms;
				if (s.bestRunMs == 0 || ms < s.bestRunMs) s.bestRunMs = ms;
				for (int i = 0; i < waveNanos.length && i < WaveMachine.MAX_WAVES; i++) {
					long w = waveNanos[i] / 1_000_000L;
					if (w <= 0) continue;
					s.waveSumMs[i] += w;
					s.waveCount[i]++;
					if (s.waveBestMs[i] == 0 || w < s.waveBestMs[i]) s.waveBestMs[i] = w;
				}
			}
			BlazeConfig.WaveRun r = new BlazeConfig.WaveRun();
			r.at = System.currentTimeMillis();
			r.island = island;
			r.totalMs = ms;
			r.wavesMs = new long[waveNanos.length];
			for (int i = 0; i < waveNanos.length; i++) r.wavesMs[i] = waveNanos[i] / 1_000_000L;
			cfg.waveHistory.add(0, r);
			while (cfg.waveHistory.size() > 20) cfg.waveHistory.remove(cfg.waveHistory.size() - 1);
			cfg.saveLater();

			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			BlazeConfig.WaveStats ses = cfg.waveSession;
			if (cfg.waveChat) {
				StringBuilder w = new StringBuilder();
				for (int i = 0; i < r.wavesMs.length; i++) {
					if (r.wavesMs[i] <= 0) continue;
					if (w.length() > 0) w.append(" · ");
					w.append("W").append(i + 1).append(' ').append(Fmt.clock(r.wavesMs[i]));
				}
				long avg = ses.avgRunMs() > 0 ? ses.avgRunMs() : cfg.waveTotal.avgRunMs();
				int no = cfg.wavePaused ? cfg.waveTotal.runs : ses.runs;
				mc.player.sendSystemMessage(Component.literal("[Wellen] ").withStyle(ChatFormatting.DARK_AQUA)
						.append(Component.literal("Run #" + no + " in ").withStyle(ChatFormatting.GRAY))
						.append(Component.literal(Fmt.clock(ms)).withStyle(ms <= avg ? ChatFormatting.GREEN : ChatFormatting.RED))
						.append(Component.literal(" (Ø " + Fmt.clock(avg) + ")" + (w.length() > 0 ? " – " + w : "")).withStyle(ChatFormatting.GRAY))
						.append(newBest && cfg.waveTotal.runs > 1 ? Component.literal("  Neue Bestzeit!").withStyle(ChatFormatting.GOLD) : Component.empty()));
			}
			if (newBest && cfg.waveBestSound && cfg.waveTotal.runs > 1) {
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.4f, 0.8f));
			}
		}

		@Override
		public void aborted(String reason) {
			for (BlazeConfig.WaveStats s : targets()) s.aborts++;
			BlazeConfig.get().saveLater();
			BlazeTrackerClient.LOGGER.info("[Wellen] Run abgebrochen: {}", reason);
		}

		@Override
		public void waited(long nanos) {
			long ms = nanos / 1_000_000L;
			if (ms <= 0 || ms > 30 * 60_000L) return;
			for (BlazeConfig.WaveStats s : targets()) { s.waitSumMs += ms; s.waitCount++; }
		}
	}
}
