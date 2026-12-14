package de.blazetracker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Daten aus dem RandyMC-Wiki (Stand beim Bauen des Mods), mitgeliefert als JSON. */
public final class WikiData {
	private WikiData() {}

	public record Rarity(String id, String label, int color, int color2) {
		public Component labelComponent() {
			return gradient(label, color, color2, false);
		}
	}

	public static final Map<String, Rarity> RARITIES = new LinkedHashMap<>();

	static {
		for (Rarity r : List.of(
				new Rarity("MYTHIC", "Mystisch", 0x00E0FF, 0xC837FF),
				new Rarity("LEGENDARY", "Legendär", 0xFFAA00, 0xFFAA00),
				new Rarity("EPIC", "Episch", 0xAA00AA, 0xAA00AA),
				new Rarity("RARE", "Selten", 0x55FFFF, 0x55FFFF),
				new Rarity("UNCOMMON", "Ungewöhnlich", 0x55FF55, 0x55FF55),
				new Rarity("COMMON", "Gewöhnlich", 0xFFFFFF, 0xFFFFFF))) {
			RARITIES.put(r.id(), r);
		}
	}

	public static final Map<String, String> ITEM_CATEGORIES = new LinkedHashMap<>();

	static {
		ITEM_CATEGORIES.put("ALL", "Alle");
		ITEM_CATEGORIES.put("PICKAXE", "Spitzhacken");
		ITEM_CATEGORIES.put("SWORD", "Schwerter");
		ITEM_CATEGORIES.put("BOW", "Bögen/Angeln");
		ITEM_CATEGORIES.put("ARMOR", "Rüstung");
		ITEM_CATEGORIES.put("SIEGEL", "Siegel");
		ITEM_CATEGORIES.put("SOCKEL", "Sockel");
		ITEM_CATEGORIES.put("BOOK", "Bücher");
		ITEM_CATEGORIES.put("OTHER", "Sonstiges");
		ITEM_CATEGORIES.put("BLOCK", "Blöcke");
	}

	public static final class WikiItem {
		public String id, rarity, cat, type, material, model, search;
		public Component name;
		private ItemStack stack;

		/** Icon: echtes Server-Modell, falls das Server-Resourcepack geladen ist, sonst das Minecraft-Item. */
		public ItemStack stack() {
			if (stack == null) stack = makeStack(material, model);
			return stack;
		}

		public void resetStack() {
			stack = null;
		}
	}

	public static final class Enchant {
		/** desc = volle Beschreibung aus dem Wiki; max = Name auf Max-Stufe (z. B. „Doppelfang X“). */
		public String id, name, rarity, desc, max;
		public int color, rarityColor;
		/** „Wirkt in“ (leer = überall). */
		public List<String> places = new ArrayList<>();
		public int maxLevel;
		/** Auslösechance je Stufe in Prozent (Index 0 = Stufe I), oder null. */
		public double[] chances;
		/** „Wirkt immer“ statt Auslösechance. */
		public boolean always;
		/** „Belegt einen Sockel“ (null = unbekannt). */
		public Boolean usesSocket;
		/** Kategorie (z. B. „Angeln“), wird beim Laden gesetzt. */
		public transient EnchantCategory category;

		/** Erste Zeile der Beschreibung (für zugeklappte Zeilen). */
		public String firstLine() {
			if (desc == null) return "";
			int i = desc.indexOf('\n');
			return i < 0 ? desc : desc.substring(0, i);
		}
	}

	public static final class EnchantCategory {
		public String id, name;
		public int color;
		public List<Enchant> enchants = new ArrayList<>();
	}

	// ------------------------------------------------------------------ Details (Tooltip, Rezepte, Fundorte)

	public static final class Cell {
		public String id, material, model;
		public int amount;
		public boolean deco;
		private ItemStack stack;

		public ItemStack stack() {
			if (stack == null) stack = makeStack(material, model);
			return stack;
		}
	}

	public static final class Recipe {
		public Component title;
		public Cell[] cells;
		public List<String> needIds = new ArrayList<>();
		public List<Integer> needQty = new ArrayList<>();
		public List<String> info = new ArrayList<>();
	}

	public static final class Detail {
		public List<Component> tip = new ArrayList<>();
		public List<Recipe> recipes = new ArrayList<>();
		public List<String> locations = new ArrayList<>();
		public List<String> usedFor = new ArrayList<>();
	}

	private static Map<String, Detail> details;
	private static Map<String, WikiItem> byId;

