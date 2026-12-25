package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** What is written on the quay: on each stand's board the items it waits for, and over the console what an unfinished site still needs. */
public final class QuayRenderer implements BlockEntityRenderer<SpaceElevatorBlockEntity> {
    private static final int VIEW_DISTANCE = 96;
    /** The screen of a stand's board in the model, in pixels from the stand's middle. */
    private static final float LEFT = -19, RIGHT = 19, TOP = 60, BOTTOM = 39, FRONT = -9.8F;
    private static final int MOST_LINES = 3;
    private static final int INK = 0xFFE8EEF0, DONE = 0xFF8FD694, PAPER = 0xFF161C20;
    private static final float LINE_PIXELS = 9;
    private static final String SIGN = "sign.arffornia.site.";
    private static final int AMBER = 0xFFFFA040, SIGN_ICON = 12, SIGN_ROW = 14, SIGN_WITHIN = 40;
    private static final float SIGN_SCALE = 1 / 48F, SIGN_FOOT = 2.05F, SIGN_FOOT_BESIDE = 0.6F, SIGN_GAP = 0.7F;
    /** From where the sign starts to go down beside the console, and where it is there. */
    private static final double SIGN_LEAVES = 9, SIGN_IS_BESIDE = 6;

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
        if (elevator.getLevel() == null || RocketClient.hidden) {
            return;
        }
        if (elevator.phase() < ElevatorPhases.LAST) {
            unfinished(elevator, pose, buffers);
        }
        if (elevator.builtPhase() < ElevatorPhases.FOUNDATION) {
            return;
        }
        List<Want> wants = elevator.wants();
        List<Integer> stands = RocketSite.level(elevator.level()).stands();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-elevator.facing().toYRot()));
        pose.translate(-0.5, 0, -9.5);
        for (int i = 0; i < stands.size(); i++) {
            RocketSite.Stand stand = RocketSite.STANDS.get(stands.get(i));
            pose.pushPose();
            pose.translate(stand.x() / 16, 0, stand.z() / 16);
            pose.mulPose(Axis.YP.rotationDegrees((float) stand.yaw()));
            pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
            board(ElevatorLayout.ofStand(wants, i, stands.size()), pose, buffers);
            pose.popPose();
        }
        pose.popPose();
    }

    /**
     * By the console of a site that is not finished: the step it waits for and what to bring, turned to the player. Over
     * it from far away; beside it for who stands there, since over it the sign would leave the screen by the top, behind
     * the name of the block other mods write there. Closer still, it shrinks so that it stays as large on the screen.
     */
    private void unfinished(SpaceElevatorBlockEntity elevator, PoseStack pose, MultiBufferSource buffers) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distance = eye.distanceTo(Vec3.atCenterOf(elevator.getBlockPos()));
        if (distance > SIGN_WITHIN) {
            return;
        }
        float beside = besideShare(distance), scale = SIGN_SCALE * (float) Math.min(1, distance / SIGN_IS_BESIDE);
        int next = elevator.phase() + 1;
        boolean isForLater = SyncedProgressionState.isFirstGoalDue(elevator.getLinkedProgressionId(), elevator.phase());
        List<Want> parts = isForLater ? List.of() : elevator.wants().stream().filter(want -> !want.isGoal()).toList();
        boolean isAllThere = parts.stream().allMatch(want -> want.missing() == 0);
        Component title = isForLater ? Component.translatable("gui.arffornia.space_elevator.step_later", ElevatorPhases.name(next)) : Component.translatable(SIGN + "title", ElevatorPhases.name(next));
        Component line = Component.translatable(SIGN + (isForLater ? "first_goal" : isAllThere ? "ready" : "bring"));
        int width = Math.max(Math.max(font.width(title), font.width(line)), parts.stream().mapToInt(want -> SIGN_ICON + 4 + font.width(count(want))).max().orElse(0)) + 12;
        int height = 30 + (isAllThere ? 0 : parts.size() * SIGN_ROW);
        pose.pushPose();
        pose.translate(0.5, Mth.lerp(beside, SIGN_FOOT, SIGN_FOOT_BESIDE), 0.5);
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        pose.scale(scale, -scale, scale);
        pose.translate(-width / 2F - beside * (width / 2F + SIGN_GAP / scale), -height, 0);
        VertexConsumer paper = buffers.getBuffer(RenderType.textBackground());
        for (float[] corner : new float[][] {{0, 0}, {0, height}, {width, height}, {width, 0}}) {
            paper.addVertex(pose.last(), corner[0], corner[1], 0).setColor(PAPER).setLight(LightTexture.FULL_BRIGHT);
        }
        pose.translate(0, 0, 0.5);
        signLine(title, 6, 5, AMBER, pose, buffers);
        signLine(line, 6, 17, isAllThere && !isForLater ? DONE : INK, pose, buffers);
        for (int i = 0; !isAllThere && i < parts.size(); i++) {
            Want want = parts.get(i);
            int top = 28 + i * SIGN_ROW;
            pose.pushPose();
            pose.translate(6 + SIGN_ICON / 2F, top + SIGN_ICON / 2F, 0.2);
            pose.scale(SIGN_ICON, -SIGN_ICON, 0.02F);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(want.item()), ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, null, 0);
            pose.popPose();
            signLine(count(want), 10 + SIGN_ICON, top + 3, want.missing() == 0 ? DONE : INK, pose, buffers);
        }
        pose.popPose();
    }

    static float besideShare(double distance) {
        return (float) Math.clamp((SIGN_LEAVES - distance) / (SIGN_LEAVES - SIGN_IS_BESIDE), 0, 1);
    }

    private static Component count(Want want) {
        return Component.translatable(SIGN + "part", want.item().getDescription(), want.given(), want.asked());
    }

    private void signLine(Component text, int left, int top, int ink, PoseStack pose, MultiBufferSource buffers) {
        font.drawInBatch(text, left, top, ink, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
    }

    private void board(List<Want> wants, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer paper = buffers.getBuffer(RenderType.textBackground());
        for (float[] corner : new float[][] {{LEFT, BOTTOM}, {RIGHT, BOTTOM}, {RIGHT, TOP}, {LEFT, TOP}}) {
            paper.addVertex(pose.last(), corner[0], corner[1], FRONT).setColor(PAPER).setLight(LightTexture.FULL_BRIGHT);
        }
        int lines = Math.min(MOST_LINES, wants.size());
        float height = (TOP - BOTTOM) / Math.max(1, lines), icon = Math.min(height - 2, 13);
        for (int line = 0; line < lines; line++) {
            Want want = wants.get(line);
            float middle = TOP - height * (line + 0.5F), textLeft = LEFT + icon + 2;
            pose.pushPose();
            pose.translate(LEFT + 1 + icon / 2, middle, FRONT + 0.2);
            pose.scale(icon, icon, 0.02F);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(want.item()), ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, null, 0);
            pose.popPose();
            int ink = want.missing() == 0 ? DONE : INK;
            String count = want.given() + " / " + want.asked();
            if (lines == 1) {
                write(font.plainSubstrByWidth(want.item().getDescription().getString(), 160), textLeft, middle + 7, 4, ink, pose, buffers);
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
