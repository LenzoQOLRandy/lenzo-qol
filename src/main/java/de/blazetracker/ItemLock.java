package de.blazetracker;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Item-Lock pro Inventar-Slot:
 * - gesperrte Slots können nicht gedroppt, verschoben oder getauscht werden
 * - liegt in einem gesperrten Slot ein Werkzeug mit ≤ X % Haltbarkeit, kann man damit nicht mehr abbauen/angreifen
 *   → großer Titel „REPARIER DEIN TOOL!“ + nervige Sounds
 */
public final class ItemLock {
	private static long lastWarn;
	private static boolean conflictHintShown;
	private static boolean warnedLow;

	private ItemLock() {}

	public static boolean isLocked(int invIndex) {
		return invIndex >= 0 && BlazeConfig.get().lockedSlots.contains(invIndex);
	}

	/** Index im Spieler-Inventar (0–8 Hotbar, 9–35 Inventar, 36–39 Rüstung, 40 Zweithand) oder -1. */
	public static int indexOf(Slot slot) {
		if (slot == null || !(slot.container instanceof Inventory)) return -1;
		return slot.getContainerSlot();
	}

	public static boolean isLocked(Slot slot) {
		return isLocked(indexOf(slot));
	}

	public static void toggle(Minecraft mc, int invIndex) {
		if (invIndex < 0 || mc.player == null) return;
		BlazeConfig cfg = BlazeConfig.get();
		boolean now;
		if (cfg.lockedSlots.contains(invIndex)) {
			cfg.lockedSlots.remove((Integer) invIndex);
			now = false;
		} else {
			cfg.lockedSlots.add(invIndex);
			now = true;
		}
		cfg.save();
		if (now) showConflictHint(mc);
		mc.player.sendOverlayMessage(now
				? Component.literal("Slot gesperrt").withStyle(ChatFormatting.GOLD)
				: Component.literal("Slot entsperrt").withStyle(ChatFormatting.GRAY));
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, now ? 1.6f : 0.9f));
	}

	// ------------------------------------------------------------------ Andere Slot-Sperren erkennen

	/** Andere Tastenbelegungen auf derselben Taste wie der Item-Lock. */
	public static List<String> keyConflicts(Minecraft mc) {
		List<String> out = new ArrayList<>();
		KeyMapping mine = BlazeTrackerClient.lockKey;
		if (mine == null || mine.isUnbound() || mc.options == null) return out;
		for (KeyMapping k : mc.options.keyMappings) {
			if (k == mine || !k.same(mine)) continue;
			out.add(Component.translatable(k.getName()).getString() + " (" + k.getCategory().label().getString() + ")");
		}
		return out;
	}

	/** Installierte Mods, die selbst Slots sperren können (und dann ein eigenes Schloss zeichnen). */
	public static List<String> otherLockMods() {
		List<String> out = new ArrayList<>();
		for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
			String id = m.getMetadata().getId().toLowerCase(Locale.ROOT);
			String name = m.getMetadata().getName();
			if (id.equals(BlazeTrackerClient.MOD_ID)) continue;
			String n = name.toLowerCase(Locale.ROOT);
			if (id.equals("inventoryprofilesnext") || id.contains("slotlock") || id.contains("lockslot") || id.contains("itemlock")
					|| n.contains("slot lock") || n.contains("lock slot") || n.contains("item lock") || n.contains("inventory profiles")) {
				out.add(name);
			}
		}
		return out;
	}

	/** Einmal pro Spielstart erklären, woher ein zweites Schloss kommt. */
	private static void showConflictHint(Minecraft mc) {
		if (conflictHintShown || mc.player == null) return;
		List<String> keys = keyConflicts(mc), mods = otherLockMods();
		if (keys.isEmpty() && mods.isEmpty()) return;
		conflictHintShown = true;
		String k = BlazeTrackerClient.lockKey.getTranslatedKeyMessage().getString();
		mc.player.sendSystemMessage(Component.literal("[Lenzo QOL] ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal("Das Schloss unten rechts ist von Lenzo QOL. Ein Schloss oben links kommt von einem anderen Mod:")
						.withStyle(ChatFormatting.GRAY)));
		for (String m : mods) {
			mc.player.sendSystemMessage(Component.literal("  • Mod mit eigener Slot-Sperre: " + m).withStyle(ChatFormatting.YELLOW));
		}
		for (String c : keys) {
			mc.player.sendSystemMessage(Component.literal("  • Taste [" + k + "] ist auch belegt mit: " + c).withStyle(ChatFormatting.YELLOW));
		}
		mc.player.sendSystemMessage(Component.literal("  → Dort die Slot-Sperre ausschalten bzw. die Taste ändern (Optionen → Steuerung).")
				.withStyle(ChatFormatting.GRAY));
	}

	public static void unlockAll() {
		BlazeConfig.get().lockedSlots.clear();
		BlazeConfig.get().save();
	}

	/** Haltbarkeit zu niedrig? (nur für beschädigbare Items) */
	public static boolean tooLow(ItemStack st) {
		if (st == null || st.isEmpty() || !st.isDamageableItem()) return false;
		int max = st.getMaxDamage();
		int left = max - st.getDamageValue();
		return left <= Math.max(1, Math.ceil(max * BlazeConfig.get().lockMinDurability / 100.0));
	}

	/** Darf das ausgewählte Item gerade benutzt werden (Abbauen/Angreifen)? */
	public static boolean blockUse(LocalPlayer p) {
		if (p == null) return false;
		int sel = p.getInventory().getSelectedSlot();
		return isLocked(sel) && tooLow(p.getInventory().getSelectedItem());
	}

	/** Großer Titel + nervige Sounds (höchstens alle 0,6 s). */
	public static void warn(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (now - lastWarn < 600 || mc.player == null) return;
		lastWarn = now;
		ItemStack st = mc.player.getInventory().getSelectedItem();
		int left = st.getMaxDamage() - st.getDamageValue();
		mc.gui.hud.setTimes(0, 30, 10);
		mc.gui.hud.setTitle(Component.literal("REPARIER DEIN TOOL!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		mc.gui.hud.setSubtitle(Component.literal("Nur noch " + left + " / " + st.getMaxDamage() + " Haltbarkeit")
				.withStyle(ChatFormatting.YELLOW));
		var sm = mc.getSoundManager();
		sm.play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 0.6f, 0.9f));
		sm.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS, 0.5f));
		sm.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_DIDGERIDOO, 0.5f));
		sm.play(SimpleSoundInstance.forUI(SoundEvents.VILLAGER_NO, 1.0f));
	}

	/** Jede Tick: einmal warnen, sobald ein gesperrtes Werkzeug unter die Grenze fällt. */
	public static void tick(Minecraft mc) {
		boolean low = blockUse(mc.player);
		if (low && !warnedLow) warn(mc);
		warnedLow = low;
	}

	public static void dropBlocked(Minecraft mc) {
		if (mc.player == null) return;
		mc.player.sendOverlayMessage(Component.literal("Gesperrtes Item – kann nicht gedroppt werden").withStyle(ChatFormatting.RED));
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.VILLAGER_NO, 1.2f));
	}

	// ------------------------------------------------------------------ Schloss-Symbol


	/** Zeichnet ein kleines Schloss; (x, y) = linke obere Ecke des 16×16-Item-Feldes. */
	/** Rotes X über einen gesperrten Slot (16×16 ab x/y). */
	public static void drawLock(GuiGraphicsExtractor g, int x, int y) {
		// liegt hinter dem Item: durchsichtig, damit das Item klar zu sehen bleibt
		g.fill(x, y, x + 16, y + 16, 0x24FF0000);              // leichter roter Schleier
		for (int i = 0; i < 14; i++) {                          // dunkle Kontur
			clip(g, x, y, i, i, 4, 3, 0x50300000);
			clip(g, x, y, 12 - i, i, 4, 3, 0x50300000);
		}
		for (int i = 0; i < 14; i++) {                          // rotes X, 2 px breit
			clip(g, x, y, 1 + i, 1 + i, 2, 1, 0x70FF2A2A);
			clip(g, x, y, 13 - i, 1 + i, 2, 1, 0x70FF2A2A);
		}
	}

	private static void clip(GuiGraphicsExtractor g, int x, int y, int dx, int dy, int w, int h, int col) {
		int x0 = Math.max(0, dx), y0 = Math.max(0, dy), x1 = Math.min(16, dx + w), y1 = Math.min(16, dy + h);
		if (x1 > x0 && y1 > y0) g.fill(x + x0, y + y0, x + x1, y + y1, col);
	}
}
