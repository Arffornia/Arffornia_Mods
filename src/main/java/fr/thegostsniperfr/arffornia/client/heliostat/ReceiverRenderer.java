package fr.thegostsniperfr.arffornia.client.heliostat;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.LiveLevel;
import fr.thegostsniperfr.arffornia.client.multiblock.MachineDetail;
import fr.thegostsniperfr.arffornia.machine.heliostat.MirrorCheck;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws every mirror head of a field from its receiver (spec 022): one renderer per receiver, no renderer or packet per
 * mirror. A lit head turns to bounce the client-side sun onto the receiver; an unlit one, or any head at night, lies
 * flat, and it swings from one to the other ({@link LiveLevel}). Beyond {@link #TRACKING_DISTANCE} blocks the heads use the noon tilt, so far fields cost no trigonometry.
 */
public class ReceiverRenderer implements BlockEntityRenderer<ReceiverBlockEntity> {
    public static final ModelResourceLocation HEAD = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "block/heliostat_mirror_head"));
    private static final double TRACKING_DISTANCE = 64;
    private static final float PIVOT_HEIGHT = 0.82F;
    private static final Vector3f UP = new Vector3f(0, 1, 0);
    private static final int MILLIS_PER_TICK = 50;

    private final Map<ReceiverBlockEntity, Map<BlockPos, LiveLevel>> raisedHeads = new WeakHashMap<>();

    public ReceiverRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(ReceiverBlockEntity receiver, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = receiver.getLevel();
        if (level == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        BakedModel head = minecraft.getModelManager().getModel(HEAD);
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        BlockPos origin = receiver.getBlockPos();
        Vec3 target = Vec3.atCenterOf(origin);
        float sunAngle = level.getSunAngle(partialTick);
        boolean day = Math.cos(sunAngle) > 0;
        Vector3f trackedSun = new Vector3f((float) -Math.sin(sunAngle), (float) Math.cos(sunAngle), 0);
        Map<BlockPos, LiveLevel> heads = raisedHeads.computeIfAbsent(receiver, key -> new HashMap<>());
        long now = level.getGameTime() * MILLIS_PER_TICK + (long) (partialTick * MILLIS_PER_TICK);
        for (ReceiverBlockEntity.MirrorView mirror : receiver.mirrorViews()) {
            Vec3 pivot = Vec3.atBottomCenterOf(mirror.pos()).add(0, PIVOT_HEIGHT, 0);
            Vector3f normal = new Vector3f(UP);
            float raised = heads.computeIfAbsent(mirror.pos(), pos -> new LiveLevel()).update(mirror.valid() && day, now);
            if (raised > 0) {
                Vector3f sun = pivot.distanceToSqr(camera) > TRACKING_DISTANCE * TRACKING_DISTANCE ? UP : trackedSun;
                Vec3 toTarget = target.subtract(pivot).normalize();
                normal.set(sun).add((float) toTarget.x, (float) toTarget.y, (float) toTarget.z).normalize();
                normal.lerp(UP, 1 - raised).normalize();
            }
            pose.pushPose();
            pose.translate(pivot.x - origin.getX(), pivot.y - origin.getY(), pivot.z - origin.getZ());
            pose.mulPose(new Quaternionf().rotationTo(UP, normal));
            pose.translate(-0.5, -0.05, -0.5);
            minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.solidBlockSheet()), null, head,
                    1, 1, 1, LevelRenderer.getLightColor(level, mirror.pos()), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
    }

    @Override
    public AABB getRenderBoundingBox(ReceiverBlockEntity receiver) {
        return new AABB(receiver.getBlockPos()).inflate(MirrorCheck.MAX_DISTANCE + 1);
    }

    @Override
    public boolean shouldRender(ReceiverBlockEntity receiver, Vec3 camera) {
        return MachineDetail.isInView(new AABB(receiver.getBlockPos()), camera);
    }
}
