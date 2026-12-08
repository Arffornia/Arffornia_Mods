package fr.thegostsniperfr.arffornia.client.mixin;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells {@link GuiLint} which character and font the next glyph quad belongs to. */
@Mixin(targets = "net.minecraft.client.gui.Font$StringRenderOutput")
abstract class FontGlyphLintMixin {
    @Inject(method = "accept", at = @At("HEAD"))
    private void arffornia$lintChar(int position, Style style, int codePoint, CallbackInfoReturnable<Boolean> cir) {
        if (GuiLint.on()) {
            GuiLint.nextGlyph(codePoint, style.getFont());
        }
    }
}
