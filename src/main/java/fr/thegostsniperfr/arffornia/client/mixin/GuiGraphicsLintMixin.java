package fr.thegostsniperfr.arffornia.client.mixin;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Feeds {@link GuiLint} from the leaf draw calls of {@link GuiGraphics}; every hook returns at once unless the lint runs. */
@Mixin(GuiGraphics.class)
abstract class GuiGraphicsLintMixin {
    @Shadow
    @Final
    private PoseStack pose;

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At("HEAD"))
    private void arffornia$lintString(Font font, String text, float x, float y, int colour, boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if (GuiLint.on()) {
            GuiLint.text(font, text, x, y, colour, pose.last().pose());
        }
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I", at = @At("HEAD"))
    private void arffornia$lintSequence(Font font, FormattedCharSequence text, float x, float y, int colour, boolean shadow,
                                        CallbackInfoReturnable<Integer> cir) {
        if (GuiLint.on()) {
            GuiLint.text(font, text, x, y, colour, pose.last().pose());
        }
    }

    @Inject(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V", at = @At("HEAD"))
    private void arffornia$centredStringIn(Font font, String text, int x, int y, int colour, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.centred(true);
        }
    }

    @Inject(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V", at = @At("RETURN"))
    private void arffornia$centredStringOut(Font font, String text, int x, int y, int colour, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.centred(false);
        }
    }

    @Inject(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)V", at = @At("HEAD"))
    private void arffornia$centredSequenceIn(Font font, FormattedCharSequence text, int x, int y, int colour, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.centred(true);
        }
    }

    @Inject(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)V", at = @At("RETURN"))
    private void arffornia$centredSequenceOut(Font font, FormattedCharSequence text, int x, int y, int colour, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.centred(false);
        }
    }

    @Inject(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V", at = @At("HEAD"))
    private void arffornia$centredComponentIn(Font font, net.minecraft.network.chat.Component text, int x, int y, int colour, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.centred(true);
        }
    }

    @Inject(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V", at = @At("RETURN"))
    private void arffornia$centredComponentOut(Font font, net.minecraft.network.chat.Component text, int x, int y, int colour, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.centred(false);
        }
    }

    @Inject(method = "fill(Lnet/minecraft/client/renderer/RenderType;IIIIII)V", at = @At("HEAD"))
    private void arffornia$lintFill(RenderType type, int x1, int y1, int x2, int y2, int z, int colour, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.fill(pose.last().pose(), x1, y1, x2, y2, colour, colour);
        }
    }

    @Inject(method = "fillGradient(Lnet/minecraft/client/renderer/RenderType;IIIIIII)V", at = @At("HEAD"))
    private void arffornia$lintGradient(RenderType type, int x1, int y1, int x2, int y2, int from, int to, int z, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.fill(pose.last().pose(), x1, y1, x2, y2, from, to);
        }
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFF)V", at = @At("HEAD"))
    private void arffornia$lintBlit(ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float minU, float maxU, float minV, float maxV,
                                    CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.blit(pose.last().pose(), texture, x1, x2, y1, y2, minU, maxU);
        }
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFFFFFF)V", at = @At("HEAD"))
    private void arffornia$lintTintedBlit(ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float minU, float maxU, float minV, float maxV,
                                          float red, float green, float blue, float alpha, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.blit(pose.last().pose(), texture, x1, x2, y1, y2, minU, maxU);
        }
    }

    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V",
            at = @At("HEAD"))
    private void arffornia$lintItem(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, int offset, CallbackInfo ci) {
        if (GuiLint.on() && !stack.isEmpty()) {
            GuiLint.item(pose.last().pose(), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), x, y);
        }
    }

    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("HEAD"))
    private void arffornia$decorationsIn(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.decorations(true);
        }
    }

    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("RETURN"))
    private void arffornia$decorationsOut(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.decorations(false);
        }
    }

    @Inject(method = "enableScissor(IIII)V", at = @At("HEAD"))
    private void arffornia$scissorIn(int x1, int y1, int x2, int y2, CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.scissor(x1, y1, x2, y2);
        }
    }

    @Inject(method = "disableScissor()V", at = @At("HEAD"))
    private void arffornia$scissorOut(CallbackInfo ci) {
        if (GuiLint.on()) {
            GuiLint.popScissor();
        }
    }
}
