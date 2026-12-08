package fr.thegostsniperfr.arffornia.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Feeds {@link GuiLint} every glyph quad with its atlas rectangle, so the lint can tell texels drawn 1:1 from resampled ones. */
@Mixin(BakedGlyph.class)
abstract class BakedGlyphLintMixin {
    @Shadow @Final private float u0;
    @Shadow @Final private float u1;
    @Shadow @Final private float v0;
    @Shadow @Final private float v1;
    @Shadow @Final private float left;
    @Shadow @Final private float right;
    @Shadow @Final private float up;
    @Shadow @Final private float down;

    @Inject(method = "render", at = @At("HEAD"))
    private void arffornia$lintGlyph(boolean italic, float x, float y, Matrix4f matrix, VertexConsumer buffer, float red, float green, float blue,
                                     float alpha, int packedLight, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.glyph(matrix, x + left, y + up, x + right, y + down, u1 - u0, v1 - v0, red, green, blue);
        }
    }
}
