package de.blazetracker.discord;

import de.blazetracker.BlazeConfig;
import de.blazetracker.ui.UiDraw;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;

import java.net.URI;
import java.util.function.LongSupplier;

/**
 * 3.3: Discord-Link-Erinnerung – alle 30 Minuten (einstellbar) eine Zeile mit klickbarem Link
 * <b>nur im eigenen Chat</b> ({@code addClientSystemMessage}). Es geht nichts an den Server, niemand sonst sieht sie.
 * Der Klick öffnet nichts von selbst: Minecraft fragt wie immer „Link öffnen?“.
 */
public final class DiscordReminder {
	private DiscordReminder() {}

	public static final String DEFAULT_LINK = "https://discord.gg/RandyMC";
	public static final String DEFAULT_TEXT = "Komm auf unseren Discord:";
	/** Höchstens so lange wartet eine fällige Zeile, solange ein Menü offen ist. */
	public static final long MAX_WAIT_MS = 5 * 60_000L;

	/**
	 * Zählt Spielzeit (nur in einer Welt, nicht im Hauptmenü) und meldet, wann die Zeile kommt.
	 * Ohne Minecraft-Klassen, damit der Selbsttest sie mit einer Test-Uhr prüfen kann.
	 */
	public static final class Timer {
		private long playedMs, waitedMs, lastMs = -1;
		private boolean due;

		/**
		 * Einmal pro Tick aufrufen. {@code true} = Zeile jetzt zeigen.
		 * @param counting in einer Welt (auf RandyMC, falls „Nur auf RandyMC“) – sonst läuft die Zeit nicht
		 * @param menuOpen Kiste o. Ä. offen: fällige Zeile wartet, bis es zu ist (höchstens 5 Minuten)
		 */
		public boolean tick(long nowMs, boolean counting, boolean menuOpen, int intervalMinutes) {
			long dt = lastMs < 0 ? 0 : Math.clamp(nowMs - lastMs, 0, 5_000);   // Hänger/Uhr-Sprünge nicht mitzählen
			lastMs = nowMs;
			if (!counting) return false;
			playedMs += dt;
			if (!due && playedMs >= Math.max(1, intervalMinutes) * 60_000L) {
				due = true;
				waitedMs = 0;
			}
			if (!due) return false;
			if (menuOpen && waitedMs < MAX_WAIT_MS) {
				waitedMs += dt;
				return false;
			}
			due = false;
			playedMs = 0;
			return true;
		}

		public long playedMs() {
			return playedMs;
		}

		public boolean due() {
			return due;
		}

		public void reset() {
			playedMs = 0;
			waitedMs = 0;
			due = false;
			lastMs = -1;
		}
	}

	private static final Timer TIMER = new Timer();
	/** Uhr (Tests können sie vorspulen). */
	static LongSupplier clock = System::currentTimeMillis;
	/** Wie oft die Zeile schon gezeigt wurde (für Tests). */
	static int shown;

	/** Jeden Client-Tick (billig: ein paar Vergleiche). */
	public static void tick(Minecraft mc) {
		BlazeConfig c = BlazeConfig.get();
		boolean inWorld = mc.player != null && mc.level != null;
		boolean counting = c.discordRemind && inWorld && (!c.discordRemindOnlyRandy || DiscordAlerts.onRandy());
		boolean menuOpen = mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen);
		if (TIMER.tick(clock.getAsLong(), counting, menuOpen, c.discordRemindMinutes)) show(mc);
	}

	/** Zeile jetzt im eigenen Chat zeigen (auch Knopf „Jetzt anzeigen“). */
	public static boolean show(Minecraft mc) {
		if (mc.player == null) return false;
		BlazeConfig c = BlazeConfig.get();
		mc.gui.hud.getChat().addClientSystemMessage(line(c.discordRemindText, c.discordRemindLink));
		shown++;
		if (c.discordRemindSound) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, 0.35f));
		return true;
	}

	/** Nur {@code https://}-Links; sonst der Standard-Link. */
	public static String safeLink(String link) {
		if (link == null) return DEFAULT_LINK;
		String l = link.strip();
		if (!l.toLowerCase(java.util.Locale.ROOT).startsWith("https://") || l.length() > 200 || l.contains(" ")) return DEFAULT_LINK;
		try {
			URI u = URI.create(l);
			return u.getHost() == null ? DEFAULT_LINK : l;
		} catch (IllegalArgumentException e) {
			return DEFAULT_LINK;
		}
	}

	/** „[Lenzo] » Komm auf unseren Discord: discord.gg/RandyMC“ – Link blau, unterstrichen, anklickbar. */
	public static MutableComponent line(String text, String link) {
		String url = safeLink(link);
		String shown = url.replaceFirst("(?i)^https://(www\\.)?", "");
		String t = text == null || text.isBlank() ? DEFAULT_TEXT : text.strip();
		int accent = UiDraw.accent() & 0xFFFFFF;
		return Component.literal("[Lenzo]").withStyle(s -> s.withColor(accent).withBold(true))
				.append(Component.literal(" » ").withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.literal(t + " ").withStyle(ChatFormatting.WHITE))
				.append(Component.literal(shown).withStyle(s -> s.withColor(0x5599FF).withUnderlined(true)
						.withClickEvent(new ClickEvent.OpenUrl(URI.create(url)))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Klicken zum Öffnen")))));
	}

	/** Restzeit bis zur nächsten Zeile in Minuten (für das Menü). */
	public static long minutesLeft() {
		long total = Math.max(1, BlazeConfig.get().discordRemindMinutes) * 60_000L;
		return Math.max(0, (total - TIMER.playedMs() + 59_999) / 60_000L);
	}
}
