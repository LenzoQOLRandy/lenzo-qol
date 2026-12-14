package de.blazetracker;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Server-Texturen pro Item ausschalten.
 *
 * Server-Resourcepacks geben Items ein eigenes Aussehen über die Item-Komponenten
 * {@code minecraft:item_model} und/oder {@code minecraft:custom_model_data}.
 * Für ausgeschaltete Items wird beim Zeichnen eine Kopie ohne diese Komponenten benutzt –
 * dann sieht man das normale Item (bzw. das aus dem eigenen Texturenpaket).
 */
public final class TextureOverrides {
	private static final Set<String> KEYS = new HashSet<>();

	private TextureOverrides() {}

	public static void reload() {
		RESULT.clear();
		KEYS.clear();
		for (BlazeConfig.TextureEntry e : BlazeConfig.get().vanillaTextures) KEYS.add(e.key);
	}

	/** Schlüssel für das besondere Aussehen eines Items, oder {@code null}, wenn es normal aussieht. */
	public static String keyOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		Identifier def = stack.getPrototype().get(DataComponents.ITEM_MODEL);
		CustomModelData cmd = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		boolean customModel = model != null && !model.equals(def);
		if (!customModel && cmd == null) return null;
		return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + (customModel ? model : "") + "|"
				+ (cmd == null ? "" : cmd.floats() + "" + cmd.flags() + cmd.strings() + cmd.colors());
	}

	public static boolean isDisabled(ItemStack stack) {
		if (KEYS.isEmpty()) return false;
		String key = keyOf(stack);
		return key != null && KEYS.contains(key);
	}

	/** Ergebnis pro Stack merken (ItemStack vergleicht per Identität): Original = nichts zu tun. */
	private static final java.util.Map<ItemStack, ItemStack> RESULT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
	private static long resultCleared;

	public static void invalidate() {
		RESULT.clear();
	}

	/**
	 * Wie {@link #apply(ItemStack)}, aber Skins nur für eigene Items (Inventar, Hand, Kisten) –
	 * Items in der Hand anderer Spieler behalten ihr echtes Aussehen (wichtig im PvP).
	 */
	/** Menü-Vorschau: Items im Original zeichnen (z. B. „vorher“ beim Werkzeug-Aussehen). Nur im Render-Thread setzen. */
	public static boolean bypass;

	public static ItemStack apply(ItemStack stack, net.minecraft.world.entity.ItemOwner owner) {
		if (bypass) return stack;
		if (owner != null) {
			var living = owner.asLivingEntity();
			if (living != null && living != net.minecraft.client.Minecraft.getInstance().player
					&& (UserPack.skinModel(stack) != null || ToolLook.target(stack) != null || UserPack.glint(stack))) {
				if (KEYS.isEmpty() || !isDisabled(stack)) return stack;
				ItemStack copy = stack.copy();
				Identifier def = stack.getPrototype().get(DataComponents.ITEM_MODEL);
				if (def != null) copy.set(DataComponents.ITEM_MODEL, def);
				else copy.remove(DataComponents.ITEM_MODEL);
				copy.remove(DataComponents.CUSTOM_MODEL_DATA);
				return copy;
			}
		}
		return apply(stack);
	}

	/** Wird vom Mixin für jedes gezeichnete Item in jedem Bild aufgerufen – muss billig sein. */
	public static ItemStack apply(ItemStack stack) {
		if (stack.isEmpty() || (KEYS.isEmpty() && !UserPack.anySkin() && !ToolLook.active() && !UserPack.anyGlint())) return stack;   // schneller Weg: nichts aktiv
		long now = System.currentTimeMillis();
		if (now - resultCleared > 2000) { RESULT.clear(); resultCleared = now; }       // Komponenten können sich ändern
		ItemStack r = RESULT.get(stack);
		if (r == null) {
			r = compute(stack);
			RESULT.put(stack, r);
		}
		return r;
	}

	private static ItemStack compute(ItemStack stack) {
		ItemStack r = computeLook(stack);
		// Nur-Glanz: die Zeichen-Kopie glitzert wie verzaubert – das echte Item bekommt keine Verzauberung
		if (UserPack.glint(stack)) {
			if (r == stack) r = stack.copy();
			r.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		return r;
	}

	private static ItemStack computeLook(ItemStack stack) {
		Identifier skin = UserPack.skinModel(stack);
		if (skin != null) {
			ItemStack copy = stack.copy();
			copy.set(DataComponents.ITEM_MODEL, skin);
			copy.remove(DataComponents.CUSTOM_MODEL_DATA);
			return copy;
		}
		// Werkzeug-Aussehen (nach dem Skin, vor der Server-Textur): Vanilla-Modell des Ziel-Materials
		Identifier look = ToolLook.model(stack);
		if (look != null) {
			ItemStack copy = stack.copy();
			copy.set(DataComponents.ITEM_MODEL, look);
			copy.remove(DataComponents.CUSTOM_MODEL_DATA);
			return copy;
		}
		if (KEYS.isEmpty() || !isDisabled(stack)) return stack;
		ItemStack copy = stack.copy();
		Identifier def = stack.getPrototype().get(DataComponents.ITEM_MODEL);
		if (def != null) copy.set(DataComponents.ITEM_MODEL, def);
		else copy.remove(DataComponents.ITEM_MODEL);
		copy.remove(DataComponents.CUSTOM_MODEL_DATA);
		return copy;
	}

	public enum Result { DISABLED, ENABLED, NOT_CUSTOM }

	/** Schaltet die Server-Textur für dieses Item-Aussehen um. */
	public static Result toggle(ItemStack stack) {
		String key = keyOf(stack);
		if (key == null) return Result.NOT_CUSTOM;
		BlazeConfig cfg = BlazeConfig.get();
		Result r;
		if (KEYS.contains(key)) {
			cfg.vanillaTextures.removeIf(e -> Objects.equals(e.key, key));
			r = Result.ENABLED;
		} else {
			cfg.vanillaTextures.add(new BlazeConfig.TextureEntry(key,
					BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getHoverName().getString()));
			r = Result.DISABLED;
		}
		cfg.save();
		reload();
		return r;
	}

	public static void remove(BlazeConfig.TextureEntry entry) {
		BlazeConfig.get().vanillaTextures.remove(entry);
		BlazeConfig.get().save();
		reload();
	}

	public static void clear() {
		BlazeConfig.get().vanillaTextures.clear();
		BlazeConfig.get().save();
		reload();
	}
}
