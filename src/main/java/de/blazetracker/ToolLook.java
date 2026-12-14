package de.blazetracker;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Werkzeug-Aussehen: jedes Vanilla-Werkzeug sieht (nur auf dem eigenen Client) wie ein anderes Material aus,
 * z. B. alle Holz-Werkzeuge wie Netherite. Am Item ändert sich nichts.
 * <p>
 * Regeln: Schnellregel je Quell-Material ({@code toolLookMaterial}) und Feineinstellung je Werkzeug
 * ({@code toolLookItem}, überschreibt die Schnellregel; {@code "original"} = bewusst unverändert).
 * Server-eigene Items (eigenes item_model/custom_model_data) bleiben, außer „auch Server-Items umfärben“ ist an.
 */
public final class ToolLook {
	public static final String[] MATERIALS = {"wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"};
	public static final String[] MATERIAL_LABELS = {"Holz", "Stein", "Kupfer", "Eisen", "Gold", "Diamant", "Netherite"};
	public static final String[] TOOLS = {"sword", "pickaxe", "axe", "shovel", "hoe", "spear"};
	public static final String[] TOOL_LABELS = {"Schwert", "Spitzhacke", "Axt", "Schaufel", "Hacke", "Speer"};
	public static final String ORIGINAL = "original";

	/** Gecachte Regeln (Quell-Item → Ziel-Item), null = neu bauen. */
	private static volatile Map<Item, Item> map;

	private ToolLook() {}

	public static String id(String material, String tool) {
		return material + "_" + tool;
	}

	public static Item item(String material, String tool) {
		Identifier id = Identifier.withDefaultNamespace(id(material, tool));
		return BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.getValue(id) : null;
	}

	public static int materialIndex(String m) {
		for (int i = 0; i < MATERIALS.length; i++) if (MATERIALS[i].equals(m)) return i;
		return -1;
	}

	public static String materialLabel(String m) {
		int i = materialIndex(m);
		return i < 0 ? "Original" : MATERIAL_LABELS[i];
	}

	/** Ziel-Material der Schnellregel für ein Quell-Material (null = Original). */
	public static String quick(String src) {
		String t = BlazeConfig.get().toolLookMaterial.get(src);
		return t == null || materialIndex(t) < 0 || t.equals(src) ? null : t;
	}

	/** Eintrag der Feineinstellung: null = keiner (Schnellregel gilt), ORIGINAL oder ein Material. */
	public static String cell(String src, String tool) {
		String t = BlazeConfig.get().toolLookItem.get(id(src, tool));
		return t == null || (!t.equals(ORIGINAL) && materialIndex(t) < 0) ? null : t;
	}

	/** Wirksames Ziel-Material für eine Kombination (null = Original). */
	public static String effective(String src, String tool) {
		String c = cell(src, tool);
		if (c != null) return c.equals(ORIGINAL) || c.equals(src) ? null : c;
		return quick(src);
	}

	/** Nächstes Ziel beim Durchklicken: Original → Holz … Netherite (ohne das Quell-Material) → Original. */
	public static String next(String src, String current) {
		int i = current == null ? -1 : materialIndex(current);
		for (int k = i + 1; k < MATERIALS.length; k++) if (!MATERIALS[k].equals(src)) return MATERIALS[k];
		return null;
	}

	public static void setQuick(String src, String target) {
		BlazeConfig cfg = BlazeConfig.get();
		if (target == null || target.equals(src)) cfg.toolLookMaterial.remove(src);
		else cfg.toolLookMaterial.put(src, target);
		changed();
	}

	/** Zelle setzen: target null = wie Schnellregel; sonst Material oder ORIGINAL. */
	public static void setCell(String src, String tool, String target) {
		BlazeConfig cfg = BlazeConfig.get();
		if (target == null) cfg.toolLookItem.remove(id(src, tool));
		else cfg.toolLookItem.put(id(src, tool), target);
		changed();
	}

	/** Klick auf eine Matrix-Zelle: wirksames Ziel weiterschalten und als Überschreibung speichern. */
	public static void cycleCell(String src, String tool) {
		String next = next(src, effective(src, tool));
		String q = quick(src);
		// Entspricht das Ergebnis der Schnellregel, braucht es keine Überschreibung
		if (java.util.Objects.equals(next, q)) setCell(src, tool, null);
		else setCell(src, tool, next == null ? ORIGINAL : next);
	}

	public static void resetAll() {
		BlazeConfig cfg = BlazeConfig.get();
		cfg.toolLookMaterial.clear();
		cfg.toolLookItem.clear();
		changed();
	}

	private static void changed() {
		BlazeConfig.get().save();
		invalidate();
	}

	public static void invalidate() {
		map = null;
		TextureOverrides.invalidate();
	}

	private static Map<Item, Item> map() {
		Map<Item, Item> m = map;
		if (m != null) return m;
		m = new HashMap<>();
		for (String src : MATERIALS) {
			for (String tool : TOOLS) {
				String t = effective(src, tool);
				if (t == null) continue;
				Item from = item(src, tool), to = item(t, tool);
				if (from != null && to != null && from != to) m.put(from, to);
			}
		}
		map = m;
		return m;
	}

	public static boolean active() {
		return !map().isEmpty();
	}

	/** Ziel-Item für einen Stack, oder null (keine Regel / Server-Item). */
	public static Item target(ItemStack stack) {
		if (stack.isEmpty()) return null;
		Map<Item, Item> m = map();
		if (m.isEmpty()) return null;
		Item t = m.get(stack.getItem());
		if (t == null) return null;
		if (!BlazeConfig.get().toolLookServerItems && TextureOverrides.keyOf(stack) != null) return null;
		return t;
	}

	/** Modell des Ziel-Items (Vanilla-item_model), oder null. */
	public static Identifier model(ItemStack stack) {
		Item t = target(stack);
		return t == null ? null : t.getDefaultInstance().get(DataComponents.ITEM_MODEL);
	}
}
