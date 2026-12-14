package de.blazetracker;

import de.blazetracker.books.HitSummary;
import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Suchleiste über jedem Inventar/Container. Durchsucht den kompletten Tooltip
 * (also z. B. „Erfahrung I“ auf Büchern, nicht nur „Enchanted Book“) und hebt Treffer hervor.
 * „Erfahrung 1“ findet auch „Erfahrung I“ (römische Zahlen werden umgerechnet).
 */
public final class InventorySearch {
	private static String query = "";
	private static final Map<ItemStack, String> CACHE = new IdentityHashMap<>();
	private static long cacheClearedAt;
	private static String patQuery;
	private static Pattern patCached;

	/** Suchmuster nur neu bauen, wenn sich die Suche ändert (nicht in jedem Bild). */
	private static Pattern cachedPattern() {
		if (!query.equals(patQuery)) {
			patQuery = query;
			patCached = pattern(query);
			// „erfahrung angel“: Kategorie-Wörter herausziehen, der Rest sucht im Tooltip
			List<String> words = new ArrayList<>(List.of(normalize(query).trim().split("\\s+")));
			catFilter = BookCategory.fromWords(words);
			words.removeIf(BookCategory::isCategoryWord);
			String rest = String.join(" ", words).trim();
			restPattern = catFilter == null || rest.isEmpty() ? null : pattern(rest);
		}
		return patCached;
	}

	private InventorySearch() {}

	public static void register(Minecraft mc, AbstractContainerScreen<?> acs) {
		if (acs instanceof CreativeModeInventoryScreen || !BlazeConfig.get().invSearchEnabled) return; // Kreativ hat eine eigene Suche
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) acs;
		int w = Math.max(120, acc.blazetracker$getImageWidth());
		EditBox box = new EditBox(mc.font, acc.blazetracker$getLeftPos(), acc.blazetracker$getTopPos() - 17, w, 14,
				Component.literal("Suche"));
		box.setMaxLength(60);
		box.setHint(Component.literal("Suchen… z. B. Erfahrung angel").withStyle(ChatFormatting.DARK_GRAY));
		box.setValue(query);
		box.setResponder(s -> query = s);
		Screens.getWidgets(acs).add(box);

		// Solange die Suche fokussiert ist: Tasten gehen an das Feld (E schließt nicht, Q droppt nicht …)
		ScreenKeyboardEvents.allowKeyPress(acs).register((s, event) -> {
			if (!box.isFocused() || event.isEscape()) return true;
			box.keyPressed(event);
			return false;
		});

		// Klick auf einen Kategorie-Knopf (Bücher)
		ScreenMouseEvents.allowMouseClick(acs).register((s, event) -> {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
			for (Chip c : List.copyOf(CHIPS)) {
				if (event.x() >= c.x() && event.x() < c.x() + c.w() && event.y() >= c.y() && event.y() < c.y() + c.h()) {
					chip = chip.equals(c.id()) ? "" : c.id();
					return false;
				}
			}
			return true;
		});

