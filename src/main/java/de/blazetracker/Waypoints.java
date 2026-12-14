package de.blazetracker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Waypoints für Kisten-Spots: per Taste den angeschauten Block markieren (nochmal drücken = entfernen).
 * Gespeichert pro Server + Dimension in der Config, bleiben also nach Verlassen/Neustart erhalten.
 */
public final class Waypoints {
	private Waypoints() {}

	/** Server + Dimension, damit Waypoints verschiedener Server/Welten getrennt bleiben. */
	public static String worldKey() {
		Minecraft mc = Minecraft.getInstance();
		String server = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "einzelspieler";
		String dim = mc.level != null ? mc.level.dimension().identifier().toString() : "?";
		return normalizeServer(server) + "|" + dim;
	}

	private static String lastServerIp;
	private static String lastServerKey = "einzelspieler";

	/** Nur der Server-Teil von {@link #worldKey()} (z. B. „randymc.de“), zwischengespeichert (z. B. für „Nur auf RandyMC“). */
	public static String serverKey() {
		Minecraft mc = Minecraft.getInstance();
		String ip = mc.getCurrentServer() != null && mc.getCurrentServer().ip != null ? mc.getCurrentServer().ip : "einzelspieler";
		if (!ip.equals(lastServerIp)) {
			lastServerKey = normalizeServer(ip);
			lastServerIp = ip;
		}
		return lastServerKey;
	}

	/** „Play.RandyMC.de:25565“ → „randymc.de“, damit Waypoints bei jeder Schreibweise der Adresse gleich bleiben. */
	public static String normalizeServer(String s) {
		s = s.trim().toLowerCase(Locale.ROOT);
		int c = s.lastIndexOf(':');
		if (c > 0 && s.indexOf(':') == c) s = s.substring(0, c);       // Port weg (aber keine IPv6-Adressen zerlegen)
		if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
		for (String pre : new String[]{"play.", "mc.", "www.", "join."}) {
			if (s.startsWith(pre) && s.indexOf('.', pre.length()) > 0) { s = s.substring(pre.length()); break; }
		}
		return s;
	}

	/** Gespeicherten Schlüssel „server|dimension“ vereinheitlichen. */
	public static String normalizeKey(String key) {
		int i = key.indexOf('|');
		return i < 0 ? key : normalizeServer(key.substring(0, i)) + key.substring(i);
	}

	public static List<BlazeConfig.Waypoint> current() {
		return current0(BlazeConfig.get(), worldKey());
	}

	/** Waypoints einer bestimmten Welt („server|dimension“). */
	public static List<BlazeConfig.Waypoint> current0(BlazeConfig cfg, String w) {
		List<BlazeConfig.Waypoint> l = new ArrayList<>();
		for (BlazeConfig.Waypoint p : cfg.waypoints) if (w.equals(p.world)) l.add(p);
		return l;
	}

	public static int nextNumber() {
		int n = 1;
		for (BlazeConfig.Waypoint p : current()) {
			String s = p.name.replaceAll("\\D+", "");
			try { n = Math.max(n, Integer.parseInt(s) + 1); } catch (NumberFormatException ignored) { }
		}
		return n;
	}

	/** Taste: angeschauten Block (bis 64 Blöcke) markieren bzw. Markierung entfernen. */
	public static void toggleLookedAt(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		HitResult hit = mc.player.pick(64, 0, false);
		BlockPos pos = hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK
				? bh.getBlockPos() : mc.player.blockPosition();
		BlazeConfig cfg = BlazeConfig.get();
		String w = worldKey();
		for (BlazeConfig.Waypoint p : new ArrayList<>(cfg.waypoints)) {
			if (w.equals(p.world) && Math.abs(p.x - pos.getX()) <= 1 && Math.abs(p.y - pos.getY()) <= 1 && Math.abs(p.z - pos.getZ()) <= 1) {
				// Schleichen + Taste: bearbeiten statt löschen
				if (mc.player.isShiftKeyDown()) {
					mc.gui.setScreen(new de.blazetracker.screen.WaypointEditScreen(null, p));
					return;
				}
				cfg.waypoints.remove(p);
				cfg.save();
				mc.player.sendOverlayMessage(Component.literal("Waypoint entfernt: " + p.name).withStyle(ChatFormatting.RED));
				return;
			}
		}
		BlazeConfig.Waypoint p = new BlazeConfig.Waypoint();
		p.name = "Kiste " + nextNumber();
		p.color = cfg.waypointDefaultColor;
		p.world = w;
		p.x = pos.getX(); p.y = pos.getY(); p.z = pos.getZ();
		cfg.waypoints.add(p);
		cfg.save();
		mc.player.sendOverlayMessage(Component.literal("Waypoint gesetzt: " + p.name + " (" + p.x + " " + p.y + " " + p.z + ")")
				.withStyle(ChatFormatting.GOLD));
	}

