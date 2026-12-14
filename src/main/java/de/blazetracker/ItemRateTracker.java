package de.blazetracker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Zählt, wie viele Items einer Sorte man in einem Bereich bekommt, und rechnet auf „pro Stunde“ hoch.
 * <ul>
 *   <li>Angelmine: Angel-Drops (Fishing1_drop … Fishing10_drop2), nur ohne offenes Inventar (= geangelt)</li>
 *   <li>Island: Island-Drops (Island1_drop …) und Verzauberungsbücher, auch aus der Belohnungskiste</li>
 * </ul>
 * Die Uhr läuft nur im jeweiligen Bereich und stoppt nach 2 Minuten ohne neues Item.
 */
public final class ItemRateTracker {
	public static final String BOOKS = "books";
	private static final long AFK_MS = 120_000;
	private static final int GRACE_TICKS = 10;

	public static final ItemRateTracker FISHING = new ItemRateTracker("Angel-Tracker", Areas.Area.FISHMINE,
			Pattern.compile("(?i)fishing\\d+_drop\\d*"), false, false);
	public static final ItemRateTracker ISLAND = new ItemRateTracker("Island-Tracker", Areas.Area.ISLAND,
			Pattern.compile("(?i)island\\d+_drop\\w*"), true, true);

	public final String title;
	public final Areas.Area area;
	private final Pattern idPattern;
	private final boolean countInContainers;
	private final boolean books;

	private Map<String, WikiData.WikiItem> byModel, byName;
	private Map<String, Integer> prev;
	private int grace, tick;
	private long lastNanos;

	private ItemRateTracker(String title, Areas.Area area, Pattern idPattern, boolean countInContainers, boolean books) {
		this.title = title;
		this.area = area;
		this.idPattern = idPattern;
		this.countInContainers = countInContainers;
		this.books = books;
	}

	public BlazeConfig.RateData data() {
		BlazeConfig c = BlazeConfig.get();
		return this == FISHING ? c.fishData : c.islandData;
	}

	// ------------------------------------------------------------------ Erkennen

	private void buildIndex() {
		byModel = new HashMap<>();
		byName = new HashMap<>();
		for (WikiData.WikiItem w : WikiData.items()) {
			if (!idPattern.matcher(w.id).matches()) continue;
			if (w.model != null) byModel.put(w.model, w);
			byName.put(w.name.getString().trim().toLowerCase(Locale.ROOT), w);
		}
	}

	/** Schlüssel (Wiki-ID oder „books“) für einen Stack, oder null wenn er nicht gezählt wird. */
	String keyOf(ItemStack st) {
		if (st.isEmpty()) return null;
		if (byModel == null) buildIndex();
		Identifier m = st.get(DataComponents.ITEM_MODEL);
		if (m != null) {
			WikiData.WikiItem w = byModel.get(m.toString());
			if (w != null) return w.id;
		}
		if (books && st.is(Items.ENCHANTED_BOOK)) return BOOKS;
		String n = ChatFormatting.stripFormatting(st.getHoverName().getString());
		if (n != null) {
			WikiData.WikiItem w = byName.get(n.trim().toLowerCase(Locale.ROOT));
			if (w != null) return w.id;
		}
		return null;
	}

