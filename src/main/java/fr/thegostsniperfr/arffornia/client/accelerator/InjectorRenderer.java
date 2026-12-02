package fr.thegostsniperfr.arffornia.client.accelerator;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.client.multiblock.BuiltBlocksRenderer;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.GuideView;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws the Injector as the blocks it was built from, and its ring's guide beams (spec 022): a translucent white beam
 * from head to head for every linked segment, red for a segment that breaks a rule and for a link just refused. One
 * renderer for the whole ring; its box covers every pylon.
 */
public class InjectorRenderer extends BuiltBlocksRenderer<InjectorBlockEntity> {
    private static final float HALF_WIDTH = 0.07F;
    private static final int VALID = 0x70F4F8FF;
    private static final int INVALID = 0x90FF3030;

    @Override
    public void render(InjectorBlockEntity injector, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(injector, partialTick, pose, buffers, light, overlay);
        if (injector.getLevel() == null) {
            return;
        }
        VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
        BlockPos origin = injector.getBlockPos();
        Matrix4f matrix = pose.last().pose();
        for (GuideView guide : injector.guides()) {
            beam(consumer, matrix, origin, guide.from(), guide.to(), guide.valid() ? VALID : INVALID);
        }
        GuideView refused = injector.refusedGuide(injector.getLevel().getGameTime());
        if (refused != null) {
            beam(consumer, matrix, origin, refused.from(), refused.to(), INVALID);
        }
    }

    private static void beam(VertexConsumer consumer, Matrix4f matrix, BlockPos origin, BlockPos from, BlockPos to, int argb) {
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

    /** One flat strip along the beam, drawn from both sides. */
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
        return 192;
    }
}