	// ------------------------------------------------------------------ Kiste gespawnt?

	/** Waypoints, an denen gerade eine Kiste oder Enderkiste steht. */
	private static final java.util.Set<BlazeConfig.Waypoint> FILLED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
	/** Waypoints, die schon einmal geladen und leer gesehen wurden (nur dann gibt es eine Meldung). */
	private static final java.util.Set<BlazeConfig.Waypoint> SEEN_EMPTY = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
	private static int tickCount;

	public static boolean hasChest(BlazeConfig.Waypoint p) {
		return FILLED.contains(p);
	}

	/** Kiste/Enderkiste am Waypoint (auch direkt daneben oder darüber, falls der Boden markiert wurde)? -1 = Chunk nicht geladen. */
	private static int chestAt(net.minecraft.client.multiplayer.ClientLevel level, BlazeConfig.Waypoint p) {
		BlockPos c = new BlockPos(p.x, p.y, p.z);
		if (!level.hasChunkAt(c)) return -1;
		for (int dy = 0; dy <= 1; dy++)
			for (int dx = -1; dx <= 1; dx++)
				for (int dz = -1; dz <= 1; dz++) {
					var b = level.getBlockState(c.offset(dx, dy, dz)).getBlock();
					if (b instanceof net.minecraft.world.level.block.ChestBlock || b instanceof net.minecraft.world.level.block.EnderChestBlock) return 1;
				}
		return 0;
	}

	private static volatile List<BlazeConfig.Waypoint> VISIBLE = List.of();

	// ------------------------------------------------------------------ Besuchte Spots kurz ausblenden

	/** „Besuchte Spots ausblenden“: Zustand je Waypoint (Restzeit, bei diesem Besuch schon ausgeblendet). */
	private static final WaypointHide<BlazeConfig.Waypoint> HIDE = new WaypointHide<>();

	/** Gerade ausgeblendet (überall: Strahl, Name, Route, Liste)? */
	public static boolean hiddenNow(BlazeConfig.Waypoint p) {
		return hiddenSeconds(p) > 0;
	}

	/** Restzeit der Ausblendung in Sekunden (aufgerundet), 0 = sichtbar. */
	public static int hiddenSeconds(BlazeConfig.Waypoint p) {
		if (!BlazeConfig.get().waypointHideEmpty) return 0;
		return HIDE.secondsLeft(p, System.currentTimeMillis());
	}

	/** Einstellungen für {@link WaypointHide}: Radius, Zeit, „Gilt für“ und „Nur in der Warzone“. */
	static WaypointHide.Settings hideSettings(BlazeConfig cfg) {
		boolean area = !cfg.waypointHideOnlyWarzone || Areas.current() == Areas.Area.WARZONE;
		return new WaypointHide.Settings(cfg.waypointHideEmpty, cfg.waypointHideRadius, cfg.waypointHideSeconds,
				!"EMPTY".equals(cfg.waypointHideMode), area);
	}

