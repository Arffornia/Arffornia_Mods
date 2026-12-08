package fr.thegostsniperfr.arffornia.client.mixin;

import fr.thegostsniperfr.arffornia.client.playthrough.ScreenText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every text draw ends in these two; the playthrough harness reads them to click what a player reads. */
@Mixin(GuiGraphics.class)
abstract class GuiGraphicsTextMixin {
    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At("HEAD"))
    private void arffornia$captureString(Font font, String text, float x, float y, int color, boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if (ScreenText.capturing && text != null) {
            ScreenText.record((GuiGraphics) (Object) this, font, text, x, y);
        }
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I", at = @At("HEAD"))
    private void arffornia$captureSequence(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow,
            CallbackInfoReturnable<Integer> cir) {
        if (ScreenText.capturing) {
            ScreenText.record((GuiGraphics) (Object) this, font, text, x, y);
        }
    }
}
