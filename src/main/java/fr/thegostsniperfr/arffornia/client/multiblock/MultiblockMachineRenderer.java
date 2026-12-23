package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws a formed structure as its GeckoLib model, exported by Arffornia_Assets {@code tools/pix/geckolib.mjs}. The model
 * stands on the structure's floor at its horizontal centre with its front towards +z (Blockbench south), so it turns
 * with the master's facing and is mirrored when the structure was built mirrored.
 */
public class MultiblockMachineRenderer extends GeoBlockRenderer<MultiblockMachineBlockEntity> {
    private static final String DRIVE_FIREBOX = "drive_firebox";

    public MultiblockMachineRenderer(ResourceLocation model) {
        super(new DefaultedBlockGeoModel<>(model));
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            /** GeckoLib's glow type culls faces, which hides every glowing face of a mirrored structure. */
            @Override
            protected RenderType getRenderType(MultiblockMachineBlockEntity machine) {
                return RenderType.entityTranslucentEmissive(AutoGlowingTexture.getEmissiveResource(getTextureResource(machine)), false);
            }
        });
    }

    @Override
    public void render(MultiblockMachineBlockEntity machine, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        if (!machine.parts().isEmpty()) {
            super.render(machine, partialTick, poseStack, buffers, packedLight, packedOverlay);
        }
    }

    /** The model's firebox gives way to the port that took its place, which stays a block of its own (Create). */
    @Override
    public void renderRecursively(PoseStack poseStack, MultiblockMachineBlockEntity machine, GeoBone bone, RenderType renderType, MultiBufferSource buffers,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        if (machine.fireboxes() > 0 || !bone.getName().equals(DRIVE_FIREBOX)) {
            super.renderRecursively(poseStack, machine, bone, renderType, buffers, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        }
    }

    /** Called with the pose at the master block's bottom centre. */
    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        MultiblockMachineBlockEntity machine = getAnimatable();
        AABB bounds = machine.bounds();
        Vec3 centre = bounds.getCenter();
        BlockPos origin = machine.getBlockPos();
        poseStack.translate(centre.x - origin.getX() - 0.5, bounds.minY - origin.getY(), centre.z - origin.getZ() - 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        if (machine.mirrored()) {
            poseStack.scale(-1.0F, 1.0F, 1.0F);
        }
    }

    /** No culling: a mirrored structure turns every face inside out. */
    @Override
    public RenderType getRenderType(MultiblockMachineBlockEntity machine, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public AABB getRenderBoundingBox(MultiblockMachineBlockEntity machine) {
        return machine.bounds();
    }

    @Override
    public boolean shouldRenderOffScreen(MultiblockMachineBlockEntity machine) {
        return true;
    }
}