	public static WikiItem item(String id) {
		if (byId == null) {
			Map<String, WikiItem> m = new java.util.HashMap<>();
			for (WikiItem w : items()) m.put(w.id, w);
			byId = m;
		}
		return byId.get(id);
	}

	private static Component segs(JsonArray line) {
		MutableComponent c = Component.empty();
		for (JsonElement seg : line) {
			JsonArray a = seg.getAsJsonArray();
			int col = a.get(1).getAsInt();
			boolean bold = a.get(2).getAsBoolean();
			boolean ital = a.size() > 3 && a.get(3).getAsBoolean();
			c.append(Component.literal(a.get(0).getAsString()).withStyle(st -> st.withColor(col).withBold(bold).withItalic(ital)));
		}
		return c;
	}

	/** Details zu einem Item, oder null (z. B. normale Blöcke). */
	public static Detail detail(String id) {
		if (details == null) {
			Map<String, Detail> m = new java.util.HashMap<>();
			JsonElement root = read("details.json");
			if (root.isJsonObject()) {
				for (var en : root.getAsJsonObject().entrySet()) {
					JsonObject o = en.getValue().getAsJsonObject();
					Detail d = new Detail();
					for (JsonElement l : o.getAsJsonArray("tip")) d.tip.add(segs(l.getAsJsonArray()));
					for (JsonElement l : o.getAsJsonArray("loc")) d.locations.add(l.getAsString());
					for (JsonElement l : o.getAsJsonArray("used")) d.usedFor.add(l.getAsString());
					for (JsonElement re : o.getAsJsonArray("recipes")) {
						JsonObject ro = re.getAsJsonObject();
						Recipe r = new Recipe();
						r.title = segs(ro.getAsJsonArray("title"));
						r.cells = parseCells(ro.getAsJsonArray("cells"));
						for (JsonElement n : ro.getAsJsonArray("needs")) {
							r.needIds.add(n.getAsJsonArray().get(0).getAsString());
							r.needQty.add(n.getAsJsonArray().get(1).getAsInt());
						}
						for (JsonElement n : ro.getAsJsonArray("info")) r.info.add(n.getAsString());
						d.recipes.add(r);
					}
					m.put(en.getKey(), d);
				}
			}
			// Eingebaute Rezepte merken (für den Vergleich beim Wiki-Update), dann Aktualisierungen anwenden
			Map<String, Recipe> bundled = new java.util.HashMap<>();
			for (var en : m.entrySet()) if (!en.getValue().recipes.isEmpty()) bundled.put(en.getKey(), en.getValue().recipes.get(0));
			bundledRecipes = bundled;
			applyOverrides(m);
			details = m;
		}
		return details.get(id);
	}

	private static Map<String, Recipe> bundledRecipes;

	static Cell[] parseCells(JsonArray cells) {
		Cell[] out = new Cell[cells.size()];
		for (int i = 0; i < cells.size(); i++) {
			if (cells.get(i).isJsonNull()) continue;
			JsonArray ca = cells.get(i).getAsJsonArray();
			Cell c = new Cell();
			c.id = ca.get(0).getAsString().isEmpty() ? null : ca.get(0).getAsString();
			c.material = ca.get(1).getAsString();
			c.model = ca.get(2).getAsString().isEmpty() ? null : ca.get(2).getAsString();
			c.amount = ca.get(3).getAsInt();
			c.deco = ca.get(4).getAsInt() == 1;
			out[i] = c;
		}
		return out;
	}

	/** Rezepte aus config/lenzoqol/wiki/recipes.json (Knopf „Rezepte aus dem Wiki aktualisieren“) übernehmen. */
	private static void applyOverrides(Map<String, Detail> m) {
		JsonObject ov = WikiUpdater.overrides();
		if (ov == null) return;
		for (var en : ov.entrySet()) {
			Detail d = m.get(en.getKey());
			if (d == null || d.recipes.isEmpty()) continue;
			JsonObject o = en.getValue().getAsJsonObject();
			Recipe old = d.recipes.get(0), r = new Recipe();
			r.title = old.title;
			r.info = old.info;
			for (JsonElement n : o.getAsJsonArray("needs")) {
				r.needIds.add(n.getAsJsonArray().get(0).getAsString());
				r.needQty.add(n.getAsJsonArray().get(1).getAsInt());
			}
			if (o.has("cells")) {
				r.cells = parseCells(o.getAsJsonArray("cells"));
			} else {
				// kein neues Raster: altes nur zeigen, wenn es noch genau die neuen Mengen ergibt
				Map<String, Integer> sum = new java.util.HashMap<>();
				for (Cell c : old.cells) if (c != null && !c.deco && c.id != null && !c.id.equals(en.getKey())) sum.merge(c.id, c.amount, Integer::sum);
				Map<String, Integer> need = new java.util.HashMap<>();
				for (int k = 0; k < r.needIds.size(); k++) need.put(r.needIds.get(k), r.needQty.get(k));
				r.cells = sum.equals(need) ? old.cells : new Cell[0];
			}
			d.recipes.set(0, r);
		}
	}

