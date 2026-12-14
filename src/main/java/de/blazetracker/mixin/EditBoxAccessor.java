package de.blazetracker.mixin;

import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Für das Passwort-Feld: Ende der Markierung lesen (EditBox hat dafür keinen Getter). */
@Mixin(EditBox.class)
public interface EditBoxAccessor {
	@Accessor("highlightPos")
	int blazetracker$getHighlightPos();
}
