package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Gegner-Teams: Namen in der Tab-Liste einfärben, zählen und per /gegner auflisten. */
public final class Enemies {
	/** AFK-Abzeichen aus der RandyMC-Schrift (randy:icons, afk.png). */
	public static final char AFK_GLYPH = '';

	private Enemies() {}

	public static List<BlazeConfig.EnemyTeam> teams() {
		return BlazeConfig.get().enemyTeams;
	}

	public static String nameOf(PlayerInfo p) {
		return p.getProfile().name();
	}

	private static final java.util.regex.Pattern AFK = java.util.regex.Pattern.compile("\\bAFK\\b");
	/** Ergebnis pro Anzeigename merken – der Name-Component wechselt nur, wenn der Server ihn ändert. */
	private static final Map<Component, Boolean> AFK_CACHE = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	public static boolean isAfk(PlayerInfo p) {
		Component d = p.getTabListDisplayName();
		if (d == null) return false;
		Boolean c = AFK_CACHE.get(d);
		if (c != null) return c;
		String s = d.getString();
		boolean afk = s.indexOf(AFK_GLYPH) >= 0 || AFK.matcher(s).find();
		AFK_CACHE.put(d, afk);
		return afk;
	}

	/** Team eines Spielers (Name ohne Groß/Klein), oder null. */
	public static BlazeConfig.EnemyTeam teamOf(String player) {
		if (player == null) return null;
		for (BlazeConfig.EnemyTeam t : teams()) {
			for (String n : t.players) if (n.equalsIgnoreCase(player)) return t;
		}
		return null;
	}

	/** Spieler aus der Tab-Liste, die in einem Gegner-Team stehen (Team → Namen). */
	public static Map<BlazeConfig.EnemyTeam, List<String>> onlineByTeam() {
		Map<BlazeConfig.EnemyTeam, List<String>> out = new LinkedHashMap<>();
		for (BlazeConfig.EnemyTeam t : teams()) out.put(t, new ArrayList<>());
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return out;
		Collection<PlayerInfo> players = mc.getConnection().getListedOnlinePlayers();
		for (PlayerInfo p : players) {
			String n = nameOf(p);
			BlazeConfig.EnemyTeam t = teamOf(n);
			if (t != null && !out.get(t).contains(n)) out.get(t).add(n);
		}
		return out;
	}

	public static int onlineCount() {
		int c = 0;
		for (List<String> l : onlineByTeam().values()) c += l.size();
		return c;
	}

