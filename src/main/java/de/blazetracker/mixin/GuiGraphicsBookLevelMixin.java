package de.blazetracker.mixin;

import de.blazetracker.books.BookLevelOverlay;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Buch-Stufe als römische Zahl, gezeichnet direkt nach Haltbarkeit, Abklingzeit und Stapelanzahl. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsBookLevelMixin {
    @Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("TAIL"))
    private void blazetracker$bookLevel(Font font, ItemStack stack, int x, int y, String countText, CallbackInfo ci) {
        BookLevelOverlay.draw((GuiGraphicsExtractor) (Object) this, font, stack, x, y, countText);
    }
}
