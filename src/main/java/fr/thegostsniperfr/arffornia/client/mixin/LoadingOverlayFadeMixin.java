package fr.thegostsniperfr.arffornia.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.neoforged.fml.earlydisplay.ColourScheme;
import net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * NeoForge 21.1 fills the bar above its loading picture from the wrong edge: it covers the whole window, so the title
 * screen behind goes through black while the loading window fades. The bar starts where the picture ends.
 * Not required: on another NeoForge the fade only gets darker, which is no reason to stop the game.
 */
@Mixin(NeoForgeLoadingOverlay.class)
abstract class LoadingOverlayFadeMixin {
    @ModifyArg(method = "render", index = 3, require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/neoforged/neoforge/client/loading/NeoForgeLoadingOverlay;addQuad(Lcom/mojang/blaze3d/vertex/VertexConsumer;FFFFLnet/neoforged/fml/earlydisplay/ColourScheme$Colour;F)V"))
    private float arffornia$startAboveThePicture(VertexConsumer buffer, float left, float right, float bottom, float windowHeight, ColourScheme.Colour colour, float fade) {
        return windowHeight - bottom;
    }
}
