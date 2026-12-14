package de.blazetracker.mixin;

import de.blazetracker.BlazeConfig;
import de.blazetracker.BoosterTimers;
import de.blazetracker.Enemies;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Hängt die Restzeiten der Booster unten an die Tab-Liste an (unter „Aktuell sind folgende Booster aktiv“). */
@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
	@Shadow
	private Component footer;

	@Unique
	private Component blazetracker$originalFooter;

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void blazetracker$addBoosterTimes(GuiGraphicsExtractor g, int width, Scoreboard sb, Objective obj, CallbackInfo ci) {
		blazetracker$originalFooter = footer;
		BlazeConfig cfg = BlazeConfig.get();
		MutableComponent extra = Component.empty();
		boolean first = true;

		// Gegner online
		if (cfg.tabMarkEnemies && !Enemies.teams().isEmpty()) {
			var on = Enemies.onlineByTeam();
			int total = 0;
			for (var l : on.values()) total += l.size();
			int afkT = 0;
			for (var l : on.values()) for (String p : l) if (Enemies.isAfk(p)) afkT++;
			int fTotal = total, fAfk = afkT;
			extra.append(Component.literal("⚔ " + fTotal + " Gegner online" + (fAfk > 0 ? " (" + fAfk + " AFK)" : ""))
					.withStyle(st -> st.withColor(0xFF5555).withBold(true)));
			for (var en : on.entrySet()) {
				if (en.getValue().isEmpty()) continue;
				var t = en.getKey();
				extra.append(Component.literal("  " + t.name + ": " + en.getValue().size()).withStyle(st -> st.withColor(t.color)));
			}
			first = false;
		}

		// Eigenes Team online
		var mine = Enemies.myTeam();
		if (cfg.tabMarkEnemies && !mine.players.isEmpty()) {
			int on = 0, afk = 0;
			for (String p : mine.players) if (Enemies.isOnline(p)) { on++; if (Enemies.isAfk(p)) afk++; }
			if (!first) extra.append(Component.literal("\n"));
			int fon = on, fafk = afk;
			extra.append(Component.literal("🛡 " + mine.name + ": " + fon + " online" + (fafk > 0 ? " (" + fafk + " AFK)" : ""))
					.withStyle(st -> st.withColor(mine.color)));
			first = false;
		}

		List<BoosterTimers.Type> active = cfg.boosterInTab ? BoosterTimers.active() : List.of();
		List<BoosterTimers.Type> server = cfg.boosterInTab ? BoosterTimers.fromTabFooter(footer == null ? null : footer.getString()) : List.of();
		if (first && active.isEmpty() && server.isEmpty()) return;
		for (BoosterTimers.Type t : BoosterTimers.Type.values()) {
			long ms = BoosterTimers.remainingMs(t);
			boolean known = ms > 0, listed = server.contains(t);
			if (!known && !listed) continue;
			if (!first) extra.append(Component.literal("\n"));
			first = false;
			extra.append(Component.literal(t.label + ": ").withStyle(st -> st.withColor(t.color)));
			if (known) {
				extra.append(Component.literal("noch " + BoosterTimers.mmss(ms) + " min").withStyle(st -> st.withColor(0xFFFFFF)));
				extra.append(Component.literal("  (" + BoosterTimers.by(t) + ")").withStyle(st -> st.withColor(0x777777)));
			} else {
				extra.append(Component.literal("aktiv – Restzeit unbekannt").withStyle(st -> st.withColor(0xAAAAAA)));
			}
		}
		footer = footer == null ? extra : Component.empty().append(footer).append(Component.literal("\n\n")).append(extra);
	}

	/** Gegner-Namen in Teamfarbe. */
	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
	private void blazetracker$markEnemy(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		if (!BlazeConfig.get().tabMarkEnemies) return;
		String n = Enemies.nameOf(info);
		var team = Enemies.teamOf(n);
		if (team == null && Enemies.inMyTeam(n)) team = Enemies.myTeam();
		if (team != null && cir.getReturnValue() != null) cir.setReturnValue(Enemies.recolor(cir.getReturnValue(), n, team.color));
	}

	/** AFK-Spieler ans Ende → sie landen rechts in den letzten Spalten, alle anderen links. */
	@Inject(method = "getPlayerInfos", at = @At("RETURN"), cancellable = true)
	private void blazetracker$afkRight(CallbackInfoReturnable<List<PlayerInfo>> cir) {
		if (!BlazeConfig.get().tabAfkRight) return;
		List<PlayerInfo> in = cir.getReturnValue();
		List<PlayerInfo> active = new java.util.ArrayList<>(in.size()), afk = new java.util.ArrayList<>();
		for (PlayerInfo p : in) (Enemies.isAfk(p) ? afk : active).add(p);
		if (afk.isEmpty()) return;
		active.addAll(afk);
		cir.setReturnValue(active);
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void blazetracker$restoreFooter(GuiGraphicsExtractor g, int width, Scoreboard sb, Objective obj, CallbackInfo ci) {
		footer = blazetracker$originalFooter;
	}
}
