package de.blazetracker;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Eigene Dateien des Spielers → automatisch erzeugtes Ressourcenpaket „LenzoQOL-Pack“:
 * <ul>
 *   <li>config/lenzoqol/skins/&lt;item&gt;/*.png – Skins für z. B. diamond_pickaxe, diamond_sword</li>
 *   <li>config/lenzoqol/sounds/legendary.ogg – eigener Alarm für Legendäre Cases</li>
 * </ul>
 * Skins haben einen eigenen Namespace (lenzoqol), das Server-Paket kann sie also nicht überschreiben.
 */
public final class UserPack {
	public static final String NS = "lenzoqol";
	public static final String PACK_DIR = "LenzoQOL-Pack";
	public static final String PACK_ID = "file/" + PACK_DIR;
	private static final Identifier LEGENDARY = Identifier.fromNamespaceAndPath(NS, "legendary");
	private static final SoundEvent LEGENDARY_EVENT = SoundEvent.createVariableRangeEvent(LEGENDARY);

	/** Eigene Sounds (Schlüssel ohne .ogg), in der Reihenfolge der Dateinamen. */
	private static final List<String> SOUNDS = new ArrayList<>();

	public static List<String> soundFiles() {
		return List.copyOf(SOUNDS);
	}

	/** Sound-Event für eine eigene Datei, oder null wenn sie (noch) nicht geladen ist. */
	public static SoundEvent soundEvent(String key) {
		Identifier id = Identifier.fromNamespaceAndPath(NS, key);
		if (Minecraft.getInstance().getSoundManager().getSoundEvent(id) == null) return null;
		return SoundEvent.createVariableRangeEvent(id);
	}

	/** Item → (Skin-Name → Modell-ID). */
	private static final Map<String, Map<String, Identifier>> SKINS = new HashMap<>();

	private UserPack() {}

	public static Path root() {
		return FabricLoader.getInstance().getConfigDir().resolve("lenzoqol");
	}

	public static Path skinDir(String item) {
		return root().resolve("skins").resolve(item);
	}

	public static Path soundDir() {
		return root().resolve("sounds");
	}

	static String clean(String s) {
		String c = s.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
				.replaceAll("[^a-z0-9_.-]", "_");
		return c.isEmpty() ? "skin" : c;
	}

	/** Ordner anlegen (damit man sie öffnen kann). */
	public static void ensureFolders() {
		try {
			Files.createDirectories(soundDir());
			for (String item : BlazeConfig.get().skinItems) Files.createDirectories(skinDir(item));
		} catch (IOException e) {
			BlazeTrackerClient.LOGGER.warn("Konnte Lenzo-Ordner nicht anlegen", e);
		}
	}

	// ------------------------------------------------------------------ Aussehen echter Items („vanilla:…“)

	private static final String[] ARMOR_MAT = {"leather", "chainmail", "copper", "iron", "golden", "diamond", "netherite"};
	private static final String[] ARMOR_PART = {"helmet", "chestplate", "leggings", "boots"};

