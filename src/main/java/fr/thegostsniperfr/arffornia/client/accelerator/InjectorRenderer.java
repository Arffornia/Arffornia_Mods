package fr.thegostsniperfr.arffornia.client.accelerator;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.client.multiblock.BuiltBlocksRenderer;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.BeamView;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.GuideView;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.RunState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws the Injector as the blocks it was built from, its ring's guide beams while idle (white, red for a segment that
 * breaks a rule and for a link just refused) and, while a beam runs or was just lost, the light show of {@link BeamFx}
 * with its sparks and sounds ({@link BeamEffects}). One renderer for the whole ring; its box covers every pylon.
 */
public class InjectorRenderer extends BuiltBlocksRenderer<InjectorBlockEntity> {
    private static final float HALF_WIDTH = 0.07F;
    private static final int VALID = 0x70F4F8FF;
    private static final int INVALID = 0x90FF3030;
    private static final int VIEW_DISTANCE = 192;

    private final Map<InjectorBlockEntity, BeamEffects> effects = new WeakHashMap<>();

    @Override
    public void render(InjectorBlockEntity injector, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(injector, partialTick, pose, buffers, light, overlay);
        Level level = injector.getLevel();
        if (level == null) {
            return;
        }
        BlockPos origin = injector.getBlockPos();
        Matrix4f matrix = pose.last().pose();
        BeamView view = injector.beam();
        boolean beamOn = view.run() == RunState.SPIN_UP || view.run() == RunState.COLLIDING || view.run() == RunState.DUMP
                || view.run() == RunState.BEAM_LOSS;
        if (!beamOn) {
            VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
            for (GuideView guide : injector.guides()) {
                guide(consumer, matrix, origin, guide.from(), guide.to(), guide.valid() ? VALID : INVALID);
            }
        }
        GuideView refused = injector.refusedGuide(level.getGameTime());
        if (refused != null) {
            guide(buffers.getBuffer(RenderType.lightning()), matrix, origin, refused.from(), refused.to(), INVALID);
        }
        if (!beamOn || injector.guides().isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        float camX = (float) (camera.x - origin.getX());
        float camY = (float) (camera.y - origin.getY());
        float camZ = (float) (camera.z - origin.getZ());
        float now = level.getGameTime() + partialTick;
        BeamEffects fx = effects.computeIfAbsent(injector, key -> new BeamEffects());
        BeamFx.Ring ring = fx.ring(injector.guides(), view, origin);
        boolean[] active = fx.activeDetectors(level, view);
        float detail = BeamEffects.detail(mc);

        if (BeamFx.cycle(view, now) >= 0) {
            BeamFx.backdrops(new BeamBrush(buffers.getBuffer(AcceleratorRenderTypes.SOOT), matrix, camX, camY, camZ), ring, view, now, active);
        }
        BeamFx.glow(new BeamBrush(buffers.getBuffer(AcceleratorRenderTypes.GLOW), matrix, camX, camY, camZ), ring, view, now, detail, active);
        if (BeamFx.needsSoot(view, now)) {
            BeamFx.soot(new BeamBrush(buffers.getBuffer(AcceleratorRenderTypes.SOOT), matrix, camX, camY, camZ), ring, view, now);
        }
        labels(pose, buffers, mc, ring, view, now, active, camX, camY, camZ);
        fx.emit(level, ring, view, now, detail, active);
    }

    /** The event display's caption under each colliding detector's hologram: the event number and the detector's name. */
    private static void labels(PoseStack pose, MultiBufferSource buffers, Minecraft mc, BeamFx.Ring ring, BeamView view, float now,
                               boolean[] active, float camX, float camY, float camZ) {
        int cycle = BeamFx.cycle(view, now);
        if (cycle < 0 || view.detector() == null) {
            return;
        }
        float age = BeamFx.collisionAge(view, now, cycle);
        float shown = BeamFx.displayShown(age);
        Font font = mc.font;
        Component name = BuiltInRegistries.BLOCK.get(view.detector()).getName();
        Component caption = Component.translatable("fx.arffornia.accelerator.event", cycle + 1, name);
        float width = font.getSplitter().stringWidth(caption);
        for (int d = 0; d < ring.detectorCount(); d++) {
            if (!active[d]) {
                continue;
            }
            float x = ring.detectors()[d * 3];
            float y = ring.detectors()[d * 3 + 1] + BeamFx.DISPLAY_HEIGHT + BeamFx.DISPLAY_RADIUS * 1.12F + 0.5F;
            float z = ring.detectors()[d * 3 + 2];
            float dx = x - camX;
            float dy = y - camY;
            float dz = z - camZ;
            float fade = BeamFx.fade((float) Math.sqrt(dx * dx + dy * dy + dz * dz), BeamFx.DETECTOR_FADE_START, BeamFx.DETECTOR_FADE_END * 0.6F);
            int alpha = Math.round(255 * shown * fade);
            if (alpha < 8) {
                continue;
            }
            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            pose.scale(0.035F, -0.035F, 0.035F);
            font.drawInBatch(caption, -width / 2, -font.lineHeight, (alpha << 24) | 0xFFFFFF, false, pose.last().pose(), buffers,
                    Font.DisplayMode.NORMAL, (Math.round(alpha * 0.4F) << 24), LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    private static void guide(VertexConsumer consumer, Matrix4f matrix, BlockPos origin, BlockPos from, BlockPos to, int argb) {
        Vec3 start = Vec3.atCenterOf(from).subtract(Vec3.atLowerCornerOf(origin));
        Vec3 end = Vec3.atCenterOf(to).subtract(Vec3.atLowerCornerOf(origin));
        Vector3f axis = new Vector3f((float) (end.x - start.x), (float) (end.y - start.y), (float) (end.z - start.z));
        if (axis.lengthSquared() == 0) {
            return;
        }
        axis.normalize();
        Vector3f side = new Vector3f(axis).cross(Math.abs(axis.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).normalize(HALF_WIDTH);
        Vector3f up = new Vector3f(axis).cross(side).normalize(HALF_WIDTH);
        quad(consumer, matrix, start, end, side, argb);
        quad(consumer, matrix, start, end, up, argb);
    }

    /** One flat strip along the guide, drawn from both sides. */
    private static void quad(VertexConsumer consumer, Matrix4f matrix, Vec3 start, Vec3 end, Vector3f offset, int argb) {
        float[][] corners = {
                {(float) start.x - offset.x, (float) start.y - offset.y, (float) start.z - offset.z},
                {(float) start.x + offset.x, (float) start.y + offset.y, (float) start.z + offset.z},
                {(float) end.x + offset.x, (float) end.y + offset.y, (float) end.z + offset.z},
                {(float) end.x - offset.x, (float) end.y - offset.y, (float) end.z - offset.z},
        };
        for (int i = 0; i < 4; i++) {
            consumer.addVertex(matrix, corners[i][0], corners[i][1], corners[i][2]).setColor(argb);
        }
        for (int i = 3; i >= 0; i--) {
            consumer.addVertex(matrix, corners[i][0], corners[i][1], corners[i][2]).setColor(argb);
        }
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    /** By the ring's box, not the Injector's position: a far side of a big ring is up to 128 blocks from it. */
    @Override
    public boolean shouldRender(InjectorBlockEntity injector, Vec3 camera) {
        return injector.bounds().distanceToSqr(camera) < (double) VIEW_DISTANCE * VIEW_DISTANCE;
    }
}