	/**
	 * Näher als {@code waypointHideRadius} Blöcke an einem Waypoint → für {@code waypointHideSeconds} Sekunden weg
	 * (je nach „Gilt für“ alle Spots oder nur die ohne Kiste, je nach Einstellung nur in der Warzone).
	 * Ist der Spot das Ziel der Route, springen die Pfeile sofort zum nächsten sichtbaren Spot.
	 * Nur Lesen der geladenen Blöcke – nichts wird an den Server geschickt.
	 */
	static void updateHidden(Minecraft mc, BlazeConfig cfg, List<BlazeConfig.Waypoint> cur, long now) {
		HIDE.expire(now);
		WaypointHide.Settings set = hideSettings(cfg);
		for (BlazeConfig.Waypoint p : cur) {
			double d = distance(mc, p);
			int st = d >= 0 && d < set.radius() ? chestAt(mc.level, p) : -1;
			if (HIDE.update(p, d, st, p.visible, set, now) && p == WaypointRoute.target()) WaypointRoute.skip();
		}
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) { FILLED.clear(); SEEN_EMPTY.clear(); HIDE.clear(); VISIBLE = List.of(); return; }
		BlazeConfig cfg = BlazeConfig.get();
		if (tickCount % 5 == 0) {
			long now = System.currentTimeMillis();
			List<BlazeConfig.Waypoint> cur = current();
			if (cfg.waypointHideEmpty) updateHidden(mc, cfg, cur, now);
			else if (!HIDE.isEmpty()) HIDE.clear();
			List<BlazeConfig.Waypoint> l = new ArrayList<>();
			for (BlazeConfig.Waypoint p : cur) {
				if (!p.visible) continue;
				if (cfg.waypointRange > 0 && distance(mc, p) > cfg.waypointRange) continue;
				if (cfg.waypointHideEmpty && HIDE.hidden(p, now)) continue;
				l.add(p);
			}
			VISIBLE = l;
		}
		if (tickCount++ % Perf.interval(10) != 0) return;
		boolean allSpots = !"EMPTY".equals(cfg.waypointHideMode);
		for (BlazeConfig.Waypoint p : current()) {
			int st = chestAt(mc.level, p);
			if (st < 0) continue;
			if (st == 1) {
				// Kiste gespawnt → ausgeblendeten Waypoint sofort wieder zeigen
				if (!FILLED.contains(p)) HIDE.chestAppeared(p, SEEN_EMPTY.contains(p), allSpots);
				if (FILLED.add(p) && SEEN_EMPTY.remove(p) && cfg.waypointsShow && p.visible) {
					mc.player.sendOverlayMessage(Component.literal("✔ Kiste gespawnt: " + p.name + " (" + Math.round(distance(mc, p)) + "m)")
							.withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
				}
			} else {
				FILLED.remove(p);
				SEEN_EMPTY.add(p);
			}
		}
	}

	public static void clearCurrent() {
		String w = worldKey();
		BlazeConfig.get().waypoints.removeIf(p -> w.equals(p.world));
		BlazeConfig.get().save();
	}

	public static double distance(Minecraft mc, BlazeConfig.Waypoint p) {
		if (mc.player == null) return -1;
		return Math.sqrt(mc.player.position().distanceToSqr(p.x + 0.5, p.y + 0.5, p.z + 0.5));
	}

	// ------------------------------------------------------------------ Zeichnen

