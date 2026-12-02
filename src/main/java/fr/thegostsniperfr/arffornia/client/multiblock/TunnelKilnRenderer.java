package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;

/**
 * Draws the Tunnel Kiln as its blocks, then every lot standing on the conveyor at its place along the tunnel, glowing hot,
 * turned to face the side walls so it shows through glass set in them.
 * Between server updates the client moves the lots on its own while the kiln runs.
 */
public class TunnelKilnRenderer extends BuiltBlocksRenderer<TunnelKilnBlockEntity> {
    @Override
    public void render(TunnelKilnBlockEntity kiln, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        super.render(kiln, partialTick, poseStack, buffers, packedLight, packedOverlay);
        Level level = kiln.getLevel();
        if (level == null || kiln.parts().isEmpty()) {
            return;
        }
        Direction along = kiln.along();
        float elapsed = kiln.moving() ? level.getGameTime() - kiln.syncedAt() + partialTick : 0;
        int segments = kiln.segments();
        int index = 0;
        for (TunnelKilnBlockEntity.Lot lot : kiln.lots()) {
            float done = Math.min(1.0F, (lot.age() + elapsed) / lot.time());
            float distance = 0.5F + done * segments;
            poseStack.pushPose();
            poseStack.translate(0.5 + along.getStepX() * distance, 0.3, 0.5 + along.getStepZ() * distance);
            if (along.getAxis() == Direction.Axis.Z) {
                poseStack.mulPose(Axis.YP.rotationDegrees(90));
            }
            poseStack.scale(0.6F, 0.6F, 0.6F);
            Minecraft.getInstance().getItemRenderer().renderStatic(lot.input(), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, poseStack, buffers, level, index++);
            poseStack.popPose();
        }
    }
}
