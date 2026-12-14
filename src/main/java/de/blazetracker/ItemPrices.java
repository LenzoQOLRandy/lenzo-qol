package de.blazetracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Preise in Gems pro Item. Editierbar in config/blazetracker-preise.json */
public final class ItemPrices {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("blazetracker-preise.json");

	private static Map<String, Integer> prices = defaults();
	private static final Map<Item, Integer> CACHE = new IdentityHashMap<>();

	private ItemPrices() {}

	public static Map<String, Integer> defaults() {
		Map<String, Integer> m = new LinkedHashMap<>();
		m.put("minecraft:stone", 2);
		m.put("minecraft:dark_prismarine", 3);
		m.put("minecraft:purpur_block", 6);
		m.put("minecraft:gravel", 9);
		m.put("minecraft:quartz", 12);
		m.put("minecraft:coal", 18);
		m.put("minecraft:redstone", 30);
		m.put("minecraft:iron_ingot", 48);
		m.put("minecraft:lapis_lazuli", 75);
		m.put("minecraft:quartz_block", 109);
		m.put("minecraft:gold_ingot", 121);
		m.put("minecraft:coal_block", 163);
		m.put("minecraft:diamond", 196);
		m.put("minecraft:redstone_block", 271);
		m.put("minecraft:emerald", 317);
		m.put("minecraft:iron_block", 434);
		m.put("minecraft:lapis_block", 678);
		m.put("minecraft:gold_block", 1085);
		m.put("minecraft:diamond_block", 1764);
		m.put("minecraft:emerald_block", 2849);
		return m;
	}

	public static void load() {
		CACHE.clear();
		if (Files.exists(FILE)) {
			try (Reader r = Files.newBufferedReader(FILE)) {
				Map<String, Integer> m = GSON.fromJson(r, new TypeToken<LinkedHashMap<String, Integer>>() {}.getType());
				if (m != null) {
					prices = m;
					// Ältere Preisdatei hatte fälschlich normales Prismarin drin -> auf Dunkles Prismarin umstellen
					if (m.containsKey("minecraft:prismarine") && !m.containsKey("minecraft:dark_prismarine")) {
						Map<String, Integer> fixed = new LinkedHashMap<>();
						m.forEach((k, v) -> fixed.put(k.equals("minecraft:prismarine") ? "minecraft:dark_prismarine" : k, v));
						prices = fixed;
						save();
					}
					return;
				}
			} catch (Exception e) {
				BlazeTrackerClient.LOGGER.warn("Konnte Preisliste nicht laden – nutze Standardpreise", e);
			}
		}
		prices = defaults();
		save();
	}

	private static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(FILE)) {
				GSON.toJson(prices, w);
			}
		} catch (Exception e) {
			BlazeTrackerClient.LOGGER.warn("Konnte Preisliste nicht speichern", e);
		}
	}

	public static int priceOf(Item item) {
		return CACHE.computeIfAbsent(item, i -> {
			String id = BuiltInRegistries.ITEM.getKey(i).toString();
			Integer p = prices.get(id);
			return p != null ? p : 0;
		});
	}

	/** Summe (Anzahl × Preis) über alle Slots des Spieler-Inventars. */
	public static long inventoryValue(Inventory inv) {
		long sum = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			int price = priceOf(st.getItem());
			if (price > 0) sum += (long) price * st.getCount();
		}
		return sum;
	}
}