	public static PlayerInfo infoOf(String player) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || player == null) return null;
		for (PlayerInfo p : mc.getConnection().getListedOnlinePlayers()) {
			if (nameOf(p).equalsIgnoreCase(player)) return p;
		}
		return null;
	}

	public static boolean isOnline(String player) {
		return infoOf(player) != null;
	}

	public static boolean isAfk(String player) {
		PlayerInfo p = infoOf(player);
		return p != null && isAfk(p);
	}

	public static BlazeConfig.EnemyTeam myTeam() {
		return BlazeConfig.get().myTeam;
	}

	public static boolean inMyTeam(String player) {
		for (String n : myTeam().players) if (n.equalsIgnoreCase(player)) return true;
		return false;
	}

	/** Namen als Chat-Text: online in Teamfarbe, AFK grau + „💤“, getrennt mit Kommas. */
	private static MutableComponent nameList(List<String> names, int color) {
		MutableComponent c = Component.empty();
		for (int i = 0; i < names.size(); i++) {
			String n = names.get(i);
			if (i > 0) c.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
			if (isAfk(n)) c.append(Component.literal(n + " (AFK)").withStyle(st -> st.withColor(0x8A8A8A).withItalic(true)));
			else c.append(Component.literal(n).withStyle(st -> st.withColor(color)));
		}
		return c;
	}

	/** „3/7 online · 1 AFK“ */
	private static String counts(List<String> online, int total) {
		long afk = online.stream().filter(Enemies::isAfk).count();
		return online.size() + "/" + total + " online" + (afk > 0 ? " · " + afk + " AFK" : "");
	}

	/** Ausgabe für /team. */
	public static void printTeam(Minecraft mc) {
		if (mc.player == null) return;
		BlazeConfig.EnemyTeam t = myTeam();
		if (t.players.isEmpty()) {
			mc.player.sendSystemMessage(Component.literal("Noch keine Team-Mitglieder eingetragen – Menü (K) → Team").withStyle(ChatFormatting.GRAY));
			return;
		}
		List<String> on = new ArrayList<>(), off = new ArrayList<>();
		for (String n : t.players) (isOnline(n) ? on : off).add(n);
		long afk = on.stream().filter(Enemies::isAfk).count();
		mc.player.sendSystemMessage(Component.literal("🛡 ").withStyle(st -> st.withColor(t.color))
				.append(Component.literal(t.name).withStyle(st -> st.withColor(t.color).withBold(true)))
				.append(Component.literal(" · " + (on.size() - afk) + " aktiv" + (afk > 0 ? ", " + afk + " AFK" : "") + ", " + off.size() + " offline")
						.withStyle(ChatFormatting.GRAY)));
		if (!on.isEmpty()) mc.player.sendSystemMessage(Component.literal(" Online: ").withStyle(ChatFormatting.GREEN).append(nameList(on, t.color)));
		if (!off.isEmpty()) mc.player.sendSystemMessage(Component.literal(" Offline: ").withStyle(ChatFormatting.DARK_GRAY)
				.append(Component.literal(String.join(", ", off)).withStyle(ChatFormatting.DARK_GRAY)));
	}

	/** Färbt im Anzeigenamen der Tab-Liste genau den Spielernamen in der Teamfarbe ein (Rang/Clan bleiben, wie sie sind). */
	public static Component recolor(Component display, String name, int color) {
		String lower = name.toLowerCase(Locale.ROOT);
		MutableComponent out = Component.empty();
		boolean[] found = {false};
		display.visit((Style style, String text) -> {
			String tl = text.toLowerCase(Locale.ROOT);
			int i = found[0] ? -1 : tl.indexOf(lower);
			if (i < 0) {
				out.append(Component.literal(text).withStyle(style));
			} else {
				found[0] = true;
				if (i > 0) out.append(Component.literal(text.substring(0, i)).withStyle(style));
				out.append(Component.literal(text.substring(i, i + name.length())).withStyle(style.withColor(color).withBold(true)));
				if (i + name.length() < text.length()) out.append(Component.literal(text.substring(i + name.length())).withStyle(style));
			}
			return Optional.empty();
		}, Style.EMPTY);
		if (!found[0]) {     // Name kommt im Anzeigenamen nicht vor → ganze Zeile einfärben
			return Component.empty().append(display).withStyle(st -> st.withColor(color));
		}
		return out;
	}

	/** Ausgabe für /gegner. */
	public static void printOnline(Minecraft mc) {
		if (mc.player == null) return;
		if (teams().isEmpty()) {
			mc.player.sendSystemMessage(Component.literal("Keine Gegner eingetragen – Menü (K) → Gegner").withStyle(ChatFormatting.GRAY));
			return;
		}
		Map<BlazeConfig.EnemyTeam, List<String>> on = onlineByTeam();
		int total = 0, afkTotal = 0;
		for (List<String> l : on.values()) {
			total += l.size();
			for (String n : l) if (isAfk(n)) afkTotal++;
		}
		mc.player.sendSystemMessage(Component.literal("⚔ " + total + " Gegner online")
				.withStyle(total > 0 ? ChatFormatting.RED : ChatFormatting.GREEN, ChatFormatting.BOLD)
				.append(Component.literal(afkTotal > 0 ? "  (" + (total - afkTotal) + " aktiv, " + afkTotal + " AFK)" : "")
						.withStyle(ChatFormatting.GRAY)));
		for (var en : on.entrySet()) {
			BlazeConfig.EnemyTeam t = en.getKey();
			List<String> names = en.getValue();
			MutableComponent line = Component.literal(" Team ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(t.name).withStyle(st -> st.withColor(t.color).withBold(true)))
					.append(Component.literal(" (" + counts(names, t.players.size()) + ")").withStyle(ChatFormatting.GRAY));
			if (names.isEmpty()) {
				line.append(Component.literal(": niemand online").withStyle(ChatFormatting.DARK_GRAY));
			} else {
				line.append(Component.literal(": ").withStyle(ChatFormatting.GRAY)).append(nameList(names, t.color));
			}
			mc.player.sendSystemMessage(line);
		}
	}
}
