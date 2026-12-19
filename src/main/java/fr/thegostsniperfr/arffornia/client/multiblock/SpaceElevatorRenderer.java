package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws a built Space Elevator from its controller with the Arffornia_Assets model (19 x 19 x 55, front towards
 * Blockbench south), standing on the controller's floor at the middle of the footprint and turned with the controller.
 * Only the bones of the phases already built are drawn ({@link ElevatorModelParts}); the part blocks keep the collision
 * and draw nothing. The glow layer is drawn only while the Elevator is powered, that is finished. The console's launch
 * lever is drawn here at every phase ({@link ConsoleLeverRenderer}), so it can swing when a launch fires.
 */
public class SpaceElevatorRenderer extends GeoBlockRenderer<SpaceElevatorBlockEntity> {
    public static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "space_elevator");
    /** Past this distance from the tower's axis the animation stops on its last pose, to save its cost. */
    static final double ANIMATION_DISTANCE = 64;

    public SpaceElevatorRenderer() {
        super(new DefaultedBlockGeoModel<>(MODEL));
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, SpaceElevatorBlockEntity elevator, BakedGeoModel bakedModel, RenderType renderType,
                               MultiBufferSource buffers, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
                if (elevator.isPowered()) {
                    super.render(poseStack, elevator, bakedModel, renderType, buffers, buffer, partialTick, packedLight, packedOverlay);
                }
            }
        });
    }

    public static void registerAdditional(ModelEvent.RegisterAdditional event) {
        event.register(ConsoleLeverRenderer.MODEL);
    }

    @Override
    public void render(SpaceElevatorBlockEntity elevator, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        ConsoleLeverRenderer.render(elevator, partialTick, poseStack, buffers, packedLight);
        if (elevator.builtPhase() < ElevatorPhases.FOUNDATION) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        // GeckoLib holds the animation while the game is paused, so the opening blend must not be timed then.
        if (!minecraft.isPaused()) {
            Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
            Vec3 axis = axis(elevator);
            elevator.freezeAnimation(Math.hypot(camera.x - axis.x, camera.z - axis.z) > ANIMATION_DISTANCE);
        }
        super.render(elevator, partialTick, poseStack, buffers, packedLight, packedOverlay);
    }

    @Override
    public void preRender(PoseStack poseStack, SpaceElevatorBlockEntity elevator, BakedGeoModel model, MultiBufferSource buffers,
                          VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        if (!isReRender) {
            for (GeoBone bone : model.topLevelBones()) {
                bone.setHidden(!ElevatorModelParts.isShown(bone.getName(), elevator.builtPhase()));
            }
        }
        super.preRender(poseStack, elevator, model, buffers, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
    }

    /**
     * Back faces culled: the tower is never mirrored and has no flat cubes, and culling halves what is rasterised
     * (GeckoLib's default draws both sides).
     */
    @Override
    public RenderType getRenderType(SpaceElevatorBlockEntity elevator, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return RenderType.entityCutout(texture);
    }

    /** Called with the pose at the controller's bottom centre. */
    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        SpaceElevatorBlockEntity elevator = getAnimatable();
        Vec3 offset = axis(elevator).subtract(Vec3.atBottomCenterOf(elevator.getBlockPos()));
        poseStack.translate(offset.x, 0, offset.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
    }

    /** The bottom centre of the footprint, where the mast rises. */
    private static Vec3 axis(SpaceElevatorBlockEntity elevator) {
        BlockPos centre = ElevatorLayout.toWorld(elevator.getBlockPos(), elevator.facing(), new BlockPos(0, 0, ElevatorLayout.CENTRE_Z));
        return Vec3.atBottomCenterOf(centre);
    }

    @Override
    public AABB getRenderBoundingBox(SpaceElevatorBlockEntity elevator) {
        return ElevatorLayout.renderBox(elevator.getBlockPos(), elevator.facing());
    }

    /** Drawn while any of the tower is on screen, not only its controller's chunk section. */
    @Override
    public boolean shouldRenderOffScreen(SpaceElevatorBlockEntity elevator) {
        return true;
    }

    /** The tower is seen from as far as the chunks are drawn, not the 64 blocks of other block entities. */
    @Override
    public int getViewDistance() {
        return Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
    }

    /** Measured to the nearest point of the tower: the controller stands at its front edge, 18 blocks from the back. */
    @Override
    public boolean shouldRender(SpaceElevatorBlockEntity elevator, Vec3 camera) {
        double range = getViewDistance();
        return getRenderBoundingBox(elevator).distanceToSqr(camera) < range * range;
    }
}