	/** IDs aller Items mit Rezept. */
	public static List<String> recipeIds() {
		detail("");
		List<String> l = new ArrayList<>(bundledRecipes.keySet());
		l.sort(String::compareTo);
		return l;
	}

	/** Eingebautes (nicht aktualisiertes) Rezept. */
	public static Recipe bundledRecipe(String id) {
		detail("");
		return bundledRecipes.get(id);
	}

	/** Rezepte neu laden (nach einem Wiki-Update). */
	public static void reloadDetails() {
		details = null;
		bundledRecipes = null;
	}

	static ItemStack makeStack(String material, String model) {
		Identifier mid = material == null || material.isEmpty() ? null : Identifier.tryParse("minecraft:" + material);
		Item item = mid != null && BuiltInRegistries.ITEM.containsKey(mid) ? BuiltInRegistries.ITEM.getValue(mid) : Items.PAPER;
		ItemStack s = new ItemStack(item);
		if (model != null) {
			Identifier m = Identifier.tryParse(model);
			if (m != null && modelLoaded(m)) s.set(DataComponents.ITEM_MODEL, m);
		}
		return s;
	}

	private static List<WikiItem> items;
	private static List<EnchantCategory> enchantCats;

	private static JsonElement read(String file) {
		try (InputStream in = WikiData.class.getResourceAsStream("/assets/blazetracker/wiki/" + file)) {
			if (in == null) return new JsonArray();
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		} catch (Exception e) {
			BlazeTrackerClient.LOGGER.warn("Wiki-Daten {} konnten nicht geladen werden", file, e);
			return new JsonArray();
		}
	}

	public static List<WikiItem> items() {
		if (items == null) {
			List<WikiItem> l = new ArrayList<>();
			for (JsonElement e : read("items.json").getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				WikiItem w = new WikiItem();
				w.id = o.get("id").getAsString();
				w.rarity = o.get("rarity").getAsString();
				w.cat = o.get("cat").getAsString();
				w.type = o.get("type").getAsString();
				w.material = o.get("material").getAsString();
				w.model = o.has("model") && !o.get("model").isJsonNull() ? o.get("model").getAsString() : null;
				w.search = o.get("search").getAsString();
				MutableComponent c = Component.empty();
				for (JsonElement seg : o.getAsJsonArray("name")) {
					JsonArray a = seg.getAsJsonArray();
					int col = a.get(1).getAsInt();
					boolean bold = a.get(2).getAsBoolean();
					c.append(Component.literal(a.get(0).getAsString()).withStyle(s -> s.withColor(col).withBold(bold)));
				}
				w.name = c;
				l.add(w);
			}
			items = l;
		}
		return items;
	}

	public static List<EnchantCategory> enchants() {
		if (enchantCats == null) {
			List<EnchantCategory> l = new ArrayList<>();
			for (JsonElement e : read("enchants.json").getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				EnchantCategory c = new EnchantCategory();
				c.id = o.get("id").getAsString();
				c.name = o.get("name").getAsString();
				c.color = o.get("color").getAsInt();
				for (JsonElement ee : o.getAsJsonArray("enchants")) {
					JsonObject eo = ee.getAsJsonObject();
					Enchant en = new Enchant();
					en.id = eo.get("id").getAsString();
					en.name = eo.get("name").getAsString();
					en.color = eo.get("color").getAsInt();
					en.rarity = eo.get("rarity").getAsString();
					en.rarityColor = eo.get("rarityColor").getAsInt();
					en.desc = eo.get("desc").getAsString();
					en.max = eo.get("max").getAsString();
					for (JsonElement p : eo.getAsJsonArray("places")) en.places.add(p.getAsString());
					en.maxLevel = eo.has("maxLevel") ? eo.get("maxLevel").getAsInt() : EnchantWiki.fromRoman(en.max.replaceAll("^.*\\s", ""));
					if (eo.has("chances") && eo.get("chances").isJsonArray()) {
						JsonArray ca = eo.getAsJsonArray("chances");
						en.chances = new double[ca.size()];
						for (int i = 0; i < ca.size(); i++) en.chances[i] = ca.get(i).getAsDouble();
					}
					en.always = eo.has("always") && eo.get("always").getAsBoolean();
					en.usesSocket = eo.has("usesSocket") && !eo.get("usesSocket").isJsonNull() ? eo.get("usesSocket").getAsBoolean() : null;
					en.category = c;
					c.enchants.add(en);
				}
				l.add(c);
			}
			applyEnchantUpdate(l);
			enchantCats = l;
		}
		return enchantCats;
	}

