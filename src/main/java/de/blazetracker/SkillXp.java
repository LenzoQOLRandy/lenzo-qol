package de.blazetracker;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Skill-XP-Tracker: liest Level und EXP aus dem Menü „Skills &amp; Level“, das der Spieler selbst öffnet
 * (nichts wird automatisch geöffnet oder geklickt). Live dazu: „+120 EXP“-Meldungen und die Sidebar „Level: n“.
 */
public final class SkillXp {
	public enum Skill {
		PVE("PvE", Areas.Area.ISLAND, Items.DIAMOND_SWORD),
		MINING("Mining", Areas.Area.MINE, Items.DIAMOND_PICKAXE),
		FISHING("Fishing", Areas.Area.FISHMINE, Items.FISHING_ROD);

		public final String label;
		public final Areas.Area area;
		public final Item icon;

		Skill(String label, Areas.Area area, Item icon) {
			this.label = label;
			this.area = area;
			this.icon = icon;
		}

		public String xpLabel() {
			return label + "-XP";
		}
	}

	/** Messpunkt gilt als veraltet nach 30 min. */
	public static final long STALE_MS = 30 * 60_000L;
	private static final long AFK_MS = 120_000L;
	private static final int MAX_POINTS = 20;
	/** „+120 EXP“, „+1.200 Mining-EXP“, „+35 XP“ (kein „+50 % EXP“). */
	private static final Pattern GAIN = Pattern.compile("(?i)\\+\\s*([\\d.]+)\\s*(?:(Mining|Fishing|Angel|Angeln|PvE|Kampf)[-\\s]*)?(?:EXP|XP)\\b");
	private static final Pattern SIDEBAR_LEVEL = Pattern.compile("(?i)^\\s*Level:?\\s*(\\d{1,4})\\b");
	private static final Set<String> UNKNOWN = new HashSet<>();

	private static long lastNanos, lastActive;
	private static double lastX, lastY, lastZ;
	private static float lastYaw;
	private static int tick;

	private SkillXp() {}

	public static Skill forArea(Areas.Area a) {
		for (Skill s : Skill.values()) if (s.area == a) return s;
		return null;
	}

	public static BlazeConfig.SkillData data(Skill s) {
		return BlazeConfig.get().skills.computeIfAbsent(s.label, k -> {
			BlazeConfig.SkillData d = new BlazeConfig.SkillData();
			d.fix();
			return d;
		});
	}

	// ------------------------------------------------------------------ Menü „Skills & Level“

	public static boolean isSkillsMenu(AbstractContainerScreen<?> acs) {
		String t = strip(acs.getTitle().getString()).toLowerCase(Locale.ROOT);
		return t.contains("skills") && t.contains("level");
	}

	public static void register(Minecraft mc, AbstractContainerScreen<?> acs) {
		if (!isSkillsMenu(acs)) return;
		int[] t = {0};
		// beim Öffnen und solange offen alle 10 Ticks lesen
		ScreenEvents.afterTick(acs).register(s -> {
			if (t[0]++ % 10 == 0) scan(mc, acs);
		});
	}