	private Map<String, Integer> counts(Minecraft mc) {
		Map<String, Integer> out = new HashMap<>();
		Inventory inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			String k = keyOf(st);
			if (k != null) out.merge(k, st.getCount(), Integer::sum);
		}
		ItemStack carried = mc.player.containerMenu.getCarried();     // gerade aus der Kiste genommen
		String k = keyOf(carried);
		if (k != null) out.merge(k, carried.getCount(), Integer::sum);
		return out;
	}

	// ------------------------------------------------------------------ Tick

	public void tick(Minecraft mc) {
		BlazeConfig.RateData d = data();
		long now = System.nanoTime();
		long dtMs = lastNanos == 0 ? 0 : Math.min((now - lastNanos) / 1_000_000L, 1000);
		lastNanos = now;
		if (mc.player == null) { prev = null; return; }
		boolean here = Areas.current() == area;
		// Uhr: nur im Bereich, nicht pausiert, und solange zuletzt etwas reinkam
		if (here && !d.paused && d.lastGain != 0 && System.currentTimeMillis() - d.lastGain <= AFK_MS && !mc.isPaused()) d.ms += dtMs;

		if (tick++ % 5 != 0) return;               // Inventar nur 4× pro Sekunde prüfen
		boolean container = mc.gui.screen() instanceof AbstractContainerScreen<?>;
		String title = container ? mc.gui.screen().getTitle().getString().toLowerCase(Locale.ROOT) : "";
		// Enderkiste, Werkbank (Zutaten zurücknehmen), Shops und Handel zählen nicht als Belohnung
		boolean ender = container && (title.contains("ender") || title.contains("werkbank") || title.contains("handwerk")
				|| title.contains("rezept") || title.contains("shop") || title.contains("handel") || title.contains("verkauf"));
		if (container && !countInContainers) grace = GRACE_TICKS;
		else if (grace > 0) grace -= 5;

		Map<String, Integer> nowCounts = counts(mc);
		if (prev != null && here && !d.paused && grace <= 0 && !ender) {
			boolean changed = false;
			for (var e : nowCounts.entrySet()) {
				int delta = e.getValue() - prev.getOrDefault(e.getKey(), 0);
				if (delta > 0) {
					d.counts.merge(e.getKey(), (long) delta, Long::sum);
					d.lastGain = System.currentTimeMillis();
					changed = true;
				}
			}
			if (changed) BlazeConfig.get().saveLater();
		}
		prev = nowCounts;
	}

	public void reset() {
		BlazeConfig.RateData d = data();
		d.counts.clear();
		d.ms = 0;
		d.lastGain = 0;
		prev = null;
		BlazeConfig.get().save();
	}

	public boolean togglePause() {
		BlazeConfig.RateData d = data();
		d.paused = !d.paused;
		if (!d.paused) d.lastGain = System.currentTimeMillis();
		BlazeConfig.get().save();
		return d.paused;
	}

	// ------------------------------------------------------------------ Anzeige

	/** Summe der angezeigten Items (ausgeblendete zählen nicht mit). */
	public long total() {
		long t = 0;
		for (var e : data().counts.entrySet()) if (!data().hidden.contains(e.getKey())) t += e.getValue();
		return t;
	}

	/** Alle Items, die dieser Tracker kennt (Wiki-IDs, sortiert nach Insel/Mine), plus „books“ beim Island-Tracker. */
	public java.util.List<String> allKeys() {
		java.util.List<String> l = new java.util.ArrayList<>();
		if (books) l.add(BOOKS);
		java.util.List<WikiData.WikiItem> w = new java.util.ArrayList<>();
		for (WikiData.WikiItem it : WikiData.items()) if (idPattern.matcher(it.id).matches()) w.add(it);
		w.sort(java.util.Comparator.comparingInt((WikiData.WikiItem it) -> level(it.id)).thenComparing(it -> it.id));
		for (WikiData.WikiItem it : w) l.add(it.id);
		return l;
	}

	/** Insel-/Minen-Nummer aus der ID (Island5_drop2 → 5), 0 für Bücher. */
	public static int level(String id) {
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(?:island|fishing)(\\d+)_").matcher(id);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** Nur die Items einer Insel/Mine zeigen (Bücher bleiben an); 0 = alle zeigen. */
	public void onlyLevel(int lvl) {
		BlazeConfig.RateData d = data();
		d.hidden.clear();
		if (lvl > 0) for (String k : allKeys()) if (!k.equals(BOOKS) && level(k) != lvl) d.hidden.add(k);
		BlazeConfig.get().save();
	}

	public void toggleShown(String key) {
		BlazeConfig.RateData d = data();
		if (!d.hidden.remove(key)) d.hidden.add(key);
		BlazeConfig.get().save();
	}

	/** Pro Stunde, -1 wenn noch unter 30 Sekunden gemessen. */
	public long perHour(long count) {
		long ms = data().ms;
		return ms < 30_000 ? -1 : count * 3_600_000L / ms;
	}

	public String label(String key) {
		if (BOOKS.equals(key)) return "Bücher";
		WikiData.WikiItem w = WikiData.item(key);
		return w != null ? w.name.getString() : key;
	}

	public int color(String key) {
		if (BOOKS.equals(key)) return 0xFF77CC;
		WikiData.WikiItem w = WikiData.item(key);
		if (w == null) return 0xFFFFFF;
		TextColor tc = w.name.getStyle().getColor();
		if (tc == null && !w.name.getSiblings().isEmpty()) tc = w.name.getSiblings().get(0).getStyle().getColor();
		return tc != null ? tc.getValue() : 0xFFFFFF;
	}

	/** Einträge absteigend nach Anzahl; Bücher immer oben (Island). */
	public List<Map.Entry<String, Long>> sorted() {
		List<Map.Entry<String, Long>> l = new ArrayList<>(data().counts.entrySet());
		l.removeIf(e -> data().hidden.contains(e.getKey()));
		l.sort((a, b) -> {
			if (BOOKS.equals(a.getKey()) != BOOKS.equals(b.getKey())) return BOOKS.equals(a.getKey()) ? -1 : 1;
			return Long.compare(b.getValue(), a.getValue());
		});
		return l;
	}

	public String statusText() {
		BlazeConfig.RateData d = data();
		if (d.paused) return "  ⏸ pausiert";
		if (Areas.current() != area) return "  (nicht hier)";
		if (d.lastGain == 0) return "  (wartet)";
		if (System.currentTimeMillis() - d.lastGain > AFK_MS) return "  (inaktiv)";
		return "";
	}
}
