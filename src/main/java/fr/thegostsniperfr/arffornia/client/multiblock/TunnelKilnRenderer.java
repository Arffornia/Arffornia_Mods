package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.client.gui.LiveLevel;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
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
    protected void contents(TunnelKilnBlockEntity kiln, Level level, float partialTick, PoseStack poseStack, MultiBufferSource buffers) {
        Direction along = kiln.along();
        float elapsed = kiln.moving() ? level.getGameTime() - kiln.syncedAt() + partialTick : 0;
        // lots cool to the light around them once the kiln stops
        float heat = work(kiln, level);
        int light = heat < 1 ? LiveLevel.towardsFullLight(LevelRenderer.getLightColor(level, kiln.getBlockPos().relative(along)), heat) : LightTexture.FULL_BRIGHT;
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
            Minecraft.getInstance().getItemRenderer().renderStatic(lot.input(), ItemDisplayContext.FIXED, light,
                    OverlayTexture.NO_OVERLAY, poseStack, buffers, level, index++);
            poseStack.popPose();
        }
    }
}
