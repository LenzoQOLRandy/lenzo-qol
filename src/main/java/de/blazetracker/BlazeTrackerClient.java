package de.blazetracker;

import com.mojang.blaze3d.platform.InputConstants;
import de.blazetracker.mixin.AbstractContainerScreenAccessor;
import de.blazetracker.screen.HudEditScreen;
import de.blazetracker.screen.SettingsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class BlazeTrackerClient implements ClientModInitializer {
	public static final String MOD_ID = "blazetracker";
	public static final Logger LOGGER = LoggerFactory.getLogger("Lenzo QOL");

	/** Anzeigen, die im Spiel (HUD) gezeichnet werden. */
	public static final List<HudBox> HUD_BOXES = List.of(BoosterHud.INSTANCE, BoosterTimersHud.INSTANCE, KitHud.INSTANCE, SessionHud.INSTANCE, DurabilityHud.INSTANCE, PresenceHud.INSTANCE, CaseHud.INSTANCE, RateHud.FISHING, RateHud.ISLAND, ChestHistoryHud.INSTANCE, WaveHud.INSTANCE, SkillHud.INSTANCE, de.blazetracker.gem.GemBar.INSTANCE);
	/** Alle Anzeigen, die im Bearbeiten-Modus verschoben werden können. */
	public static final List<HudBox> ALL_BOXES = List.of(BoosterHud.INSTANCE, BoosterTimersHud.INSTANCE, KitHud.INSTANCE, SessionHud.INSTANCE, DurabilityHud.INSTANCE, PresenceHud.INSTANCE, CaseHud.INSTANCE, RateHud.FISHING, RateHud.ISLAND, ChestHistoryHud.INSTANCE, WaveHud.INSTANCE, SkillHud.INSTANCE, de.blazetracker.gem.GemBar.INSTANCE, InventoryValueBox.INSTANCE);

	public static KeyMapping textureKey;
	public static KeyMapping lockKey;
	public static KeyMapping waypointKey;
	public static KeyMapping skinKey;
	public static KeyMapping highlightKey;
	public static KeyMapping wavePauseKey;
	public static KeyMapping editKey;

	@Override
	public void onInitializeClient() {
		BlazeConfig.load();
		BundledWaypoints.applyFromJar(BlazeConfig.get());
		ItemPrices.load();
		TextureOverrides.reload();
		UserPack.write(null);

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		KeyMapping settingsKey = key("settings", InputConstants.KEY_K, category);
		editKey = key("edit", InputConstants.KEY_J, category);
		textureKey = key("texture", InputConstants.KEY_H, category);
		KeyMapping blockKey = key("blocks", InputConstants.KEY_B, category);
		KeyMapping sessionResetKey = key("session_reset", InputConstants.KEY_U, category);
		lockKey = key("lock", InputConstants.KEY_L, category);
		waypointKey = key("waypoint", InputConstants.KEY_G, category);
		skinKey = key("skin", InputConstants.KEY_O, category);
		KeyMapping pauseKey = key("session_pause", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping routeSkipKey = key("route_skip", InputConstants.UNKNOWN.getValue(), category);
		highlightKey = key("highlight_add", InputConstants.UNKNOWN.getValue(), category);
		wavePauseKey = key("waves_pause", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping mobKey = key("vanilla_mobs", InputConstants.KEY_F7, category);

		// /gegner – zeigt alle Gegner-Teams und wer davon online ist
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
				net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("gegner")
						.executes(c -> { Enemies.printOnline(Minecraft.getInstance()); return 1; })));
		// /team – eigenes Team mit online/AFK/offline (falls der Server selbst /team hat: /meinteam)
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> {
			dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("team")
					.executes(c -> { Enemies.printTeam(Minecraft.getInstance()); return 1; }));
			dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("meinteam")
					.executes(c -> { Enemies.printTeam(Minecraft.getInstance()); return 1; }));
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (settingsKey.consumeClick()) mc.gui.setScreen(new SettingsScreen(null));
			while (editKey.consumeClick()) mc.gui.setScreen(new HudEditScreen(null));
			while (blockKey.consumeClick()) {
				BlazeConfig cfg = BlazeConfig.get();
				cfg.blockHighlight = !cfg.blockHighlight;
				cfg.save();
				BlockHighlighter.markDirty();
				if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(
						cfg.blockHighlight ? "Block-Highlight AN" : "Block-Highlight AUS")
						.withStyle(cfg.blockHighlight ? ChatFormatting.GREEN : ChatFormatting.RED));
			}
			BlockHighlighter.tick(mc);
			while (sessionResetKey.consumeClick()) {
				MiningSession.reset();
				if (mc.player != null) mc.player.sendOverlayMessage(
						Component.literal("Mining-Session zurückgesetzt").withStyle(ChatFormatting.YELLOW));
			}
			InvSnapshot.tick(mc);
			MiningSession.tick(mc);
			// Ohne Inventar: ausgewählten Hotbar-Slot sperren/entsperren
			while (lockKey.consumeClick()) {
				if (mc.player != null) ItemLock.toggle(mc, mc.player.getInventory().getSelectedSlot());
			}
			ItemLock.tick(mc);
			DurabilityHud.tick(mc);
			Areas.tick(mc);
			PresenceFeed.tick(mc);
			while (mobKey.consumeClick()) MobModels.toggle(mc);
			MobModels.tick(mc);
			CaseTracker.tick(mc);
			ItemRateTracker.FISHING.tick(mc);
			ItemRateTracker.ISLAND.tick(mc);
			WaveTracker.tick(mc);
			SkillXp.tick(mc);
			while (wavePauseKey.consumeClick()) {
				boolean p = WaveTracker.togglePause();
				if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(p ? "Wellen-Session pausiert" : "Wellen-Session läuft weiter")
						.withStyle(p ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
			}
			BlazeConfig.flushLater();
			while (waypointKey.consumeClick()) Waypoints.toggleLookedAt(mc);
			WaypointRoute.tick(mc);
			WaypointRoute.tickPath(mc);
			Waypoints.tick(mc);
			BundledWaypoints.tick(mc);
			while (routeSkipKey.consumeClick()) {
				WaypointRoute.skip();
				var t = WaypointRoute.target();
				if (mc.player != null && t != null) mc.player.sendOverlayMessage(Component.literal("Nächste Kiste: " + t.name).withStyle(ChatFormatting.GREEN));
			}
			while (pauseKey.consumeClick()) {
				boolean p = MiningSession.togglePause();
				if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(p ? "Mining-Session pausiert" : "Mining-Session läuft weiter")
						.withStyle(p ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
			}
			while (skinKey.consumeClick()) {
				if (mc.player == null) continue;
				ItemStack hand = mc.player.getMainHandItem();
				String item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(hand.getItem()).getPath();
				if (hand.isEmpty() || UserPack.skins(item).isEmpty()) {
					mc.player.sendOverlayMessage(Component.literal("Keine Skins für dieses Item – Menü (K) → Items → Skins").withStyle(ChatFormatting.GRAY));
					continue;
				}
				String s = UserPack.cycle(item);
				mc.player.sendOverlayMessage(Component.literal(s.isEmpty() ? "Skin aus (Original)" : "Skin: " + UserPack.skinLabel(s)).withStyle(ChatFormatting.AQUA));
			}
			// Ohne offenes Inventar: Item in der Hand umschalten
			while (textureKey.consumeClick()) {
				if (mc.player != null) toggleTexture(mc, mc.player.getMainHandItem());
			}
			// 3.3: Discord-Link-Erinnerung (nur lokal im eigenen Chat)
			de.blazetracker.discord.DiscordReminder.tick(mc);
			de.blazetracker.anim.BookAnimation.tick(mc);
			// 3.5: Gem-Ziel – liest nur das Scoreboard rechts
			de.blazetracker.gem.GemGoal.tick(mc);
		});

		// Beim Beenden und beim Verlassen eines Servers sofort speichern (Session, Tracker, Kisten …)
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> BlazeConfig.get().save());
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { WaveTracker.onDisconnect(); de.blazetracker.anim.BookAnimation.cancel(); de.blazetracker.gem.GemGoal.onDisconnect(); BlazeConfig.get().save(); });
		// Neue Version: einmal speichern, damit configVersion stimmt (Sicherung wurde beim Laden angelegt)
		BlazeConfig.get().save();

		// Booster-Nachrichten im Chat erkennen
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			BoosterTracker.onMessage(message); KitTracker.onMessage(message); MiningSession.onMessage(message);
			WaveTracker.onChat(message); SkillXp.onMessage(message);
			// 3.3: Discord-Booster-Meldung – nur Systemzeilen vom Server (nie Spieler-Chat, nie Actionbar)
			de.blazetracker.discord.DiscordAlerts.onGameMessage(message, overlay);
		});
		ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
			BoosterTracker.onMessage(message); KitTracker.onMessage(message); MiningSession.onMessage(message);
		});

		// Itemwert + Hinweis zur Server-Textur im Tooltip
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (stack.isEmpty()) return;
			EnchantTooltip.apply(lines);
			if (TradeValue.appendTooltip(stack, lines)) return;
			// Verzauberungsbuch: Kategorie dazuschreiben (z. B. Erfahrung orange = Spitzhacke, gelb = Angel)
			BookCategory.Cat bookCat = BookCategory.of(stack);
			if (bookCat != null) lines.add(Component.literal("Buch für: " + bookCat.forWhat() + " (" + bookCat.label() + ")")
					.withStyle(st -> st.withColor(bookCat.color())));
			int price = BlazeConfig.get().tooltipValue ? ItemPrices.priceOf(stack.getItem()) : 0;
			if (price > 0) {
				int count = stack.getCount();
				String text = count > 1
						? "Wert: " + count + " × " + Fmt.num(price) + " = " + Fmt.num((long) count * price) + " Gems"
						: "Wert: " + Fmt.num(price) + " Gems";
				lines.add(Component.literal(text).withStyle(ChatFormatting.AQUA));
			}
			if (TextureOverrides.keyOf(stack) != null) {
				String k = textureKey.getTranslatedKeyMessage().getString();
				lines.add(Component.literal(TextureOverrides.isDisabled(stack)
								? "Server-Textur aus · [" + k + "] an"
								: "Server-Textur · [" + k + "] ausschalten")
						.withStyle(ChatFormatting.DARK_GRAY));
			}
		});

		// Geöffnete Kisten in der Warzone zählen
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> ChestCounter.onUse(level, hit));
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			ChestCounter.onScreen(mc, screen);
			// Anzeigen im Chat/Esc-Menü bearbeiten
			de.blazetracker.screen.HudInScreens.register(mc, screen);
			// Inventarwert-Box, solange das Inventar offen ist
			if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
				ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
					if (InventoryValueBox.INSTANCE.visible()) InventoryValueBox.INSTANCE.draw(g, mc, false);
				});
			}
			// Taste über einem Item: Server-Textur aus/an bzw. Slot sperren/entsperren
			if (screen instanceof InventoryScreen inv && BlazeConfig.get().plannerEnabled) CraftPlanner.register(mc, inv);
			if (screen instanceof AbstractContainerScreen<?> acs && BoosterMenuReader.isBoosterMenu(acs)) {
				ScreenEvents.afterTick(screen).register(s -> BoosterMenuReader.scan(mc, acs));
			}
			if (screen instanceof AbstractContainerScreen<?> acs) {
				InventorySearch.register(mc, acs);
				ItemHighlight.register(mc, acs);
				BookFilter.register(mc, acs);
				CaseLock.register(mc, acs);
				SkillTree.register(mc, acs);
				SkillXp.register(mc, acs);
				AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) acs;
				ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) -> {
					if (s.getFocused() instanceof EditBox) return;
					Slot slot = acc.blazetracker$getHoveredSlot();
					if (textureKey.matches(event) && slot != null && slot.hasItem()) toggleTexture(mc, slot.getItem());
					if (lockKey.matches(event) && slot != null) ItemLock.toggle(mc, ItemLock.indexOf(slot));
					// Item unter der Maus als Item-Highlight-Regel hinzufügen
					if (highlightKey.matches(event) && slot != null && slot.hasItem()) {
						var r = ItemHighlight.ruleFrom(slot.getItem());
						ItemHighlight.add(r);
						if (mc.player != null) mc.player.sendOverlayMessage(Component.literal("Item-Highlight: Regel „" + r.name + "“ hinzugefügt")
								.withStyle(ChatFormatting.LIGHT_PURPLE));
					}
				});
				// Handeln: Wert der Gegenseite, falls die Glasscheibe keinen eigenen Tooltip hat
				if (TradeValue.isTrade(acs)) {
					ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
						Slot hov = acc.blazetracker$getHoveredSlot();
						if (TradeValue.isValueSlot(hov) && (hov.getItem().isEmpty() || TradeValue.tooltipHidden(hov.getItem()))) {
							g.setComponentTooltipForNextFrame(mc.font, TradeValue.lines(acs), mouseX, mouseY);
						}
					});
				}
			}
			// Gem-Regen und Buch-Animation über jedem Menü – als Letztes registriert, damit sie über allen anderen Anzeigen liegen
			ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
				if (mc.gui.screen() != s) return;
				de.blazetracker.gem.GemGoal.drawTop(g, mc);
				de.blazetracker.anim.BookAnimation.draw(g, mc);
			});
		});


		// Regenbogen-Rahmen + Preise in der Welt
		LevelRenderEvents.COLLECT_SUBMITS.register(BlockHighlighter::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(Waypoints::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(WaypointRoute::render);
		LevelRenderEvents.COLLECT_SUBMITS.register(MobModels::render);
		// Abgebaute Blöcke für „Reparierte Blöcke“
		net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents.AFTER.register(
				(level, player, pos, state) -> {
					DurabilityHud.onBlockBroken(Minecraft.getInstance());
					BlockHighlighter.onBlockBroken(Minecraft.getInstance(), state);
				});

		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
				(g, delta) -> {
					Minecraft mc = Minecraft.getInstance();
					if (mc.player == null) return;
					if (mc.gui.screen() instanceof HudEditScreen) return; // dort wird eine Vorschau gezeichnet
					for (HudBox box : HUD_BOXES) {
						if (box.visible()) box.draw(g, mc, false);
					}
				});
		// Buch-Animation als oberstes HUD-Element; bei offenem Menü zeichnet sie der Screen-Haken
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "book_animation"), (g, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.gui.screen() != null) return;
			de.blazetracker.gem.GemGoal.drawTop(g, mc);    // 3.5: Gem-Regen über dem HUD
			de.blazetracker.anim.BookAnimation.draw(g, mc);
		});
	}

	private static void toggleTexture(Minecraft mc, ItemStack stack) {
		if (mc.player == null || stack.isEmpty()) return;
		String name = stack.getHoverName().getString();
		Component msg = switch (TextureOverrides.toggle(stack)) {
			case DISABLED -> Component.literal("Server-Textur aus: " + name).withStyle(ChatFormatting.YELLOW);
			case ENABLED -> Component.literal("Server-Textur wieder an: " + name).withStyle(ChatFormatting.GREEN);
			case NOT_CUSTOM -> Component.literal(name + " hat keine eigene Server-Textur").withStyle(ChatFormatting.GRAY);
		};
		mc.player.sendOverlayMessage(msg);
	}

	private static KeyMapping key(String name, int key, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.blazetracker." + name, InputConstants.Type.KEYBOARD, key, category));
	}
}
