package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.List;

/** Zeilen der Scoreboard-Sidebar (rechts) als reiner Text – nur lesen, was der Spieler ohnehin sieht. */
public final class Sidebar {
	private static List<String> cached = List.of();
	private static long cachedAt;

	private Sidebar() {}

	/** Höchstens alle 500 ms neu gelesen. */
	public static List<String> lines(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (now - cachedAt < 500) return cached;
		cachedAt = now;
		List<String> out = new ArrayList<>();
		try {
			if (mc.level != null) {
				Scoreboard sb = mc.level.getScoreboard();
				Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
				if (obj != null) {
					out.add(strip(obj.getDisplayName().getString()));
					List<PlayerScoreEntry> entries = new ArrayList<>(sb.listPlayerScores(obj));
					entries.removeIf(PlayerScoreEntry::isHidden);
					entries.sort((a, b) -> Integer.compare(b.value(), a.value()));
					for (PlayerScoreEntry e : entries) {
						PlayerTeam team = sb.getPlayersTeam(e.owner());
						out.add(strip(PlayerTeam.formatNameForTeam(team, e.ownerName()).getString()));
					}
				}
			}
		} catch (Exception ignored) {
		}
		cached = out;
		return out;
	}

	static String strip(String s) {
		String t = ChatFormatting.stripFormatting(s);
		return t == null ? "" : t.strip();
	}
}
