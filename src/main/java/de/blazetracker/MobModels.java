package de.blazetracker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * „Vanilla-Mobs“: Custom-Mob-Modelle des Servers ausblenden.
 * Solche Modelle bestehen aus Item-/Block-Displays rund um einen (oft unsichtbaren) echten Mob.
 * Im Vanilla-Modus werden diese Displays nicht gezeichnet, der echte Mob wird wieder sichtbar
 * und seine echte Hitbox wird angezeigt. Text-Displays (Namen, Leben) bleiben.
 */
public final class MobModels {
	private static volatile Set<Entity> hidden = Set.of();
	private static volatile List<LivingEntity> mobs = List.of();
	private static int tick;

	private MobModels() {}

	public static boolean active() {
		return BlazeConfig.get().vanillaMobs;
	}

	/** Echter Mob (kein Spieler, kein Rüstungsständer)? */
	public static boolean isMob(Entity e) {
		return e instanceof LivingEntity && !(e instanceof Player) && !(e instanceof ArmorStand);
	}

	/** Display-Teil eines Mob-Modells, das gerade ausgeblendet ist? (vom Mixin pro Entity gefragt) */
	public static boolean isHidden(Entity e) {
		return active() && !hidden.isEmpty() && hidden.contains(e);
	}

	public static void toggle(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		cfg.vanillaMobs = !cfg.vanillaMobs;
		cfg.save();
		tick = 0;
		if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(cfg.vanillaMobs
				? "Vanilla-Mobs AN – Custom-Modelle ausgeblendet" : "Vanilla-Mobs AUS – Server-Modelle wieder sichtbar")
				.withStyle(cfg.vanillaMobs ? ChatFormatting.GREEN : ChatFormatting.GRAY));
	}

	/** Alle 5 Ticks: welche Displays gehören zu Mob-Modellen (in der Nähe eines Mobs)? */
	public static void tick(Minecraft mc) {
		if (!active() || mc.level == null || mc.player == null) { hidden = Set.of(); mobs = List.of(); return; }
		if (tick++ % Perf.interval(5) != 0) return;
		double r = BlazeConfig.get().vanillaMobsRadius;
		List<LivingEntity> ml = new ArrayList<>();
		List<Display> displays = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (isMob(e)) ml.add((LivingEntity) e);
			else if (e instanceof Display.ItemDisplay || e instanceof Display.BlockDisplay) displays.add((Display) e);
		}
		Set<Entity> h = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Display d : displays) {
			// sitzt auf einem Mob (Passagier-Kette) oder schwebt nah an einem
			Entity v = d.getVehicle();
			boolean hide = false;
			while (v != null && !hide) { if (isMob(v)) hide = true; v = v.getVehicle(); }
			if (!hide) {
				Vec3 p = d.position();
				for (LivingEntity m : ml) {
					AABB bb = m.getBoundingBox().inflate(r, r + 1, r);
					if (bb.contains(p)) { hide = true; break; }
				}
			}
			if (hide) h.add(d);
		}
		hidden = h;
		mobs = ml;
	}

	/** Echte Hitboxen der Mobs zeichnen (wie F3+B, nur Mobs). */
	public static void render(LevelRenderContext ctx) {
		if (!active() || !BlazeConfig.get().vanillaMobsHitbox) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		List<LivingEntity> list = mobs;
		if (list.isEmpty()) return;
		Vec3 cam = ctx.levelState().cameraRenderState.pos;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PoseStack ps = ctx.poseStack();
		ctx.submitNodeCollector().submitCustomGeometry(ps, RenderTypes.lines(), (pose, vc) -> {
			for (LivingEntity m : list) {
				if (m.isRemoved() || m.distanceToSqr(mc.player) > 48 * 48) continue;
				// Hitbox an die geglättete Position schieben, sonst ruckelt sie
				Vec3 off = m.getPosition(pt).subtract(m.position());
				AABB bb = m.getBoundingBox().move(off);
				box(pose, vc, bb, cam, 0xFFFFFFFF, 2f);
				// Augenhöhe (rot) wie bei F3+B
				double ey = m.getPosition(pt).y + m.getEyeHeight();
				box(pose, vc, new AABB(bb.minX, ey - 0.01, bb.minZ, bb.maxX, ey + 0.01, bb.maxZ), cam, 0xFFFF4444, 1.5f);
			}
		});
	}

	private static void line(PoseStack.Pose pose, VertexConsumer vc, double ax0, double ay0, double az0, double bx0, double by0, double bz0,
			Vec3 cam, int color, float width) {
		float ax = (float) (ax0 - cam.x), ay = (float) (ay0 - cam.y), az = (float) (az0 - cam.z);
		float bx = (float) (bx0 - cam.x), by = (float) (by0 - cam.y), bz = (float) (bz0 - cam.z);
		float nx = bx - ax, ny = by - ay, nz = bz - az;
		float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (len < 1e-4) return;
		nx /= len; ny /= len; nz /= len;
		vc.addVertex(pose, ax, ay, az).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(width);
		vc.addVertex(pose, bx, by, bz).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(width);
	}

	private static void box(PoseStack.Pose pose, VertexConsumer vc, AABB b, Vec3 cam, int color, float w) {
		double x0 = b.minX, y0 = b.minY, z0 = b.minZ, x1 = b.maxX, y1 = b.maxY, z1 = b.maxZ;
		line(pose, vc, x0, y0, z0, x1, y0, z0, cam, color, w); line(pose, vc, x1, y0, z0, x1, y0, z1, cam, color, w);
		line(pose, vc, x1, y0, z1, x0, y0, z1, cam, color, w); line(pose, vc, x0, y0, z1, x0, y0, z0, cam, color, w);
		line(pose, vc, x0, y1, z0, x1, y1, z0, cam, color, w); line(pose, vc, x1, y1, z0, x1, y1, z1, cam, color, w);
		line(pose, vc, x1, y1, z1, x0, y1, z1, cam, color, w); line(pose, vc, x0, y1, z1, x0, y1, z0, cam, color, w);
		line(pose, vc, x0, y0, z0, x0, y1, z0, cam, color, w); line(pose, vc, x1, y0, z0, x1, y1, z0, cam, color, w);
		line(pose, vc, x1, y0, z1, x1, y1, z1, cam, color, w); line(pose, vc, x0, y0, z1, x0, y1, z1, cam, color, w);
	}
}
