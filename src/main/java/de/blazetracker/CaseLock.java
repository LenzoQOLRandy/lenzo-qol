package de.blazetracker;

import com.mojang.blaze3d.platform.InputConstants;
import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import de.blazetracker.ui.UiDraw;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Case-Sperre (nur Warzone): Eine Kiste/Enderkiste, in der noch eine Case liegt, lässt sich mit Esc/E nicht schließen,
 * bis alle Cases herausgenommen sind. Ein Smiley-Knopf neben der Kiste hebt die Sperre auf (und setzt sie wieder).
 */
public final class CaseLock {
	private enum Mood { WORRIED, SAD, HAPPY, WINK }

	// 12×12-Smileys: O = Umriss, Y = Gesicht, K = Augen/Mund
	private static final String[] BASE = {
			"...OOOOOO...",
			".OOYYYYYYOO.",
			".OYYYYYYYYO.",
			"OYYKKYYKKYYO",
			"OYYKKYYKKYYO",
			"OYYYYYYYYYYO",
			"OYYYYYYYYYYO",
			"OYYYYYYYYYYO",
			"OYYYYYYYYYYO",
			".OYYYYYYYYO.",
			".OOYYYYYYOO.",
			"...OOOOOO..."};

	private static final int PANEL_W = 150, PANEL_H = 38, FACE = 2;   // Smiley: 12 Pixel × 2 = 24

	private CaseLock() {}

	private static boolean enabled() {
		return BlazeConfig.get().caseLock && Areas.current() == Areas.Area.WARZONE;
	}

	/** Cases in der Kiste (nicht im eigenen Inventar). */
	private static int casesIn(AbstractContainerScreen<?> acs) {
		int n = 0;
		for (Slot sl : acs.getMenu().slots) {
			if (sl.container instanceof Inventory) continue;
			if (ItemHighlight.isCase(sl.getItem())) n += sl.getItem().getCount();
		}
		return n;
	}

	public static void register(Minecraft mc, AbstractContainerScreen<?> acs) {
		if (acs instanceof InventoryScreen || acs instanceof CreativeModeInventoryScreen) return;
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) acs;
		boolean[] unlocked = {false};      // per Smiley entsperrt
		boolean[] hadCases = {false};      // es lagen beim Öffnen/zwischendurch Cases drin
		long[] blockedAt = {0};            // letzter blockierter Schließversuch (Wackeln + trauriger Smiley)
		int[] cases = {0};
		int[] tick = {0};
		int[][] face = {new int[4]};       // Smiley-Fläche x, y, w, h

		ScreenEvents.afterTick(acs).register(s -> {
			if (tick[0]++ % 2 != 0) return;
			cases[0] = enabled() ? casesIn(acs) : 0;
			if (cases[0] > 0) hadCases[0] = true;
		});

