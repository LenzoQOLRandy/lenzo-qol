package de.blazetracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.phys.BlockHitResult;

import java.util.HashMap;
import java.util.Map;

/**
 * Zählt geöffnete Kisten und Enderkisten in der Warzone: Rechtsklick auf den Block merken,
 * gezählt wird erst, wenn innerhalb von 1 s wirklich ein Container-Fenster aufgeht.
 * Dieselbe Kiste innerhalb von 10 s zählt nur einmal.
 */
public final class ChestCounter {
	private static BlockPos pendingPos;
	private static boolean pendingEnder;
	private static long pendingAt;
	private static final Map<BlockPos, Long> LAST = new HashMap<>();

	private ChestCounter() {}

	public static InteractionResult onUse(Level level, BlockHitResult hit) {
		if (!level.isClientSide()) return InteractionResult.PASS;
		BlockPos pos = hit.getBlockPos();
		Block b = level.getBlockState(pos).getBlock();
		boolean ender = b instanceof EnderChestBlock;
		if (!(b instanceof ChestBlock) && !ender) return InteractionResult.PASS;
		if (Areas.current() != Areas.Area.WARZONE) return InteractionResult.PASS;
		pendingPos = pos.immutable();
		pendingEnder = ender;
		pendingAt = System.currentTimeMillis();
		return InteractionResult.PASS;
	}

	/**
	 * Bei jedem neu geöffneten Fenster aufrufen. Welche Kiste geöffnet wurde, kommt in erster Linie aus dem
	 * angeschauten Block (Fadenkreuz) – das klappt unabhängig vom Rechtsklick-Event, den andere Mods abfangen können.
	 */
	public static void onScreen(Minecraft mc, Screen screen) {
		if (!(screen instanceof AbstractContainerScreen<?>) || screen instanceof InventoryScreen
				|| screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) return;
		if (Areas.current() != Areas.Area.WARZONE || mc.level == null) { pendingPos = null; return; }
		long now = System.currentTimeMillis();
		BlockPos pos = null;
		if (mc.hitResult instanceof BlockHitResult bh && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
			Block b = mc.level.getBlockState(bh.getBlockPos()).getBlock();
			if (b instanceof ChestBlock || b instanceof EnderChestBlock) {
				pos = bh.getBlockPos().immutable();
				pendingEnder = b instanceof EnderChestBlock;
			}
		}
		if (pos == null && pendingPos != null && now - pendingAt <= 1500) pos = pendingPos;   // Rückfall: Rechtsklick-Event
		pendingPos = null;
		if (pos == null) {
			// Auf RandyMC sind Warzone-Kisten nicht immer normale Kisten-Blöcke (z. B. „Booster Kiste“):
			// dann am Fenstertitel erkennen – „Kiste“/„Chest“/„Truhe“ = Kiste, „Ender“ = Enderkiste.
			String title = screen.getTitle().getString().toLowerCase(java.util.Locale.ROOT);
			boolean ender = title.contains("ender");
			if (!ender && !title.contains("kiste") && !title.contains("chest") && !title.contains("truhe")) return;
			if (title.equals(lastTitle) && now - lastTitleAt < 2000) return;   // gleiches Fenster neu aufgebaut (z. B. Fenstergröße)
			lastTitle = title;
			lastTitleAt = now;
			count(ender);
			return;
		}
		LAST.values().removeIf(t -> now - t > 10_000);
		// Doppelkisten: beide Hälften gelten als dieselbe Kiste
		for (BlockPos p : LAST.keySet()) if (p.distManhattan(pos) <= 1) return;
		LAST.put(pos, now);
		lastTitle = screen.getTitle().getString().toLowerCase(java.util.Locale.ROOT);
		lastTitleAt = now;
		count(pendingEnder);
	}

	private static String lastTitle = "";
	private static long lastTitleAt;

	private static void count(boolean ender) {
		BlazeConfig cfg = BlazeConfig.get();
		if (ender) cfg.wzEnderOpened++;
		else cfg.wzChestsOpened++;
		cfg.saveLater();
		CaseHud.INSTANCE.invalidate();      // Anzeige sofort aktualisieren
	}

	public static void reset() {
		BlazeConfig.get().wzChestsOpened = 0;
		BlazeConfig.get().wzEnderOpened = 0;
		LAST.clear();
	}
}
