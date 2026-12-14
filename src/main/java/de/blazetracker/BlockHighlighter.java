package de.blazetracker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Hebt eingestellte Blöcke mit Regenbogen-Rahmen hervor und schreibt den Preis auf jede freie Seite. */
public final class BlockHighlighter {
	private record Found(BlockPos pos, int price, int faces) {}

	private static final int MAX_BLOCKS = 256;
	private static final Direction[] DIRS = Direction.values();
	private static Map<Block, BlazeConfig.BlockPrice> lookup = new HashMap<>();
	private static boolean dirty = true;
	private static List<Found> found = List.of();
	private static int tick;

	private BlockHighlighter() {}

	/** Nach Änderungen an der Liste aufrufen. */
	public static void markDirty() {
		dirty = true;
		tick = 0;
	}

	/** Abgebauter Block: hat er in der Liste den Ton-Haken, den gewählten Ton abspielen (stoppt den vorigen, kein Überlappen). */
	public static void onBlockBroken(Minecraft mc, BlockState state) {
		BlazeConfig cfg = BlazeConfig.get();
		for (BlazeConfig.BlockPrice bp : cfg.blockPrices) {
			if (!bp.sound) continue;
			if (resolve(bp.block) == state.getBlock()) {
				ItemHighlight.startSound(mc, cfg.blockBreakSound == null ? "builtin:legendary" : cfg.blockBreakSound);
				return;
			}
		}
	}

	public static Block resolve(String id) {
		Identifier i = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
		if (i == null || !BuiltInRegistries.BLOCK.containsKey(i)) return null;
		return BuiltInRegistries.BLOCK.getValue(i);
	}