	/** Neuere Enchant-Texte/Chancen aus config/lenzoqol/wiki/enchants.md (Knopf „Wiki-Daten aktualisieren“) übernehmen. */
	private static void applyEnchantUpdate(List<EnchantCategory> cats) {
		String md = WikiUpdater.enchantsMd();
		if (md == null) return;
		try {
			List<EnchantWiki.Parsed> parsed = EnchantWiki.parseMd(md);
			if (parsed.size() < 10) return;                                     // kaputte Datei: eingebaute Daten behalten
			for (EnchantWiki.Parsed p : parsed) {
				EnchantCategory cat = null;
				for (EnchantCategory c : cats) if (c.name.equalsIgnoreCase(p.category)) cat = c;
				if (cat == null) {
					cat = new EnchantCategory();
					cat.id = p.category == null ? "other" : p.category.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]+", "_");
					cat.name = p.category == null ? "Sonstige" : p.category;
					cat.color = 0xFFFFFF;
					cats.add(cat);
				}
				Enchant en = null;
				for (Enchant e : cat.enchants) if (e.name.equalsIgnoreCase(p.name)) en = e;
				if (en == null) {
					en = new Enchant();
					en.id = p.name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
					en.name = p.name;
					en.color = cat.enchants.isEmpty() ? cat.color : cat.enchants.get(0).color;
					en.category = cat;
					cat.enchants.add(en);
				}
				if (!p.desc.isEmpty()) en.desc = p.desc;
				if (!p.rarity.isEmpty()) {
					en.rarity = p.rarity;
					for (Rarity r : RARITIES.values()) if (r.label().equalsIgnoreCase(p.rarity)) en.rarityColor = r.color();
				}
				if (p.maxLevel > 0) en.maxLevel = p.maxLevel;
				en.max = en.name + " " + EnchantWiki.roman(en.maxLevel);
				en.chances = p.chances;
				en.always = p.always;
				en.usesSocket = p.usesSocket;
				en.places = new ArrayList<>(p.places);
			}
		} catch (Exception ex) {
			BlazeTrackerClient.LOGGER.warn("Enchant-Update aus der Config nicht lesbar", ex);
		}
	}

	/** Nach „Wiki-Daten aktualisieren“ neu laden. */
	public static void reloadEnchants() {
		enchantCats = null;
		BookCategory.reset();
		EnchantTooltip.reset();
		BookLevels.invalidate();   // 3.2: römische Zahlen im Slot mit den neuen Wiki-Daten neu bestimmen
	}

	/** Nach einem Server-Wechsel / Pack-Reload die Icons neu bestimmen. */
	public static void resetIcons() {
		if (items != null) for (WikiItem w : items) w.resetStack();
		if (details != null) for (Detail d : details.values()) for (Recipe r : d.recipes) for (Cell c : r.cells) if (c != null) c.stack = null;
	}

	private static Identifier missingId;

	public static boolean modelLoaded(Identifier id) {
		var mm = Minecraft.getInstance().getModelManager();
		if (missingId == null) missingId = Identifier.fromNamespaceAndPath("blazetracker", "does_not_exist");
		return mm.getItemModel(id) != mm.getItemModel(missingId);
	}

	public static MutableComponent gradient(String text, int c1, int c2, boolean bold) {
		MutableComponent out = Component.empty();
		int n = Math.max(1, text.length() - 1);
		for (int i = 0; i < text.length(); i++) {
			float t = c1 == c2 ? 0 : i / (float) n;
			int r = Math.round(((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * t);
			int g = Math.round(((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * t);
			int b = Math.round((c1 & 255) + ((c2 & 255) - (c1 & 255)) * t);
			int col = (r << 16) | (g << 8) | b;
			out.append(Component.literal(String.valueOf(text.charAt(i))).withStyle(s -> s.withColor(col).withBold(bold)));
		}
		return out;
	}
}
