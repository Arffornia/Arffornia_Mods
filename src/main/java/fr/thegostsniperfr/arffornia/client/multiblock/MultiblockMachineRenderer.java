package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.Set;

/**
 * Draws a formed structure as its GeckoLib model, exported by Arffornia_Assets {@code tools/pix/geckolib.mjs}. The model
 * stands on the structure's floor at its horizontal centre with its front towards +z (Blockbench south), so it turns
 * with the master's facing and is mirrored when the structure was built mirrored.
 */
public class MultiblockMachineRenderer extends GeoBlockRenderer<MultiblockMachineBlockEntity> {
    private static final String DRIVE_FIREBOX = "drive_firebox";

    private final MachineRecordings<MultiblockMachineBlockEntity> recordings = new MachineRecordings<>();
    private final Vector3f corner = new Vector3f();
    @Nullable
    private BakedGeoModel glowModel;
    @Nullable
    private Set<GeoCube> glowingCubes;
    private boolean isGlowPass;
    private boolean skipsHiddenFaces;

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
        if (machine.parts().isEmpty()) {
            return;
        }
        int ticks = MachineRecordings.redrawTicks(machine);
        if (ticks == MachineDetail.LIVE) {
            recordings.forget(machine);
            skipsHiddenFaces = MachineRecordings.isInTheWorld(machine) && MachineRecordings.canSkipHiddenFaces(machine);
            drawFormed(machine, partialTick, poseStack, buffers, packedLight, packedOverlay);
            skipsHiddenFaces = false;
        } else {
            recordings.draw(machine, ticks, poseStack, buffers, (pose, mesh) -> drawFormed(machine, partialTick, pose, mesh, packedLight, packedOverlay));
        }
    }

    /** The whole machine as it is now; from afar the result is kept and drawn again for a few ticks. */
    protected void drawFormed(MultiblockMachineBlockEntity machine, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                              int packedLight, int packedOverlay) {
        super.render(machine, partialTick, poseStack, buffers, packedLight, packedOverlay);
        portsBesideTheModel(machine, poseStack, buffers);
    }

    /** A port the model does not draw shows as the block it is, so that the player finds its mouth. */
    private static void portsBesideTheModel(MultiblockMachineBlockEntity machine, PoseStack poseStack, MultiBufferSource buffers) {
        Level level = machine.getLevel();
        if (level == null) {
            return;
        }
        BlockPos master = machine.getBlockPos();
        for (BlockPos pos : machine.parts()) {
            if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && isBesideTheModel(machine.getBlockState(), part.original())) {
                poseStack.pushPose();
                poseStack.translate(pos.getX() - master.getX(), pos.getY() - master.getY(), pos.getZ() - master.getZ());
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(machine.lookOf(part.original()), poseStack, buffers,
                        LevelRenderer.getLightColor(level, pos), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                poseStack.popPose();
            }
        }
    }

    static boolean isBesideTheModel(BlockState machine, BlockState built) {
        return built.getBlock() instanceof PortBlock port && machine.getBlock() instanceof MultiblockMasterBlock master && !master.modelledPorts().contains(port.kind());
    }

    /** Only the glow layer draws the model again. A resource reload bakes new models, and may bring another mask. */
    @Override
    public void actuallyRender(PoseStack poseStack, MultiblockMachineBlockEntity machine, BakedGeoModel model, RenderType renderType, MultiBufferSource buffers,
                               VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        if (isReRender && glowModel != model) {
            glowModel = model;
            glowingCubes = GlowingCubes.of(model, getTextureLocation(machine));
        }
        isGlowPass = isReRender;
        super.actuallyRender(poseStack, machine, model, renderType, buffers, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
    }

    @Override
    public void renderCube(PoseStack poseStack, GeoCube cube, VertexConsumer buffer, int packedLight, int packedOverlay, int colour) {
        if (!isGlowPass || glowingCubes == null || glowingCubes.contains(cube)) {
            super.renderCube(poseStack, cube, buffer, packedLight, packedOverlay, colour);
        }
    }

    /** In the world the pose starts at the camera. The cubes are opaque, so from above the floor a face turned away from it is behind another one. */
    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f pose, Vector3f normal, VertexConsumer buffer, int packedLight, int packedOverlay, int colour) {
        if (!skipsHiddenFaces || normal.dot(pose.transformPosition(quad.vertices()[0].position(), corner)) < 0) {
            super.createVerticesOfQuad(quad, pose, normal, buffer, packedLight, packedOverlay, colour);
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
    public boolean shouldRender(MultiblockMachineBlockEntity machine, Vec3 camera) {
        return MachineDetail.isInView(machine.bounds(), camera);
    }

    @Override
    public boolean shouldRenderOffScreen(MultiblockMachineBlockEntity machine) {
        return true;
    }
}
