package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** „Chance im Item-Tooltip“: hinter „Doppelfang V“ steht „(35,4 %)“, bei „Wirkt immer“ der errechnete Wert. */
public final class EnchantTooltip {
	private static final Pattern LINE = Pattern.compile("^(.{2,32}?)\\s+([IVX]{1,5})$");
	private static Set<String> names;

	private EnchantTooltip() {}

	static void reset() {
		names = null;
	}

	private static Set<String> names() {
		if (names == null) {
			Set<String> s = new HashSet<>();
			for (WikiData.EnchantCategory c : WikiData.enchants()) for (WikiData.Enchant e : c.enchants) s.add(e.name.toLowerCase(Locale.ROOT));
			names = s;
		}
		return names;
	}

	/** Enchant + Stufe einer Tooltip-/Lore-Zeile („Doppelfang V“), sonst null. */
	public record Hit(WikiData.Enchant enchant, int level) {}

	public static Hit match(Component c) {
		String plain = ChatFormatting.stripFormatting(c.getString());
		if (plain == null || plain.length() > 40) return null;
		Matcher m = LINE.matcher(plain.strip());
		if (!m.matches() || !names().contains(m.group(1).toLowerCase(Locale.ROOT))) return null;
		int level = EnchantWiki.fromRoman(m.group(2));
		WikiData.Enchant e = EnchantWiki.find(m.group(1), BookCategory.nameColor(c));
		return e == null || level <= 0 ? null : new Hit(e, level);
	}

	/** Alle Enchants mit Stufe in diesen Zeilen (z. B. Lore des Items in der Hand). */
	public static java.util.Map<WikiData.Enchant, Integer> levels(List<Component> lines) {
		java.util.Map<WikiData.Enchant, Integer> out = new java.util.HashMap<>();
		if (lines == null) return out;
		for (Component c : lines) {
			Hit h = c == null ? null : match(c);
			if (h != null) out.merge(h.enchant(), h.level(), Math::max);
		}
		return out;
	}

	public static void apply(List<Component> lines) {
		if (!BlazeConfig.get().enchantChanceTooltip) return;
		for (int i = 1; i < lines.size(); i++) {
			Component c = lines.get(i);
			Hit h = match(c);
			if (h == null) continue;
			WikiData.Enchant e = h.enchant();
			int level = h.level();
			EnchantWiki.Value v = EnchantWiki.value(e, level);
			if (v == null) continue;
			lines.set(i, c.copy().append(Component.literal("  (" + v.text() + ")").withStyle(ChatFormatting.GRAY)));
		}
	}
}
