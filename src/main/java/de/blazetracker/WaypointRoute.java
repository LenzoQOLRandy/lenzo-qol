package de.blazetracker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Route durch alle sichtbaren Waypoints der aktuellen Welt.
 *
 * Reihenfolge: ab dem Waypoint mit der kleinsten Nummer (z. B. „Kiste 1“) immer zum nächstgelegenen,
 * danach mit 2-opt geglättet (keine Kreuzungen, kürzeste Runde). Die Runde ist geschlossen:
 * nach der letzten Kiste geht es wieder zur ersten.
 *
 * Ziel: anfangs die nächstgelegene Kiste; steht man an ihr (≤ 3 Blöcke), ist die folgende Kiste dran.
 * Grüne, laufende Pfeile am Boden zeigen vom Spieler zum Ziel.
 */
public final class WaypointRoute {
	private static List<BlazeConfig.Waypoint> route = List.of();
	private static String signature = "";
	private static int target = -1;
	private static Vec3 lastPos;

	private WaypointRoute() {}

	public static List<BlazeConfig.Waypoint> route() {
		return route;
	}

	public static BlazeConfig.Waypoint target() {
		return target >= 0 && target < route.size() ? route.get(target) : null;
	}

	/** Von der nächstgelegenen Kiste neu beginnen. */
	public static void restart() {
		target = -1;
	}

	/** Zur übernächsten Kiste springen. */
	public static void skip() {
		if (!route.isEmpty() && target >= 0) target = nextShown(target);
	}

	/** Folgende Kiste der Runde; gerade als leer ausgeblendete Spots werden übersprungen (sind alle leer: einfach die nächste). */
	private static int nextShown(int from) {
		int n = route.size();
		for (int k = 1; k <= n; k++) {
			int i = (from + k) % n;
			if (!Waypoints.hiddenNow(route.get(i))) return i;
		}
		return (from + 1) % n;
	}

	// ------------------------------------------------------------------ Reihenfolge

	private static int number(BlazeConfig.Waypoint p) {
		String s = p.name.replaceAll("\\D+", "");
		try { return s.isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(s); } catch (NumberFormatException e) { return Integer.MAX_VALUE; }
	}

	private static double d(BlazeConfig.Waypoint a, BlazeConfig.Waypoint b) {
		double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
		return Math.sqrt(dx * dx + dy * dy * 4 + dz * dz);   // Höhenunterschied zählt etwas mehr (Klettern)
	}

	static List<BlazeConfig.Waypoint> order(List<BlazeConfig.Waypoint> pts) {
		List<BlazeConfig.Waypoint> left = new ArrayList<>(pts);
		List<BlazeConfig.Waypoint> out = new ArrayList<>();
		if (left.isEmpty()) return out;
		BlazeConfig.Waypoint cur = left.get(0);
		for (BlazeConfig.Waypoint p : left) if (number(p) < number(cur)) cur = p;
		left.remove(cur);
		out.add(cur);
		while (!left.isEmpty()) {
			BlazeConfig.Waypoint best = left.get(0);
			for (BlazeConfig.Waypoint p : left) if (d(cur, p) < d(cur, best)) best = p;
			left.remove(best);
			out.add(best);
			cur = best;
		}
		// 2-opt für eine geschlossene Runde
		int n = out.size();
		if (n >= 4) {
			boolean improved = true;
			int guard = 0;
			while (improved && guard++ < 200) {
				improved = false;
				for (int i = 0; i < n - 1; i++) {
					for (int k = i + 2; k < n; k++) {
						if (i == 0 && k == n - 1) continue;
						var a = out.get(i); var b = out.get(i + 1); var c = out.get(k); var e = out.get((k + 1) % n);
						if (d(a, c) + d(b, e) < d(a, b) + d(c, e) - 1e-6) {
							java.util.Collections.reverse(out.subList(i + 1, k + 1));
							improved = true;
						}
					}
				}
			}
		}
		return out;
	}

	/** Eigene Reihenfolge auf vorhandene, sichtbare Waypoints abbilden (gelöschte fallen raus). */
	static List<BlazeConfig.Waypoint> fromCustom(List<BlazeConfig.Waypoint> pts, List<int[]> custom) {
		List<BlazeConfig.Waypoint> out = new ArrayList<>();
		for (int[] c : custom) {
			for (BlazeConfig.Waypoint p : pts) {
				if (p.x == c[0] && p.y == c[1] && p.z == c[2] && !out.contains(p)) { out.add(p); break; }
			}
		}
		return out;
	}