	public static void tick(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		if (!cfg.blockHighlight || !Areas.visible("blocks", true) || mc.level == null || mc.player == null) { found = List.of(); return; }
		if (dirty) {
			Map<Block, BlazeConfig.BlockPrice> m = new HashMap<>();
			for (BlazeConfig.BlockPrice bp : cfg.blockPrices) {
				Block b = bp.highlight ? resolve(bp.block) : null;
				if (b != null) m.put(b, bp);
			}
			lookup = m;
			dirty = false;
		}
		if (tick++ % Perf.interval(10) != 0) return;        // 2× pro Sekunde neu suchen (Leistungsmodus: 1×)
		if (lookup.isEmpty()) { found = List.of(); return; }

		Level level = mc.level;
		BlockPos c = mc.player.blockPosition();
		int r = cfg.highlightRange;
		List<Found> out = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
			BlazeConfig.BlockPrice bp = lookup.get(level.getBlockState(p).getBlock());
			if (bp == null) continue;
			int faces = 0;
			for (Direction d : DIRS) {
				BlockState n = level.getBlockState(p.relative(d));
				if (!n.isSolidRender()) faces |= 1 << d.ordinal();
			}
			if (faces == 0) continue;            // komplett verdeckt
			out.add(new Found(p.immutable(), bp.price, faces));
		}
		if (out.size() > MAX_BLOCKS) {
			Vec3 pp = mc.player.position();
			out.sort(Comparator.comparingDouble(f -> f.pos().distToCenterSqr(pp)));
			out = new ArrayList<>(out.subList(0, MAX_BLOCKS));
		}
		found = out;
	}

	public static int count() {
		return found.size();
	}

	// ------------------------------------------------------------------ Zeichnen

	public static void render(LevelRenderContext ctx) {
		List<Found> list = found;
		if (list.isEmpty() || !BlazeConfig.get().blockHighlight) return;
		Vec3 cam = ctx.levelState().cameraRenderState.pos;
		PoseStack ps = ctx.poseStack();
		SubmitNodeCollector sub = ctx.submitNodeCollector();
		float time = (System.currentTimeMillis() % 1_000_000L) / 1000f;

		// Regenbogen-Rahmen: breiter, durchscheinender „Glow“ + kräftige innere Linie
		ps.pushPose();
		if (Perf.glow()) sub.submitCustomGeometry(ps, RenderTypes.linesTranslucent(), (pose, vc) -> {
			for (Found f : list) cube(pose, vc, f.pos(), cam, time, 7.0f, 0x70);
		});
		sub.submitCustomGeometry(ps, RenderTypes.lines(), (pose, vc) -> {
			for (Found f : list) cube(pose, vc, f.pos(), cam, time, 2.5f, 0xFF);
		});
		ps.popPose();

		// Preis auf jede freie Seite (Farbe/Größe einstellbar)
		if (!BlazeConfig.get().blockPriceShow) return;
		int priceCol = 0xFF000000 | BlazeConfig.get().blockPriceColor;
		int shadowCol = 0xFF000000 | (((priceCol >> 16 & 255) / 5) << 16) | (((priceCol >> 8 & 255) / 5) << 8) | ((priceCol & 255) / 5);
		float priceScale = BlazeConfig.get().blockPriceScale / 100f;
		Font font = Minecraft.getInstance().font;
		for (Found f : list) {
			FormattedCharSequence txt = Component.literal("$" + Fmt.num(f.price()))
					.withStyle(Style.EMPTY.withBold(true)).getVisualOrderText();
			int w = font.width(txt);
			float s = Math.min(0.045f, 0.78f / Math.max(1, w)) * priceScale;
			for (Direction d : DIRS) {
				if ((f.faces() & (1 << d.ordinal())) == 0) continue;
				ps.pushPose();
				ps.translate(f.pos().getX() + 0.5 - cam.x, f.pos().getY() + 0.5 - cam.y, f.pos().getZ() + 0.5 - cam.z);
				switch (d) {
					case NORTH -> ps.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(180)));
					case EAST -> ps.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(90)));
					case WEST -> ps.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(-90)));
					case UP -> ps.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(-90)));
					case DOWN -> ps.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(90)));
					default -> { }
				}
				ps.translate(0, 0, 0.503);
				ps.scale(s, -s, s);
				sub.submitText(ps, -w / 2f, -4f, txt, false, Font.DisplayMode.POLYGON_OFFSET,
						LightCoordsUtil.FULL_BRIGHT, priceCol, 0, shadowCol);
				ps.popPose();
			}
		}
	}

	private static int rainbow(float hue, int alpha) {
		return (alpha << 24) | (Color.HSBtoRGB(hue - (float) Math.floor(hue), 0.85f, 1f) & 0xFFFFFF);
	}

	private static void cube(PoseStack.Pose pose, VertexConsumer vc, BlockPos p, Vec3 cam, float time, float width, int alpha) {
		float e = 0.004f;
		float x0 = (float) (p.getX() - cam.x) - e, y0 = (float) (p.getY() - cam.y) - e, z0 = (float) (p.getZ() - cam.z) - e;
		float x1 = x0 + 1 + 2 * e, y1 = y0 + 1 + 2 * e, z1 = z0 + 1 + 2 * e;
		float base = time * 0.35f + (p.getX() + p.getY() + p.getZ()) * 0.07f;
		// Farbe je Ecke (Verlauf entlang der Kanten)
		float[][] corner = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
		int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
		int[] col = new int[8];
		for (int i = 0; i < 8; i++) col[i] = rainbow(base + i * 0.125f, alpha);
		for (int[] ed : edges) {
			float[] a = corner[ed[0]], b = corner[ed[1]];
			float nx = b[0] - a[0], ny = b[1] - a[1], nz = b[2] - a[2];
			float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
			nx /= len; ny /= len; nz /= len;
			vc.addVertex(pose, a[0], a[1], a[2]).setColor(col[ed[0]]).setNormal(pose, nx, ny, nz).setLineWidth(width);
			vc.addVertex(pose, b[0], b[1], b[2]).setColor(col[ed[1]]).setNormal(pose, nx, ny, nz).setLineWidth(width);
		}
	}
}
