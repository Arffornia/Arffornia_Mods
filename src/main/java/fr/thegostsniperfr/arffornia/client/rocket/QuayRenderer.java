package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** What is written on the quay: on each stand's board the items it waits for, and the module's port beside the post. */
public final class QuayRenderer implements BlockEntityRenderer<SpaceElevatorBlockEntity> {
    private static final int VIEW_DISTANCE = 96;
    /** The screen of a stand's board in the model, in pixels from the stand's middle. */
    private static final float LEFT = -19, RIGHT = 19, TOP = 60, BOTTOM = 39, FRONT = -9.8F;
    private static final int MOST_LINES = 3;
    private static final int INK = 0xFFE8EEF0, DONE = 0xFF8FD694, PAPER = 0xFF161C20;
    private static final float LINE_PIXELS = 9;

    private final Font font;

    public QuayRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(SpaceElevatorBlockEntity elevator) {
        return new AABB(elevator.getBlockPos()).inflate(20, 8, 20);
    }

    @Override
    public void render(SpaceElevatorBlockEntity elevator, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (elevator.builtPhase() < ElevatorPhases.FOUNDATION || elevator.getLevel() == null || RocketClient.hidden) {
            return;
        }
        port(elevator, pose, buffers);
        List<Want> wants = elevator.wants();
        List<Integer> stands = RocketSite.level(elevator.level()).stands();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-elevator.facing().toYRot()));
        pose.translate(-0.5, 0, -9.5);
        for (int i = 0; i < stands.size() && i < wants.size(); i++) {
            RocketSite.Stand stand = RocketSite.STANDS.get(stands.get(i));
            pose.pushPose();
            pose.translate(stand.x() / 16, 0, stand.z() / 16);
            pose.mulPose(Axis.YP.rotationDegrees((float) stand.yaw()));
            pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
            board(wants, i, stands.size(), pose, buffers);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void port(SpaceElevatorBlockEntity elevator, PoseStack pose, MultiBufferSource buffers) {
        BlockPos at = elevator.noyauPort(), from = elevator.getBlockPos();
        pose.pushPose();
        pose.translate(at.getX() - from.getX(), at.getY() - from.getY(), at.getZ() - from.getZ());
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, elevator.facing()),
                pose, buffers, LevelRenderer.getLightColor(elevator.getLevel(), at.above()), OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private void board(List<Want> wants, int first, int step, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer paper = buffers.getBuffer(RenderType.textBackground());
        for (float[] corner : new float[][] {{LEFT, BOTTOM}, {RIGHT, BOTTOM}, {RIGHT, TOP}, {LEFT, TOP}}) {
            paper.addVertex(pose.last(), corner[0], corner[1], FRONT).setColor(PAPER).setLight(LightTexture.FULL_BRIGHT);
        }
        int lines = Math.min(MOST_LINES, (wants.size() - first + step - 1) / step);
        float height = (TOP - BOTTOM) / lines, icon = Math.min(height - 2, 13);
        for (int line = 0; line < lines; line++) {
            Want want = wants.get(first + line * step);
            float middle = TOP - height * (line + 0.5F), textLeft = LEFT + icon + 2;
            pose.pushPose();
            pose.translate(LEFT + 1 + icon / 2, middle, FRONT + 0.2);
            pose.scale(icon, icon, 0.02F);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(want.item()), ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, null, 0);
            pose.popPose();
            int ink = want.missing() == 0 ? DONE : INK;
            String count = want.given() + " / " + want.asked();
            if (lines == 1) {
                write(font.plainSubstrByWidth(want.item().getDescription().getString(), 90), textLeft, middle + 7, 4, ink, pose, buffers);
                write(count, textLeft, middle - 0.5F, 7, ink, pose, buffers);
            } else {
                write(count, textLeft, middle + 2.5F, 5, ink, pose, buffers);
            }
        }
    }

    /** One line whose letters are at most {@code size} pixels high, narrowed to the board. */
    private void write(String text, float left, float top, float size, int ink, PoseStack pose, MultiBufferSource buffers) {
        float scale = Math.min(size / LINE_PIXELS, (RIGHT - 1 - left) / font.width(text));
        pose.pushPose();
        pose.translate(left, top, FRONT + 0.3);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, 0, 0, ink, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