	/** Automatische Reihenfolge der aktuellen Welt (für die Karte). */
	public static List<BlazeConfig.Waypoint> autoOrder() {
		List<BlazeConfig.Waypoint> pts = new ArrayList<>();
		for (BlazeConfig.Waypoint p : Waypoints.current()) if (p.visible) pts.add(p);
		return order(pts);
	}

	public static boolean hasCustom() {
		List<int[]> c = BlazeConfig.get().routeOrder.get(Waypoints.worldKey());
		return c != null && c.size() >= 2;
	}

	// ------------------------------------------------------------------ Ziel

	public static void tick(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		if (mc.player == null || !cfg.waypointRoute) { target = -1; return; }
		List<BlazeConfig.Waypoint> pts = new ArrayList<>();
		StringBuilder sig = new StringBuilder();
		for (BlazeConfig.Waypoint p : Waypoints.current()) {
			if (!p.visible) continue;
			pts.add(p);
			sig.append(p.x).append(',').append(p.y).append(',').append(p.z).append(';').append(p.name).append('|');
		}
		List<int[]> custom = cfg.routeOrder.get(Waypoints.worldKey());
		if (custom != null) for (int[] c : custom) sig.append('#').append(c[0]).append(',').append(c[1]).append(',').append(c[2]);
		if (!sig.toString().equals(signature)) {
			BlazeConfig.Waypoint old = target();
			signature = sig.toString();
			route = custom != null && custom.size() >= 2 ? fromCustom(pts, custom) : order(pts);
			if (route.size() < 2) route = order(pts);
			target = old == null ? -1 : route.indexOf(old);
		}
		if (route.size() < 2) { target = route.isEmpty() ? -1 : 0; return; }

		Vec3 p = mc.player.position();
		boolean teleported = lastPos != null && lastPos.distanceToSqr(p) > 30 * 30;
		lastPos = p;
		if (target < 0 || teleported) {
			int best = -1;
			for (int i = 0; i < route.size(); i++) {
				if (Waypoints.hiddenNow(route.get(i))) continue;          // leerer Spot, gerade ausgeblendet
				if (best < 0 || dist2(p, route.get(i)) < dist2(p, route.get(best))) best = i;
			}
			if (best < 0) best = 0;
			// steht man schon an der nächsten Kiste, ist die folgende dran
			target = dist2(p, route.get(best)) <= 3 * 3 ? nextShown(best) : best;
			return;
		}
		if (dist2(p, route.get(target)) <= 3 * 3) target = nextShown(target);
	}

	private static double dist2(Vec3 p, BlazeConfig.Waypoint q) {
		double dx = p.x - (q.x + 0.5), dy = p.y - q.y, dz = p.z - (q.z + 0.5);
		return dx * dx + dy * dy * 0.25 + dz * dz;
	}

	// ------------------------------------------------------------------ Zeichnen

