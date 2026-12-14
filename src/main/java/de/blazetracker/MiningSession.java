package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/**
 * Mining-Session: zählt Gems aus neu eingesammelten Items (laut Preisliste), Schatzkisten aus dem Chat
 * und rechnet auf Gems pro Stunde hoch.
 *
 * Gezählt wird nur, wenn der Inventarwert steigt, während KEIN Container offen ist (= Aufsammeln).
 * Craften, Kisten, Shop-Menüs und Verkaufen verfälschen den Wert dadurch nicht.
 */
public final class MiningSession {
	static final String CHEST_TRIGGER = "du hast eine schatzkiste gefunden";
	private static final int GRACE_TICKS = 10;

	private static java.util.Map<net.minecraft.world.item.Item, Integer> prevCounts;
	private static long lastVersion = -1;
	private static final java.util.Map<String, String> NAMES = new java.util.HashMap<>();
	private static Player prevPlayer;
	private static int grace;
	private static long lastNanos;
	private static long lastSave;
	private static boolean changed;

	private MiningSession() {}

	public enum Status { WAITING, RUNNING, AFK, PAUSED }

	public static void tick(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		long now = System.nanoTime();
		long dtMs = lastNanos == 0 ? 0 : Math.min((now - lastNanos) / 1_000_000L, 1000);
		lastNanos = now;

		Player p = mc.player;
		if (p == null) { prevCounts = null; prevPlayer = null; return; }
		if (p != prevPlayer) { prevPlayer = p; prevCounts = null; }   // neue Welt / Server / Respawn

		if (status() == Status.RUNNING && !mc.isPaused()) cfg.sessionMs += dtMs;

		boolean inContainer = mc.gui.screen() instanceof AbstractContainerScreen<?>;
		if (inContainer) grace = GRACE_TICKS;
		else if (grace > 0) grace--;

		// Zuwachs pro Item (laut Preisliste) – nur wenn kein Container offen ist (= aufgesammelt/abgebaut)
		if (InvSnapshot.version() != lastVersion) {
			lastVersion = InvSnapshot.version();
			var cur = InvSnapshot.priced();
			if (prevCounts != null && !inContainer && grace == 0 && !cfg.sessionPaused) {
				long gained = 0;
				for (var e : cur.entrySet()) {
					int delta = e.getValue() - prevCounts.getOrDefault(e.getKey(), 0);
					if (delta <= 0) continue;
					long gems = (long) delta * ItemPrices.priceOf(e.getKey());
					gained += gems;
					cfg.sessionByItem.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getKey()).toString(), gems, Long::sum);
				}
				if (gained > 0) {
					cfg.sessionGems += gained;
					cfg.sessionLastGain = System.currentTimeMillis();
					changed = true;
				}
			}
			prevCounts = cur;
		}

		// gebündelt speichern (Beenden/Disconnect speichert sofort)
		if (changed) {
			cfg.saveLater();
			changed = false;
		}
	}

	public static void onMessage(Component message) {
		String text = ChatFormatting.stripFormatting(message.getString());
		if (text == null || !text.toLowerCase(Locale.ROOT).contains(CHEST_TRIGGER)) return;
		BlazeConfig cfg = BlazeConfig.get();
		if (cfg.sessionPaused) return;
		cfg.sessionChests++;
		cfg.sessionLastGain = System.currentTimeMillis();
		cfg.save();
	}

	public static Status status() {
		BlazeConfig cfg = BlazeConfig.get();
		if (cfg.sessionPaused) return Status.PAUSED;
		if (cfg.sessionLastGain == 0) return Status.WAITING;
		if (System.currentTimeMillis() - cfg.sessionLastGain > cfg.sessionAfkSeconds * 1000L) return Status.AFK;
		return Status.RUNNING;
	}

	/** Gems pro Stunde, -1 wenn noch zu wenig Daten (unter 10 Sekunden). */
	public static long gemsPerHour() {
		BlazeConfig cfg = BlazeConfig.get();
		if (cfg.sessionMs < 10_000) return -1;
		return cfg.sessionGems * 3_600_000L / cfg.sessionMs;
	}

	/** Pausieren / fortsetzen. Gibt true zurück, wenn jetzt pausiert. */
	public static boolean togglePause() {
		BlazeConfig cfg = BlazeConfig.get();
		cfg.sessionPaused = !cfg.sessionPaused;
		if (!cfg.sessionPaused) cfg.sessionLastGain = System.currentTimeMillis();   // Uhr läuft direkt weiter
		cfg.save();
		return cfg.sessionPaused;
	}

	/** Gems pro Stunde für einen Teilbetrag, -1 wenn noch zu wenig Daten. */
	public static long perHour(long gems) {
		BlazeConfig cfg = BlazeConfig.get();
		if (cfg.sessionMs < 10_000) return -1;
		return gems * 3_600_000L / cfg.sessionMs;
	}

	/** Deutscher Anzeigename einer Item-ID (gecacht). */
	public static String itemName(String id) {
		return NAMES.computeIfAbsent(id, k -> {
			var ident = net.minecraft.resources.Identifier.tryParse(k);
			if (ident == null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(ident)) return k;
			return new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(ident)).getHoverName().getString();
		});
	}

	public static void reset() {
		DurabilityHud.resetSaved();
		BlazeConfig cfg = BlazeConfig.get();
		cfg.sessionGems = 0;
		cfg.sessionChests = 0;
		cfg.sessionMs = 0;
		cfg.sessionLastGain = 0;
		cfg.sessionByItem.clear();
		prevCounts = null;
		cfg.save();
	}
}
