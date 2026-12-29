package fr.thegostsniperfr.arffornia.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.thegostsniperfr.arffornia.client.cosmetic.WornCosmetics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A worn hat takes the place of the helmet's picture: both have the same thickness and would flicker through each other. */
@Mixin(HumanoidArmorLayer.class)
abstract class HatOverHelmetMixin {
    @Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void arffornia$hatInPlaceOfHelmet(PoseStack pose, MultiBufferSource buffers, LivingEntity wearer, EquipmentSlot slot, int light, HumanoidModel<?> model,
                                              float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch, CallbackInfo callback) {
        if (slot == EquipmentSlot.HEAD && WornCosmetics.hidesHelmet(wearer)) {
            callback.cancel();
        }
    }
}