	/** Boden unter einer Stelle finden (von etwas oberhalb nach unten). */
	private static double groundY(ClientLevel level, double x, double yGuess, double z) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		int start = (int) Math.floor(yGuess) + 3;
		for (int y = start; y > start - 10; y--) {
			BlockPos below = new BlockPos(bx, y - 1, bz);
			BlockPos at = new BlockPos(bx, y, bz);
			if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) && !level.getBlockState(at).isSolid()) return y + 0.06;
		}
		return yGuess + 0.06;
	}

	private static final double SAMPLE = 0.4;
	/** {fromX, fromZ, dirX, dirZ, länge, bodenY je 0,4 Blöcke …} – alle 5 Ticks neu berechnet. */
	private static volatile double[] PATH;
	private static int pathTick;

	/** Nach {@link #tick} aufrufen: Pfeil-Pfad alle 5 Ticks neu berechnen. */
	public static void tickPath(Minecraft mc) {
		if (!BlazeConfig.get().waypointRoute) { PATH = null; return; }
		if (pathTick++ % Perf.interval(5) == 0) updatePath(mc);
	}

	private static void updatePath(Minecraft mc) {
		BlazeConfig.Waypoint t = target();
		if (t == null || mc.player == null || mc.level == null) { PATH = null; return; }
		Vec3 from = mc.player.position();
		double tx = t.x + 0.5, tz = t.z + 0.5;
		double hx = tx - from.x, hz = tz - from.z, len = Math.sqrt(hx * hx + hz * hz);
		if (len <= 1.5) { PATH = null; return; }
		double dx = hx / len, dz = hz / len;
		int n = (int) (Math.min(len, 48) / SAMPLE) + 2;
		double[] p = new double[5 + n];
		p[0] = from.x; p[1] = from.z; p[2] = dx; p[3] = dz; p[4] = len;
		double lastY = Double.NaN;
		for (int k = 0; k < n; k++) {
			double s = k * SAMPLE;
			// nur alle ~1,6 Blöcke wirklich den Boden suchen, dazwischen übernehmen
			if (k % 4 == 0 || Double.isNaN(lastY)) lastY = groundY(mc.level, from.x + dx * s, from.y + (t.y - from.y) * (s / len), from.z + dz * s);
			p[5 + k] = lastY;
		}
		PATH = p;
	}

	public static void render(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		BlazeConfig cfg = BlazeConfig.get();
		BlazeConfig.Waypoint t = target();
		if (!cfg.waypointRoute || !cfg.waypointsShow || mc.player == null || mc.level == null || t == null) return;
		if (!Areas.visible("waypoints", true)) return;
		Vec3 cam = ctx.levelState().cameraRenderState.pos;
		PoseStack ps = ctx.poseStack();
		float time = (System.currentTimeMillis() % 100_000L) / 1000f;

		// Pfeile vom Spieler zur nächsten Kiste (max. 48 Blöcke). Die Bodenhöhe kommt aus dem Tick (PATH),
		// hier wird nur noch die Lauf-Animation verschoben – keine Block-Abfragen pro Bild.
		List<double[]> arrows = new ArrayList<>();         // x, y, z, dirX, dirZ, alpha
		double[] path = Waypoints.hiddenNow(t) ? null : PATH;     // Ziel gerade ausgeblendet (alle Spots weg): keine Pfeile
		if (path != null) {
			double fx = path[0], fz = path[1], dx = path[2], dz = path[3], len = path[4];
			double step = 1.6, phase = (time * 2.2) % step;     // Pfeile „laufen“ Richtung Kiste
			for (double s = 1.2 + phase; s < Math.min(len - 0.8, 48); s += step) {
				int k = (int) (s / SAMPLE);
				if (5 + k >= path.length) break;
				double ax = fx + dx * s, az = fz + dz * s;
				double fade = Math.min(1, (Math.min(len, 48) - s) / 4);
				arrows.add(new double[]{ax, path[5 + k], az, dx, dz, Math.max(0.25, fade)});
			}
		}

		// ganze Runde als dünne Linie zwischen den Kisten (gerade ausgeblendete Spots fallen heraus)
		List<Vec3[]> legs = new ArrayList<>();
		if (cfg.waypointRouteAll && route.size() >= 2) {
			List<BlazeConfig.Waypoint> shown = new ArrayList<>(route.size());
			for (BlazeConfig.Waypoint p : route) if (!Waypoints.hiddenNow(p)) shown.add(p);
			for (int i = 0; i < shown.size() && shown.size() >= 2; i++) {
				var a = shown.get(i); var b = shown.get((i + 1) % shown.size());
				if (shown.size() == 2 && i == 1) break;
				legs.add(new Vec3[]{new Vec3(a.x + 0.5, a.y + 0.1, a.z + 0.5), new Vec3(b.x + 0.5, b.y + 0.1, b.z + 0.5)});
			}
		}

		if (Perf.glow()) ctx.submitNodeCollector().submitCustomGeometry(ps, RenderTypes.linesTranslucent(), (pose, vc) -> {
			for (Vec3[] l : legs) line(pose, vc, l[0], l[1], cam, 0x5055FF55, 3f);
			for (double[] a : arrows) chevron(pose, vc, a, cam, ((int) (0x60 * a[5]) << 24) | 0x55FF55, 9f);
		});
		ctx.submitNodeCollector().submitCustomGeometry(ps, RenderTypes.lines(), (pose, vc) -> {
			for (double[] a : arrows) chevron(pose, vc, a, cam, 0xFF000000 | 0x3CFF3C, 3.5f);
		});
	}

	/** Flacher Pfeil „>“ am Boden in Laufrichtung. */
	private static void chevron(PoseStack.Pose pose, VertexConsumer vc, double[] a, Vec3 cam, int color, float width) {
		double x = a[0], y = a[1], z = a[2], dx = a[3], dz = a[4];
		double px = -dz, pz = dx;                          // senkrecht zur Richtung
		Vec3 tip = new Vec3(x + dx * 0.35, y, z + dz * 0.35);
		Vec3 l = new Vec3(x - dx * 0.3 + px * 0.4, y, z - dz * 0.3 + pz * 0.4);
		Vec3 r = new Vec3(x - dx * 0.3 - px * 0.4, y, z - dz * 0.3 - pz * 0.4);
		line(pose, vc, l, tip, cam, color, width);
		line(pose, vc, r, tip, cam, color, width);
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
}