	/** Andere Minecraft-Items, deren Aussehen dieses Item bekommen kann (z. B. Holzschwert → Netheriteschwert). */
	public static List<String> vanillaOptions(String item) {
		List<String> out = new ArrayList<>();
		// Werkzeuge: Schwert, Spitzhacke, Axt, Schaufel, Hacke, Speer in allen 7 Materialien
		for (String tool : ToolLook.TOOLS) {
			if (!item.endsWith("_" + tool)) continue;
			String mat = item.substring(0, item.length() - tool.length() - 1);
			if (ToolLook.materialIndex(mat) < 0) continue;
			for (String m : ToolLook.MATERIALS) if (!m.equals(mat)) out.add(ToolLook.id(m, tool));
		}
		for (String part : ARMOR_PART) {
			if (!item.endsWith("_" + part)) continue;
			for (String mat : ARMOR_MAT) {
				String id = mat + "_" + part;
				if (!id.equals(item)) out.add(id);
			}
		}
		out.removeIf(id -> !BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(id)));
		return out;
	}

	/** Anzeigename einer Skin-Auswahl („vanilla:netherite_sword“ → „Netheritschwert“). */
	public static String skinLabel(String skin) {
		if (skin == null || skin.isEmpty()) return "Original";
		String[] b = BUILTIN.get(skin);
		if (b != null) return b[1];
		if (skin.startsWith("vanilla:")) {
			Identifier id = Identifier.withDefaultNamespace(skin.substring(8));
			if (BuiltInRegistries.ITEM.containsKey(id)) return new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
			return skin.substring(8);
		}
		return skin;
	}

	// ------------------------------------------------------------------ Eingebaute Skins (RandyMC-Ausrüstung)

	/** Eingebaute Skins: Skin-Schlüssel → {Item, Anzeigename, Teil}. Texturen/Modelle liegen in der Mod (blazetracker:island10/…). */
	private static final Map<String, String[]> BUILTIN = new java.util.LinkedHashMap<>();
	static {
		BUILTIN.put("builtin:island10_sword", new String[]{"wooden_sword", "Island 10 Schwert", "sword"});
		BUILTIN.put("builtin:island10_helmet", new String[]{"leather_helmet", "Island 10 Helm", "helmet"});
		BUILTIN.put("builtin:island10_chestplate", new String[]{"leather_chestplate", "Island 10 Chestplate", "chestplate"});
		BUILTIN.put("builtin:island10_leggings", new String[]{"leather_leggings", "Island 10 Leggings", "leggings"});
		BUILTIN.put("builtin:island10_boots", new String[]{"leather_boots", "Island 10 Boots", "boots"});
	}
	/** Server-Modell (RandyMC-Paket) je Teil – ist es geladen, wird es benutzt (exakt wie das echte Item). */
	private static final Map<String, String> SERVER_MODEL = Map.of("sword", "randy:urknall_sword", "helmet", "randy:urknall_helmet",
			"chestplate", "randy:urknall_chestplate", "leggings", "randy:urknall_leggings", "boots", "randy:urknall_boots");
	private static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> ISLAND10_ASSET =
			net.minecraft.resources.ResourceKey.create(net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID,
					Identifier.fromNamespaceAndPath("blazetracker", "island10"));

	/** Skins eines Items: zuerst eingebaute (Island 10), dann Aussehen echter Items, dann eigene PNG-Dateien (ohne .png). */
	public static List<String> skins(String item) {
		List<String> l = new ArrayList<>();
		for (var e : BUILTIN.entrySet()) if (e.getValue()[0].equals(item)) l.add(e.getKey());
		for (String v : vanillaOptions(item)) l.add("vanilla:" + v);
		Map<String, Identifier> m = SKINS.get(item);
		List<String> files = m == null ? new ArrayList<>() : new ArrayList<>(m.keySet());
		files.sort(String::compareTo);
		l.addAll(files);
		return l;
	}

	/** Rüstung am Körper: Item → Rüstungs-Komponente, die stattdessen gezeichnet wird. */
	private static volatile Map<net.minecraft.world.item.Item, net.minecraft.world.item.equipment.Equippable> armorActive = Map.of();
	/** Helme, die als 3D-Modell auf dem Kopf sitzen (statt als Rüstungsschicht), z. B. die Island-10-Krone. */
	private static volatile java.util.Set<net.minecraft.world.item.Item> headModelActive = java.util.Set.of();

	public static net.minecraft.world.item.equipment.Equippable armorEquippable(net.minecraft.world.item.Item item) {
		active();
		return armorActive.isEmpty() ? null : armorActive.get(item);
	}

	/** Soll dieser Helm als Modell auf dem Kopf gezeichnet werden? */
	public static boolean helmetAsModel(ItemStack stack) {
		if (stack.isEmpty()) return false;
		active();
		return !headModelActive.isEmpty() && headModelActive.contains(stack.getItem());
	}

	// ------------------------------------------------------------------ Paket schreiben

	/** Schreibt das Paket neu. Gibt die Anzahl gefundener Skins zurück. */
	public static int write(Minecraft unused) {
		ensureFolders();
		SKINS.clear();
		int count = 0;
		try {
			Path pack = FabricLoader.getInstance().getGameDir().resolve("resourcepacks").resolve(PACK_DIR);
			deleteTree(pack.resolve("assets"));
			Path assets = pack.resolve("assets").resolve(NS);
			Files.createDirectories(assets);
			PackFormat f = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
			String fmt = "[" + f.major() + ", " + f.minor() + "]";
			Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\": {\"description\": \"Lenzo QOL – Skins & Sounds (automatisch)\", "
					+ "\"min_format\": " + fmt + ", \"max_format\": " + fmt + "}}", StandardCharsets.UTF_8);

			// Sounds: jede .ogg im Sound-Ordner wird lenzoqol:<name> (legendary.ogg = eigener Legendär-Alarm)
			SOUNDS.clear();
			StringBuilder json = new StringBuilder("{");
			if (Files.isDirectory(soundDir())) {
				try (Stream<Path> files = Files.list(soundDir())) {
					for (Path ogg : files.filter(x -> x.toString().toLowerCase(Locale.ROOT).endsWith(".ogg")).sorted().toList()) {
						String file = ogg.getFileName().toString();
						String key = clean(file.substring(0, file.length() - 4)).replace(".", "_");
						if (SOUNDS.contains(key)) continue;
						Files.createDirectories(assets.resolve("sounds"));
						Files.copy(ogg, assets.resolve("sounds/" + key + ".ogg"));
						if (json.length() > 1) json.append(", ");
						json.append("\"").append(key).append("\": {\"sounds\": [{\"name\": \"").append(NS).append(':').append(key).append("\", \"volume\": 1.0}]}");
						SOUNDS.add(key);
					}
				}
			}
			if (!SOUNDS.isEmpty()) Files.writeString(assets.resolve("sounds.json"), json.append("}").toString(), StandardCharsets.UTF_8);

			// Skins
			Path skinsRoot = root().resolve("skins");
			if (Files.isDirectory(skinsRoot)) {
				try (Stream<Path> dirs = Files.list(skinsRoot)) {
					for (Path dir : dirs.filter(Files::isDirectory).toList()) {
						String item = clean(dir.getFileName().toString());
						try (Stream<Path> files = Files.list(dir)) {
							for (Path png : files.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".png")).toList()) {
								String file = png.getFileName().toString();
								String name = clean(file.substring(0, file.length() - 4)).replace(".", "_");
								String path = "skin/" + item + "/" + name;
								Path tex = assets.resolve("textures/item/" + path + ".png");
								Files.createDirectories(tex.getParent());
								Files.copy(png, tex);
								Path meta = png.resolveSibling(file + ".mcmeta");              // animierte Texturen
								if (Files.isRegularFile(meta)) Files.copy(meta, tex.resolveSibling(name + ".png.mcmeta"));
								Path model = assets.resolve("models/item/" + path + ".json");
								Files.createDirectories(model.getParent());
								Files.writeString(model, "{\"parent\": \"minecraft:item/handheld\", \"textures\": {\"layer0\": \""
										+ NS + ":item/" + path + "\"}}", StandardCharsets.UTF_8);
								Path def = assets.resolve("items/" + path + ".json");
								Files.createDirectories(def.getParent());
								Files.writeString(def, "{\"model\": {\"type\": \"minecraft:model\", \"model\": \"" + NS + ":item/" + path + "\"}}",
										StandardCharsets.UTF_8);
								SKINS.computeIfAbsent(item, k -> new HashMap<>()).put(file.substring(0, file.length() - 4),
										Identifier.fromNamespaceAndPath(NS, path));
								count++;
							}
						}
					}
				}
			}
		} catch (IOException e) {
			BlazeTrackerClient.LOGGER.warn("Konnte Lenzo-Ressourcenpaket nicht schreiben", e);
		}
		return count;
	}

	/** Paket neu schreiben, aktivieren und Ressourcen neu laden. */
	public static int rebuildAndReload(Minecraft mc) {
		int n = write(mc);
		invalidate();
		PackRepository repo = mc.getResourcePackRepository();
		repo.reload();
		List<String> sel = new ArrayList<>(repo.getSelectedIds());
		if (!sel.contains(PACK_ID) && repo.isAvailable(PACK_ID)) {
			sel.add(PACK_ID);
			repo.setSelected(sel);
			mc.options.updateResourcePacks(repo);        // speichert + lädt neu
		} else {
			mc.reloadResourcePacks();
		}
		return n;
	}

	private static void deleteTree(Path p) throws IOException {
		if (!Files.exists(p)) return;
		try (Stream<Path> s = Files.walk(p)) {
			for (Path x : s.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList()) Files.deleteIfExists(x);
		}
	}

	// ------------------------------------------------------------------ Benutzen

	public static boolean hasLegendarySound() {
		return Minecraft.getInstance().getSoundManager().getSoundEvent(LEGENDARY) != null;
	}

	public static SoundEvent legendarySound() {
		return LEGENDARY_EVENT;
	}

	/** Aktive Skins: Item → Modell (nur geladene). Wird bei Änderungen und alle paar Sekunden neu gebaut. */
	private static volatile Map<net.minecraft.world.item.Item, Identifier> active;
	private static long activeBuilt;

	public static void invalidate() {
		active = null;
		ARMOR_COPIES.clear();
		TextureOverrides.invalidate();
	}

	/** Items, die nur optisch glitzern sollen (aus {@code skinGlint}, in {@link #active()} mitgebaut). */
	private static volatile java.util.Set<net.minecraft.world.item.Item> glintActive = java.util.Set.of();

	/** Glitzer an/aus für ein Item der Skin-Liste. Rein optisch: nur die Zeichen-Kopie bekommt den Glanz. */
	public static boolean glintOn(String item) {
		return BlazeConfig.get().skinGlint.contains(item);
	}

	public static void toggleGlint(String item) {
		BlazeConfig cfg = BlazeConfig.get();
		if (!cfg.skinGlint.remove(item)) cfg.skinGlint.add(item);
		cfg.save();
		invalidate();
	}

	public static boolean anyGlint() {
		active();
		return !glintActive.isEmpty();
	}

	/** Soll dieses Item (nur beim Zeichnen) wie verzaubert glitzern? */
	public static boolean glint(ItemStack stack) {
		if (stack.isEmpty()) return false;
		active();
		return !glintActive.isEmpty() && glintActive.contains(stack.getItem());
	}

	/** Zeichen-Kopien der eigenen Rüstung (Skin und/oder Glanz), Identität des Original-Stacks als Schlüssel. */
	private static final Map<ItemStack, ItemStack> ARMOR_COPIES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
	private static long armorCopiesCleared;

	/** Kopie der Rüstung nur zum Zeichnen: anderes Aussehen am Körper und/oder Glanz. Das echte Item bleibt unverändert. */
	public static ItemStack armorRenderCopy(ItemStack stack, net.minecraft.world.item.equipment.Equippable target, boolean glint) {
		long now = System.currentTimeMillis();
		if (now - armorCopiesCleared > 2000) { ARMOR_COPIES.clear(); armorCopiesCleared = now; }   // Komponenten können sich ändern
		return ARMOR_COPIES.computeIfAbsent(stack, s -> {
			ItemStack c = s.copy();
			if (target != null) {
				c.set(DataComponents.EQUIPPABLE, target);
				c.remove(DataComponents.DYED_COLOR);
			}
			if (glint) c.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			return c;
		});
	}

	private static Map<net.minecraft.world.item.Item, Identifier> active() {
		Map<net.minecraft.world.item.Item, Identifier> a = active;
		long now = System.currentTimeMillis();
		if (a != null && now - activeBuilt < 5000) return a;
		Map<net.minecraft.world.item.Item, Identifier> m = new java.util.IdentityHashMap<>();
		Map<net.minecraft.world.item.Item, net.minecraft.world.item.equipment.Equippable> arm = new java.util.IdentityHashMap<>();
		java.util.Set<net.minecraft.world.item.Item> heads = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		for (var e : BlazeConfig.get().skinSelected.entrySet()) {
			if (e.getValue() == null || e.getValue().isEmpty()) continue;
			Identifier itemId = Identifier.tryParse("minecraft:" + e.getKey());
			if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) continue;
			net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.getValue(itemId);
			Identifier id;
			String[] b = BUILTIN.get(e.getValue());
			if (b != null) {
				if (!b[0].equals(e.getKey())) continue;
				Identifier server = Identifier.tryParse(SERVER_MODEL.get(b[2]));
				id = server != null && WikiData.modelLoaded(server) ? server : Identifier.fromNamespaceAndPath("blazetracker", "island10/" + b[2]);
				net.minecraft.world.entity.EquipmentSlot slot = switch (b[2]) {
					case "helmet" -> net.minecraft.world.entity.EquipmentSlot.HEAD;
					case "chestplate" -> net.minecraft.world.entity.EquipmentSlot.CHEST;
					case "leggings" -> net.minecraft.world.entity.EquipmentSlot.LEGS;
					case "boots" -> net.minecraft.world.entity.EquipmentSlot.FEET;
					default -> null;
				};
				if (slot == net.minecraft.world.entity.EquipmentSlot.HEAD) {
					// Krone: keine Rüstungsschicht, stattdessen das 3D-Modell auf dem Kopf
					arm.put(item, net.minecraft.world.item.equipment.Equippable.builder(slot).build());
					heads.add(item);
				} else if (slot != null) {
					arm.put(item, net.minecraft.world.item.equipment.Equippable.builder(slot).setAsset(ISLAND10_ASSET).build());
				}
			} else if (e.getValue().startsWith("vanilla:")) {
				// Aussehen eines echten Minecraft-Items: dessen Modell (und bei Rüstung dessen Rüstung am Körper)
				Identifier target = Identifier.withDefaultNamespace(e.getValue().substring(8));
				if (!BuiltInRegistries.ITEM.containsKey(target)) continue;
				net.minecraft.world.item.Item t = BuiltInRegistries.ITEM.getValue(target);
				id = t.getDefaultInstance().get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
				var eq = t.getDefaultInstance().get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
				if (eq != null) arm.put(item, eq);
			} else {
				Map<String, Identifier> sk = SKINS.get(e.getKey());
				id = sk == null ? null : sk.get(e.getValue());
			}
			if (id != null && WikiData.modelLoaded(id)) m.put(item, id);
		}
		java.util.Set<net.minecraft.world.item.Item> gl = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		for (String g : BlazeConfig.get().skinGlint) {
			Identifier gid = Identifier.tryParse("minecraft:" + g);
			if (gid != null && BuiltInRegistries.ITEM.containsKey(gid)) gl.add(BuiltInRegistries.ITEM.getValue(gid));
		}
		glintActive = gl;
		armorActive = arm;
		headModelActive = heads;
		active = m;
		activeBuilt = now;
		return m;
	}

	public static boolean anySkin() {
		return !active().isEmpty();
	}

	/** Modell des gewählten Skins für dieses Item, oder null. */
	public static Identifier skinModel(ItemStack stack) {
		if (stack.isEmpty()) return null;
		Map<net.minecraft.world.item.Item, Identifier> a = active();
		return a.isEmpty() ? null : a.get(stack.getItem());
	}

	/** Nächsten Skin für das Item wählen (… → letzter → aus → erster …). Gibt den neuen Namen zurück ("" = aus). */
	public static String cycle(String item) {
		List<String> l = skins(item);
		BlazeConfig cfg = BlazeConfig.get();
		String cur = cfg.skinSelected.getOrDefault(item, "");
		int i = l.indexOf(cur);
		String next = l.isEmpty() ? "" : (i + 1 >= l.size() ? "" : l.get(i + 1));
		cfg.skinSelected.put(item, next);
		cfg.save();
		invalidate();
		return next;
	}

	public static void select(String item, String skin) {
		BlazeConfig.get().skinSelected.put(item, skin);
		BlazeConfig.get().save();
		invalidate();
	}
}
