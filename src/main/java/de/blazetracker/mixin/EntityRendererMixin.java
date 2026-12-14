package de.blazetracker.mixin;

import de.blazetracker.BlazeConfig;
import de.blazetracker.Enemies;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Namensschilder über Gegnern/Teammates: Name in Teamfarbe + „ | Team“. */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	@Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
	private void blazetracker$teamNameTag(Entity entity, CallbackInfoReturnable<Component> cir) {
		if (!(entity instanceof Player p) || !BlazeConfig.get().nametagMark || p == Minecraft.getInstance().player) return;
		Component orig = cir.getReturnValue();
		if (orig == null) return;
		String n = p.getGameProfile().name();
		BlazeConfig.EnemyTeam t = Enemies.teamOf(n);
		if (t == null && Enemies.inMyTeam(n)) t = Enemies.myTeam();
		if (t == null) return;
		BlazeConfig.EnemyTeam team = t;
		cir.setReturnValue(Component.empty().append(Enemies.recolor(orig, n, team.color))
				.append(Component.literal(" | ").withStyle(st -> st.withColor(0xAAAAAA)))
				.append(Component.literal(team.name).withStyle(st -> st.withColor(team.color).withBold(true))));
	}
}