	public static void render(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		BlazeConfig cfg = BlazeConfig.get();
		if (!cfg.waypointsShow || mc.player == null || !Areas.visible("waypoints", true)) return;
		List<BlazeConfig.Waypoint> list = VISIBLE;      // im Tick berechnet, nicht in jedem Bild
		if (list.isEmpty()) return;
		Vec3 cam = ctx.levelState().cameraRenderState.pos;
		PoseStack ps = ctx.poseStack();
		var sub = ctx.submitNodeCollector();

		if (Perf.glow()) sub.submitCustomGeometry(ps, RenderTypes.linesTranslucent(), (pose, vc) -> {
			for (BlazeConfig.Waypoint p : list) {
				boolean full = hasChest(p);
				int col = full ? 0x55FF55 : p.color & 0xFFFFFF;
				int c = 0x60000000 | col;
				if (cfg.waypointBox) box(pose, vc, p, cam, c, 7f);
				// Kiste da: dicker, pulsierender grüner Strahl
				int a = full ? (int) (0x70 + 0x50 * Math.sin(System.currentTimeMillis() / 180.0)) : 0x50;
				if (cfg.waypointBeam) line(pose, vc, new Vec3(p.x + 0.5, p.y + 1, p.z + 0.5), new Vec3(p.x + 0.5, p.y + 80, p.z + 0.5), cam, (a << 24) | col, full ? 14f : 6f);
			}
		});
		sub.submitCustomGeometry(ps, RenderTypes.lines(), (pose, vc) -> {
			for (BlazeConfig.Waypoint p : list) {
				int col = hasChest(p) ? 0x55FF55 : p.color & 0xFFFFFF;
				if (cfg.waypointBox) box(pose, vc, p, cam, 0xFF000000 | col, 2.5f);
				if (cfg.waypointBeam) line(pose, vc, new Vec3(p.x + 0.5, p.y + 1, p.z + 0.5), new Vec3(p.x + 0.5, p.y + 80, p.z + 0.5), cam, 0xFF000000 | col, hasChest(p) ? 4f : 2f);
			}
		});

		// Name + Entfernung, immer zur Kamera gedreht und durch Wände sichtbar
		Font font = mc.font;
		var orient = ctx.levelState().cameraRenderState.orientation;
		if (!cfg.waypointLabel) return;
		for (BlazeConfig.Waypoint p : list) {
			if (!p.showLabel) continue;
			Vec3 at = new Vec3(p.x + 0.5, p.y + 1.6, p.z + 0.5);
			Vec3 d = at.subtract(cam);
			double dist = d.length();
			double shown = Math.min(dist, 48);                  // weit entfernte Labels näher heranholen
			Vec3 lp = dist < 1e-3 ? d : d.scale(shown / dist);
			float s = (float) (0.025 * Math.max(1, shown / 6) * cfg.waypointTextScale / 100.0);
			boolean next = cfg.waypointRoute && p == WaypointRoute.target();
			boolean full = hasChest(p);
			FormattedCharSequence txt = Component.literal((next ? "▶ " : "") + (full ? "✔ " : "") + p.name
					+ (cfg.waypointShowDistance ? "  " + Math.round(dist) + "m" : "")).getVisualOrderText();
			int textCol = next || full ? 0xFF55FF55 : 0xFF000000 | (cfg.waypointTextColor >= 0 ? cfg.waypointTextColor : p.color);
			int w = font.width(txt);
			ps.pushPose();
			ps.translate(lp.x, lp.y, lp.z);
			ps.mulPose(new Matrix4f().rotation(orient));
			ps.scale(s, -s, s);
			sub.submitText(ps, -w / 2f, 0, txt, false, Font.DisplayMode.SEE_THROUGH,
					LightCoordsUtil.FULL_BRIGHT, textCol, cfg.waypointLabelBg ? 0x90000000 : 0, 0);
			ps.popPose();
		}
	}

	private static void line(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, Vec3 cam, int color, float width) {
		float ax = (float) (a.x - cam.x), ay = (float) (a.y - cam.y), az = (float) (a.z - cam.z);
		float bx = (float) (b.x - cam.x), by = (float) (b.y - cam.y), bz = (float) (b.z - cam.z);
		float nx = bx - ax, ny = by - ay, nz = bz - az;
		float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (len < 1e-4) return;
		nx /= len; ny /= len; nz /= len;
		vc.addVertex(pose, ax, ay, az).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(width);
		vc.addVertex(pose, bx, by, bz).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(width);
	}

	private static void box(PoseStack.Pose pose, VertexConsumer vc, BlazeConfig.Waypoint p, Vec3 cam, int color, float width) {
		double x0 = p.x - 0.02, y0 = p.y - 0.02, z0 = p.z - 0.02, x1 = p.x + 1.02, y1 = p.y + 1.02, z1 = p.z + 1.02;
		Vec3[] c = {new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y1, z0), new Vec3(x0, y1, z0),
				new Vec3(x0, y0, z1), new Vec3(x1, y0, z1), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1)};
		int[][] e = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
		for (int[] ed : e) line(pose, vc, c[ed[0]], c[ed[1]], cam, color, width);
	}
}