		// Esc / Inventar-Taste blockieren, solange Cases drin sind
		ScreenKeyboardEvents.allowKeyPress(acs).register((s, event) -> {
			if (!enabled() || unlocked[0]) return true;
			boolean close = event.isEscape() || mc.options.keyInventory.matches(event);
			if (!close) return true;
			if (!event.isEscape() && s.getFocused() instanceof EditBox) return true;   // Tippen in der Suchleiste
			int n = casesIn(acs);                                                    // live zählen, nicht aus dem Cache
			if (n == 0) return true;
			blockedAt[0] = System.currentTimeMillis();
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 1.0f));
			if (mc.player != null) mc.player.sendOverlayMessage(Component.literal("Erst " + (n == 1 ? "die Case" : "alle " + n + " Cases")
					+ " rausnehmen! (Smiley = entsperren)").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
			return false;
		});

		ScreenMouseEvents.allowMouseClick(acs).register((s, event) -> {
			int[] f = face[0];
			boolean onFace = f[2] > 0 && event.x() >= f[0] && event.x() < f[0] + f[2] && event.y() >= f[1] && event.y() < f[1] + f[3];
			if (onFace && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				unlocked[0] = !unlocked[0];
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), unlocked[0] ? 1.4f : 0.9f, 0.6f));
				return false;
			}
			// Inventar-Taste auf einer Maustaste: ebenfalls blockieren
			if (enabled() && !unlocked[0] && mc.options.keyInventory.matchesMouse(event) && casesIn(acs) > 0) {
				blockedAt[0] = System.currentTimeMillis();
				return false;
			}
			return true;
		});

		ScreenEvents.afterExtract(acs).register((s, g, mx, my, delta) -> {
			face[0] = new int[4];
			if (!enabled() || (!hadCases[0] && cases[0] == 0)) return;   // nur Kisten, in denen Cases waren
			int lx = acc.blazetracker$getLeftPos(), ly = acc.blazetracker$getTopPos(), iw = acc.blazetracker$getImageWidth();
			// unten rechts neben der Kiste (oben rechts können die Buch-Kategorie-Knöpfe stehen)
			int ih = acc.blazetracker$getImageHeight();
			int x = lx + iw + 6, y = ly + ih - PANEL_H;
			if (x + PANEL_W > s.width - 2) x = Math.max(2, lx - PANEL_W - 6);
			long since = System.currentTimeMillis() - blockedAt[0];
			if (since < 400) x += (int) Math.round(Math.sin(since / 400.0 * Math.PI * 6) * 4 * (1 - since / 400.0));   // wackeln

			boolean locked = cases[0] > 0 && !unlocked[0];
			Mood mood = unlocked[0] ? Mood.WINK : cases[0] == 0 ? Mood.HAPPY : since < 1200 ? Mood.SAD : Mood.WORRIED;
			int accent = unlocked[0] ? 0xFFA0A4AE : cases[0] == 0 ? 0xFF55FF55 : 0xFFFF5555;

			// Feld
			UiDraw.round(g, x + 2, y + 3, PANEL_W, PANEL_H, 0x60000000);
			UiDraw.round(g, x, y, PANEL_W, PANEL_H, 0xF014161B);
			UiDraw.roundOutline(g, x, y, PANEL_W, PANEL_H, accent);
			g.fill(x + 1, y + 2, x + 3, y + PANEL_H - 2, accent);

			// Smiley-Knopf
			int fx = x + 7, fy = y + (PANEL_H - 24) / 2;
			boolean hov = mx >= fx - 2 && mx < fx + 26 && my >= fy - 2 && my < fy + 26;
			if (hov) UiDraw.round(g, fx - 3, fy - 3, 30, 30, 0x30FFFFFF);
			drawFace(g, fx, fy, mood, hov);
			face[0] = new int[]{fx - 3, fy - 3, 30, 30};

			// Text
			int tx = fx + 30;
			String l1, l2, l3;
			int c1;
			if (unlocked[0]) {
				l1 = "Sperre aus"; c1 = 0xFFDDDDDD;
				l2 = cases[0] > 0 ? "noch " + cases[0] + (cases[0] == 1 ? " Case drin" : " Cases drin") : "keine Cases mehr";
				l3 = "Smiley = wieder sperren";
			} else if (locked) {
				l1 = "Kiste gesperrt"; c1 = 0xFFFF5555;
				l2 = "noch " + cases[0] + (cases[0] == 1 ? " Case drin" : " Cases drin");
				l3 = "Smiley = entsperren";
			} else {
				l1 = "Alles raus ✔"; c1 = 0xFF55FF55;
				l2 = "Kiste kann zu";
				l3 = "";
			}
			int avail = x + PANEL_W - 5 - tx;
			fitText(g, mc, Component.literal(l1).withStyle(st -> st.withBold(true)), tx, y + 5, c1, avail);
			fitText(g, mc, Component.literal(l2), tx, y + 16, 0xFFFFFFFF, avail);
			if (!l3.isEmpty()) {
				g.pose().pushMatrix();
				g.pose().translate(tx, y + 27);
				g.pose().scale(0.75f, 0.75f);
				g.text(mc.font, l3, 0, 0, 0xFF8C92A0, false);
				g.pose().popMatrix();
			}
			if (hov) g.setComponentTooltipForNextFrame(mc.font, java.util.List.of(
					Component.literal(unlocked[0] ? "Sperre wieder einschalten" : "Sperre aufheben").withStyle(ChatFormatting.YELLOW),
					Component.literal("Esc/E schließt die Kiste erst, wenn alle Cases raus sind").withStyle(ChatFormatting.GRAY)), mx, my);
		});
	}

	/** Text zeichnen; ist er breiter als der Platz, wird er kleiner gezeichnet statt über den Rand zu laufen. */
	private static void fitText(GuiGraphicsExtractor g, Minecraft mc, Component c, int x, int y, int color, int avail) {
		int w = mc.font.width(c);
		if (w <= avail) { g.text(mc.font, c, x, y, color, true); return; }
		float sc = Math.max(0.6f, avail / (float) w);
		g.pose().pushMatrix();
		g.pose().translate(x, y + (1 - sc) * 4);
		g.pose().scale(sc, sc);
		g.text(mc.font, c, 0, 0, color, true);
		g.pose().popMatrix();
	}

	/** Smiley für die Vorschau im Menü: 0 besorgt (gesperrt), 1 traurig, 2 fröhlich (alle Cases raus), 3 zwinkernd (entsperrt). */
	public static void drawFacePreview(GuiGraphicsExtractor g, int x, int y, int mood) {
		Mood[] m = Mood.values();
		drawFace(g, x, y, m[Math.floorMod(mood, m.length)], false);
	}

	/** Pixel-Smiley (24×24) mit Stimmung. */
	private static void drawFace(GuiGraphicsExtractor g, int x, int y, Mood mood, boolean hover) {
		String[] px = BASE.clone();
		switch (mood) {
			case HAPPY -> {
				px[7] = "OYKYYYYYYKYO";
				px[8] = "OYYKKKKKKYYO";
			}
			case SAD -> {
				px[7] = "OYYYKKKKYYYO";
				px[8] = "OYYKYYYYKYYO";
				px[3] = "OYKKYYYYKKYO";        // traurige Augenbrauen
			}
			case WINK -> {
				px[3] = "OYYKKYYYYYYO";
				px[4] = "OYYKKYYKKKYO";
				px[7] = "OYKYYYYYYKYO";
				px[8] = "OYYKKKKKKYYO";
			}
			default -> px[8] = "OYYYKKKKYYYO";   // gerader Mund
		}
		int yellow = mood == Mood.WINK ? 0xFFE8E0A0 : hover ? 0xFFFFE066 : 0xFFFFD43B;
		int dark = 0xFF3A2A00;
		for (int r = 0; r < 12; r++) {
			for (int c = 0; c < 12; c++) {
				char ch = px[r].charAt(c);
				if (ch == '.') continue;
				int col = ch == 'Y' ? yellow : dark;
				g.fill(x + c * FACE, y + r * FACE, x + (c + 1) * FACE, y + (r + 1) * FACE, col);
			}
		}
		if (mood == Mood.HAPPY) {   // rote Bäckchen
			g.fill(x + 2 * FACE, y + 6 * FACE, x + 3 * FACE, y + 7 * FACE, 0xFFFF9A7A);
			g.fill(x + 9 * FACE, y + 6 * FACE, x + 10 * FACE, y + 7 * FACE, 0xFFFF9A7A);
		}
	}
}