	private static void scan(Minecraft mc, AbstractContainerScreen<?> acs) {
		if (mc.level == null || mc.player == null) return;
		for (Slot sl : acs.getMenu().slots) {
			if (sl.container instanceof Inventory) continue;
			ItemStack st = sl.getItem();
			if (st.isEmpty()) continue;
			Skill skill = skillOf(st);
			if (skill == null) continue;
			List<String> lines = new ArrayList<>();
			for (Component c : st.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL)) lines.add(strip(c.getString()));
			SkillMath.Reading r = SkillMath.parse(lines);
			if (r != null) onReading(skill, r, System.currentTimeMillis());
		}
	}

	/** Skill über den Namen („» Mining «“), sonst über das Item. */
	static Skill skillOf(ItemStack st) {
		String n = strip(st.getHoverName().getString()).replace("»", "").replace("«", "").strip().toLowerCase(Locale.ROOT);
		if (n.equals("mining") || n.startsWith("mining ")) return Skill.MINING;
		if (n.equals("fishing") || n.startsWith("fishing ") || n.startsWith("angeln")) return Skill.FISHING;
		if (n.equals("pve") || n.startsWith("pve ")) return Skill.PVE;
		if (st.is(Items.DIAMOND_PICKAXE)) return Skill.MINING;
		if (st.is(Items.FISHING_ROD)) return Skill.FISHING;
		if (st.is(Items.DIAMOND_SWORD)) return Skill.PVE;
		return null;
	}

	/** Neuer Stand aus dem Menü. Nur bei Änderung wird ein Messpunkt gespeichert. */
	static void onReading(Skill skill, SkillMath.Reading r, long now) {
		BlazeConfig.SkillData d = data(skill);
		d.needs.put(r.level(), r.need());
		// Sidebar-Level passt zum Menü-Level dieses Skills? Dann taugt es live für Level-Ups.
		int sb = sidebarLevel();
		if (sb >= 0 && Areas.current() == skill.area) d.sidebarLinked = sb == r.level();
		if (d.level == r.level() && d.exp == r.exp() && d.need == r.need()) {
			d.at = now;                    // unverändert: nur „frisch“ markieren
			if (d.liveXp != 0 || d.liveLevels != 0) {
				// Live-Schätzung war zu hoch (Menü zeigt keinen Gewinn) → wieder abziehen
				d.sessionXp = Math.max(0, d.sessionXp - d.liveXp);
				d.totalXp = Math.max(0, d.totalXp - d.liveXp);
				d.liveXp = 0;
				d.liveLevels = 0;
				BlazeConfig.get().saveLater();
			}
			return;
		}
		BlazeConfig.SkillPoint p = new BlazeConfig.SkillPoint();
		p.at = now;
		p.level = r.level();
		p.exp = r.exp();
		p.need = r.need();
		if (d.level >= 0) {
			SkillMath.Gain g = SkillMath.gained(new SkillMath.Reading(d.level, d.exp, d.need), r, d.needs);
			p.gained = g.xp();
			p.estimated = g.estimated();
			// Live-Gewinne seit dem letzten Messpunkt sind schon gezählt → nur die Differenz nachtragen
			long delta = g.xp() - d.liveXp;
			d.sessionXp = Math.max(0, d.sessionXp + delta);
			d.totalXp = Math.max(0, d.totalXp + delta);
			if (g.estimated() || (d.baseAt > 0 && d.at < d.baseAt - 5 * 60_000L)) d.sessionEstimated = true;
			if (g.xp() > 0) lastActive = now;
		}
		if (d.sessionStart == 0) d.sessionStart = now;
		d.baseAt = 0;
		d.level = r.level();
		d.exp = r.exp();
		d.need = r.need();
		d.at = now;
		d.liveXp = 0;
		d.liveLevels = 0;
		d.points.add(p);
		while (d.points.size() > MAX_POINTS) d.points.remove(0);
		BlazeConfig.get().saveLater();
	}

	// ------------------------------------------------------------------ Live-Quellen

	/** „+120 Mining-EXP“ im Chat/in der Aktionsleiste aufsummieren; unbekannte EXP-Meldungen einmal loggen. */
	public static void onMessage(Component message) {
		String t = strip(message.getString());
		if (!t.toUpperCase(Locale.ROOT).contains("XP")) return;
		Matcher m = GAIN.matcher(t);
		if (m.find()) {
			long amt = SkillMath.num(m.group(1));
			Skill s = m.group(2) == null ? forArea(Areas.current()) : switch (m.group(2).toLowerCase(Locale.ROOT)) {
				case "mining" -> Skill.MINING;
				case "fishing", "angel", "angeln" -> Skill.FISHING;
				default -> Skill.PVE;
			};
			if (amt > 0 && amt < 100_000_000L && s != null) {
				addLive(s, amt);
				return;
			}
		}
		String key = t.replaceAll("\\d[\\d.,]*", "#");
		if (key.length() <= 160 && UNKNOWN.size() < 100 && UNKNOWN.add(key)) BlazeTrackerClient.LOGGER.info("[Skill-XP] unbekannte EXP-Meldung: {}", t);
	}

	private static void addLive(Skill s, long amt) {
		BlazeConfig.SkillData d = data(s);
		if (d.level < 0) return;                 // ohne Messpunkt kein Bezug
		d.liveXp += amt;
		d.sessionXp += amt;
		d.totalXp += amt;
		if (d.sessionStart == 0) d.sessionStart = System.currentTimeMillis();
		lastActive = System.currentTimeMillis();
		BlazeConfig.get().saveLater();
	}

	private static int sidebarLevel() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return -1;
		for (String l : Sidebar.lines(mc)) {
			Matcher m = SIDEBAR_LEVEL.matcher(l);
			if (m.find()) return Integer.parseInt(m.group(1));
		}
		return -1;
	}

	// ------------------------------------------------------------------ Tick

	public static void tick(Minecraft mc) {
		long n = System.nanoTime();
		long dtMs = lastNanos == 0 ? 0 : Math.min((n - lastNanos) / 1_000_000L, 1000);
		lastNanos = n;
		if (mc.player == null) return;
		long now = System.currentTimeMillis();
		// Aktivität: Bewegung oder Drehung
		double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
		float yaw = mc.player.getYRot();
		if (Math.abs(x - lastX) + Math.abs(y - lastY) + Math.abs(z - lastZ) > 0.05 || Math.abs(yaw - lastYaw) > 0.5f) lastActive = now;
		lastX = x; lastY = y; lastZ = z; lastYaw = yaw;

		Skill here = forArea(Areas.current());
		if (here != null && !mc.isPaused() && now - lastActive <= AFK_MS) {
			BlazeConfig.SkillData d = data(here);
			if (d.level >= 0) d.sessionMs += dtMs;
		}
		// Sidebar „Level: n“ für Level-Ups (1× pro Sekunde, Leistungsmodus seltener)
		if (tick++ % Perf.interval(20) != 0 || here == null) return;
		BlazeConfig.SkillData d = data(here);
		if (d.level < 0 || !d.sidebarLinked) return;
		int sb = sidebarLevel();
		Cur c = current(d);
		if (sb > c.level && sb <= c.level + 5) {
			boolean[] est = {false};
			long add = SkillMath.toTarget(new SkillMath.Reading(c.level, c.exp, c.need), sb, d.needs, est);
			d.liveXp += add;
			d.liveLevels += sb - c.level;
			d.sessionXp += add;
			d.totalXp += add;
			d.sessionEstimated = true;
			BlazeConfig.get().saveLater();
		}
	}

	// ------------------------------------------------------------------ Rechnen für die Anzeige

	/** Aktueller Stand = letzter Messpunkt + Live-Gewinne (über Level-Grenzen gerechnet). */
	public record Cur(int level, long exp, long need, boolean estimated) {}

	public static Cur current(BlazeConfig.SkillData d) {
		if (d.level < 0) return new Cur(-1, 0, 0, false);
		int level = d.level;
		long exp = d.exp + d.liveXp, need = d.need;
		boolean est = d.liveXp != 0;
		boolean[] e = {false};
		int guard = 0;
		while (need > 0 && exp >= need && guard++ < 50) {
			exp -= need;
			level++;
			need = SkillMath.needFor(d.needs, level, need, e);
		}
		return new Cur(level, exp, need, est || e[0]);
	}

	/** XP pro Stunde der Session (Bereichs-Zeit oder echte Zeit). */
	public static double perHour(BlazeConfig.SkillData d) {
		long ms = BlazeConfig.get().skillRealTime
				? (d.sessionStart == 0 ? 0 : System.currentTimeMillis() - d.sessionStart)
				: d.sessionMs;
		return SkillMath.perHour(d.sessionXp, ms);
	}

	public static long sessionMs(BlazeConfig.SkillData d) {
		return BlazeConfig.get().skillRealTime
				? (d.sessionStart == 0 ? 0 : System.currentTimeMillis() - d.sessionStart)
				: d.sessionMs;
	}

	public static boolean stale(BlazeConfig.SkillData d) {
		return d.level < 0 || System.currentTimeMillis() - d.at > STALE_MS;
	}

	public static void resetSession(Skill s) {
		BlazeConfig.SkillData d = data(s);
		d.sessionXp = 0;
		d.sessionMs = 0;
		d.sessionEstimated = false;
		d.sessionStart = System.currentTimeMillis();
		// liveXp bleibt: es ist der Abstand zum letzten Messpunkt und wird beim nächsten Messpunkt abgezogen.
		// Der nächste Messpunkt wird gegen den letzten gerechnet; ist der alt, ist die Session-Zahl geschätzt
		d.baseAt = d.sessionStart;
		BlazeConfig.get().save();
	}

	static String strip(String s) {
		String t = ChatFormatting.stripFormatting(s);
		return t == null ? "" : t.replace(' ', ' ').strip();
	}
}