		State state = new State();
		ScreenEvents.afterExtract(acs).register((s, g, mouseX, mouseY, delta) -> {
			CHIPS.clear();
			int lx = acc.blazetracker$getLeftPos(), ly = acc.blazetracker$getTopPos();
			drawChips(mc, g, acs, lx, ly, acc.blazetracker$getImageWidth(), mouseX, mouseY);
			textScreen = acs;
			textTop = box.getY();
			if (query.isBlank() && chip.isEmpty()) {
				state.reset();
				return;
			}
			// 3.2: nur neu zählen, wenn sich Suche, Kategorie oder ein Slot ändert – höchstens 4× pro Sekunde
			long now = System.currentTimeMillis();
			if (now - state.countedAt >= (Perf.low() ? 500 : 250)) {   // Leistungsmodus: höchstens 2× pro Sekunde
				List<Slot> slots = acs.getMenu().slots;
				long sig = signature(slots);
				if (sig != state.sig || !query.equals(state.query) || !chip.equals(state.chip)) {
					recount(mc, acs, state, sig, Math.max(box.getWidth(), 176));
				}
				state.countedAt = now;
			}
			List<Slot> slots = acs.getMenu().slots;
			int n = Math.min(slots.size(), state.mark.length);
			for (int i = 0; i < n; i++) {
				byte m = state.mark[i];
				if (m == 0) continue;
				Slot sl = slots.get(i);
				int x = lx + sl.x, y = ly + sl.y;
				if (m == 3) {
					// Bücher in ihrer Kategorie-Farbe markieren (z. B. Erfahrung: Mining orange, Angeln gelb)
					int c = state.color[i];
					g.fill(x, y, x + 16, y + 16, 0x55000000 | c);
					g.outline(x - 1, y - 1, 18, 18, 0xFF000000 | c);
					g.fill(x - 1, y - 1, x + 5, y + 5, 0xFF000000 | c);
					g.fill(x, y, x + 4, y + 4, 0xFF000000 | brighter(c));
				} else if (m == 2) {
					g.fill(x, y, x + 16, y + 16, 0x55FFE24A);
					g.outline(x - 1, y - 1, 18, 18, 0xFFFFD000);
				} else {
					g.fill(x, y, x + 16, y + 16, 0xB0101010);
				}
			}
			// „10 Treffer · Kiste 6 · Inventar 4 · 140 Stück“ über dem Suchfeld, darüber die Stufen der Bücher
			textTop = state.lines.draw(g, mc.font, box.getX() + box.getWidth() - 4, box.getY() - 10,
					ly + acc.blazetracker$getImageHeight() + 3, mouseX, mouseY);
		});
	}

	/** Zustand der Suche für ein offenes Menü: Markierungen je Slot und die fertigen Texte. */
	private static final class State {
		/** je Slot: 0 = leer, 1 = abgedunkelt, 2 = Treffer, 3 = Treffer in Buch-Kategorie-Farbe ({@link #color}) */
		byte[] mark = new byte[0];
		int[] color = new int[0];
		final HitLines lines = new HitLines();
		long countedAt;
		long sig;
		String query;
		String chip;

		void reset() {
			if (query == null && mark.length == 0) return;
			mark = new byte[0];
			color = new int[0];
			lines.clear();
			query = null;
			chip = null;
			sig = 0;
		}
	}

	/** Für den Buch-Filter: wo die Texte der Suche in diesem Bild anfangen (darüber ist Platz). */
	private static AbstractContainerScreen<?> textScreen;
	private static int textTop;

	/** Oberste Zeile, die die Suche über diesem Menü benutzt, oder {@code Integer.MIN_VALUE} ohne Suchfeld. */
	static int textTop(AbstractContainerScreen<?> acs) {
		return textScreen == acs ? textTop : Integer.MIN_VALUE;
	}

	/** Kurzer Fingerabdruck aller Slots (welcher Stack, wie viele) – ändert sich, wenn sich in der Kiste etwas tut. */
	static long signature(List<Slot> slots) {
		long h = slots.size();
		for (int i = 0; i < slots.size(); i++) {
			ItemStack st = slots.get(i).getItem();
			h = h * 31 + System.identityHashCode(st);
			h = h * 31 + st.getCount();
		}
		return h;
	}

	/** Kiste oder eigenes Inventar? Im eigenen Inventar-Menü zählt alles (auch das Crafting-Feld) als Inventar. */
	static boolean inContainer(AbstractContainerScreen<?> acs, Slot sl) {
		return !(sl.container instanceof Inventory) && !(acs instanceof InventoryScreen);
	}

	private static void recount(Minecraft mc, AbstractContainerScreen<?> acs, State state, long sig, int maxW) {
		long now = System.currentTimeMillis();
		if (now - cacheClearedAt > 2000) { CACHE.clear(); cacheClearedAt = now; }   // Tooltips ändern sich selten
		Pattern pat = cachedPattern();
		List<Slot> slots = acs.getMenu().slots;
		byte[] mark = new byte[slots.size()];
		int[] color = new int[slots.size()];
		List<HitSummary.Hit> hits = new ArrayList<>();
		for (int i = 0; i < slots.size(); i++) {
			Slot sl = slots.get(i);
			ItemStack st = sl.getItem();
			if (st.isEmpty()) continue;
			BookCategory.Cat cat = BookCategory.of(st);
			boolean textOk = query.isBlank() || matches(mc, st, pat)
					|| (catFilter != null && cat != null && catFilter.contains(cat.id()) && (restPattern == null || matches(mc, st, restPattern)));
			boolean chipOk = chip.isEmpty() || (cat != null && (chip.equals("*") || chip.equals(cat.id())));
			if (textOk && chipOk) {
				mark[i] = (byte) (cat != null ? 3 : 2);
				if (cat != null) color[i] = cat.color();
				hits.add(new HitSummary.Hit(inContainer(acs, sl), st.getCount(), st.getMaxStackSize(), BookLevels.of(st).forSummary()));
			} else {
				mark[i] = 1;
			}
		}
		state.mark = mark;
		state.color = color;
		state.lines.set(HitSummary.summarize(hits, enchantMatcher(query)), "", mc.font, maxW);
		state.sig = sig;
		state.query = query;
		state.chip = chip;
	}

	/**
	 * Passt eine Verzauberung zur Suche? „tank 2“ und „tank“ passen zu „Tank“, „ta“ auch. Ohne Suchtext (nur Kategorie)
	 * passen alle.
	 */
	static java.util.function.Predicate<String> enchantMatcher(String q) {
		String nq = normalize(q).trim().replaceAll("\\s+", " ");
		if (nq.isEmpty()) return name -> true;
		String noNum = nq.replaceAll("\\s*[0-9]+$", "").trim();
		return name -> {
			String n = normalize(name).trim();
			if (n.isEmpty()) return false;
			return containsWords(nq, n) || (!noNum.isEmpty() && n.startsWith(noNum)) || (!noNum.isEmpty() && containsWords(n, noNum));
		};
	}

	/** {@code text} enthält {@code part} als ganze Wörter. */
	private static boolean containsWords(String text, String part) {
		int i = text.indexOf(part);
		while (i >= 0) {
			boolean startOk = i == 0 || text.charAt(i - 1) == ' ';
			int e = i + part.length();
			boolean endOk = e == text.length() || text.charAt(e) == ' ';
			if (startOk && endOk) return true;
			i = text.indexOf(part, i + 1);
		}
		return false;
	}

	// ------------------------------------------------------------------ Buch-Kategorien

	private record Chip(int x, int y, int w, int h, String id) {}

	private static final List<Chip> CHIPS = new ArrayList<>();
	/** Gewählte Buch-Kategorie ("" = keine, "*" = alle Bücher). */
	private static String chip = "";
	/** Kategorien aus Wörtern der Suche (z. B. „angel“), und der Rest der Suche ohne diese Wörter. */
	private static Set<String> catFilter;
	private static Pattern restPattern;

	private static int brighter(int c) {
		int r = Math.min(255, (c >> 16 & 255) + 60), g = Math.min(255, (c >> 8 & 255) + 60), b = Math.min(255, (c & 255) + 60);
		return (r << 16) | (g << 8) | b;
	}

	/** Spalte mit Kategorie-Knöpfen neben der Kiste – nur wenn Bücher drin sind. */
	private static void drawChips(Minecraft mc, GuiGraphicsExtractor g, AbstractContainerScreen<?> acs, int lx, int ly, int iw, int mx, int my) {
		Map<String, Integer> count = new LinkedHashMap<>();
		int total = 0;
		for (Slot sl : acs.getMenu().slots) {
			BookCategory.Cat c = BookCategory.of(sl.getItem());
			if (c == null) continue;
			count.merge(c.id(), sl.getItem().getCount(), Integer::sum);
			total += sl.getItem().getCount();
		}
		if (total == 0) { if (!chip.isEmpty()) chip = ""; return; }
		int h = 12, gap = 2;
		List<String[]> rows = new ArrayList<>();
		rows.add(new String[]{"*", "Alle Bücher", String.valueOf(total)});
		for (BookCategory.Cat c : BookCategory.all()) {
			Integer n = count.get(c.id());
			if (n != null) rows.add(new String[]{c.id(), c.forWhat(), String.valueOf(n)});
		}
		// Breite nach dem längsten Namen (bis 3.1 fest 86 px – „Alle Büche…“ wurde abgeschnitten)
		int w = 86;
		for (String[] r : rows) w = Math.max(w, 11 + mc.font.width(r[1]) + 6 + mc.font.width(r[2]) + 3);
		w = Math.min(w, 140);
		int x = lx - w - 4;
		if (x < 2) x = lx + iw + 4;
		int y = ly;
		for (String[] r : rows) {
			BookCategory.Cat c = BookCategory.byId(r[0]);
			int col = c == null ? 0xDDDDDD : c.color();
			boolean sel = chip.equals(r[0]);
			boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
			g.fill(x, y, x + w, y + h, sel ? 0xE0000000 | (col & 0xFFFFFF) : (hov ? 0xE0303540 : 0xD0181A20));
			g.outline(x, y, w, h, 0xFF000000 | col);
			g.fill(x + 2, y + 3, x + 8, y + 9, 0xFF000000 | col);
			int tc = sel ? 0xFF101010 : 0xFFFFFFFF;
			String label = mc.font.plainSubstrByWidth(r[1], w - 20 - mc.font.width(r[2]));
			g.text(mc.font, label, x + 11, y + 2, tc, false);
			g.text(mc.font, r[2], x + w - 3 - mc.font.width(r[2]), y + 2, sel ? tc : 0xFFAAAAAA, false);
			CHIPS.add(new Chip(x, y, w, h, r[0]));
			y += h + gap;
		}
	}

	/** Ganze Suche als zusammenhängender Text; eine Zahl am Ende muss genau passen („1“ findet nicht „10“). */
	static Pattern pattern(String q) {
		String n = normalize(q).trim().replaceAll("\\s+", " ");
		String re = "(?<![a-z0-9])" + Pattern.quote(n) + (n.matches(".*[0-9]$") ? "(?![0-9])" : "");
		return Pattern.compile(re);
	}

	private static boolean matches(Minecraft mc, ItemStack st, Pattern pat) {
		String text = CACHE.computeIfAbsent(st, k -> {
			StringBuilder sb = new StringBuilder();
			try {
				for (Component c : k.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL)) {
					sb.append(c.getString()).append(' ');
				}
			} catch (Exception e) {
				sb.append(k.getHoverName().getString());
			}
			return normalize(sb.toString()).replaceAll("\\s+", " ");
		});
		return pat.matcher(text).find();
	}

	private static final Pattern ROMAN = Pattern.compile("\\b(x{0,3})(ix|iv|v?i{0,3})\\b");

	/** Kleinbuchstaben, ohne Farbcodes, römische Zahlen → arabisch. */
	static String normalize(String s) {
		s = ChatFormatting.stripFormatting(s);
		if (s == null) return "";
		s = s.toLowerCase(Locale.ROOT);
		Matcher m = ROMAN.matcher(s);
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			String tok = m.group();
			int v = tok.isEmpty() ? -1 : roman(tok);
			m.appendReplacement(out, v > 0 ? String.valueOf(v) : Matcher.quoteReplacement(tok));
		}
		m.appendTail(out);
		return out.toString();
	}

	private static int roman(String r) {
		int total = 0, prev = 0;
		for (int i = r.length() - 1; i >= 0; i--) {
			int v = switch (r.charAt(i)) { case 'i' -> 1; case 'v' -> 5; case 'x' -> 10; default -> 0; };
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}
}
