package fr.thegostsniperfr.arffornia.client.guide;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanFloor;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanLines;
import fr.thegostsniperfr.arffornia.compat.mekanism.LessonPipes;
import fr.thegostsniperfr.arffornia.lesson.Lesson;
import guideme.scene.GuidebookLevelRenderer;
import guideme.scene.level.GuidebookLevel;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The live scene of a lesson: the real blocks in a small world of their own, drawn by GuideME, whose level and renderer
 * take any block with its block entity. It turns and zooms like {@link fr.thegostsniperfr.arffornia.client.multiblock.PlanView}.
 * Loaded only with GuideME. Positions are in GUI pixels from the view's top left corner.
 */
final class LessonView {
    private static final float MIN_PITCH = 5;
    private static final float MAX_PITCH = 80;
    private static final float MIN_ZOOM = 0.7F;
    private static final float MAX_ZOOM = 3;
    private static final float TURNS_PER_SECOND = 6;
    private static final long LAY_MS = 260;
    private static final long CONFIGURE_MS = 700;
    /** Long enough for the items on the way to fill a path. */
    private static final long SETTLED_MS = 4000;
    /** As fast as in Mekanism's basic pipe: a block a second. */
    private static final float BLOCKS_PER_SECOND = 1;
    private static final float APART = 0.75F;
    private static final float CARRIED_SIZE = 0.75F;
    /** Room for the names over and under the scene. */
    private static final float SIDE = 14;
    private static final float TOP = 30;
    private static final float DEPTH = 500;
    /** Blocks tell their neighbours nothing: the state in the file is the state shown. */
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private record Laid(BlockPos pos, BlockState state, long at) {
    }

    private final Lesson lesson;
    private final AABB bounds;
    private GuidebookLevel level;
    private Lesson.Step step;
    private List<Laid> waiting = List.of();
    private final Set<BlockPos> blocks = new HashSet<>();
    private final List<Lesson.PipeEnd> ends = new ArrayList<>();
    private long configuresAt;
    private boolean isConfigured;
    private long startedAt;
    private long drawnAt;
    private float yaw;
    private float pitch;
    private float zoom;
    private Vec3 target;
    /** Null once the player has turned the scene. */
    private Lesson.Camera aimed;
    private int width = 1;
    private int height = 1;

    LessonView(Lesson lesson) {
        this.lesson = lesson;
        bounds = lesson.bounds();
        show(0);
        settle();
        replay();
    }

    /** Builds the scene of a step: what the steps before it left, then what it adds, in motion. */
    void show(int index) {
        step = lesson.steps().get(index);
        level = new GuidebookLevel(Objects.requireNonNull(Minecraft.getInstance().level).registryAccess());
        blocks.clear();
        ends.clear();
        startedAt = Util.getMillis();
        for (Lesson.Step before : lesson.steps().subList(0, index)) {
            before.place().forEach(placed -> placed.positions().forEach(pos -> lay(pos, state(placed))));
            ends.addAll(before.pipeEnds());
        }
        waiting = new ArrayList<>();
        long at = LAY_MS;
        for (Lesson.Placed placed : step.place()) {
            for (BlockPos pos : placed.positions()) {
                if (placed.to().isEmpty()) {
                    lay(pos, state(placed));
                } else {
                    at += LAY_MS;
                    waiting.add(new Laid(pos, state(placed), at));
                }
            }
        }
        isConfigured = step.pipeEnds().isEmpty();
        configuresAt = at + CONFIGURE_MS;
        aimed = step.camera().orElse(lesson.camera());
        join();
    }

    void replay() {
        show(lesson.steps().indexOf(step));
    }

    /** Jumps to the end of the moves in progress. */
    void settle() {
        startedAt = Util.getMillis() - configuresAt - SETTLED_MS;
        advance();
        if (aimed != null) {
            yaw = aimed.yaw();
            pitch = aimed.pitch();
            zoom = aimed.zoom();
            target = target(aimed);
        }
    }

    void turn(float right, float up) {
        aimed = null;
        yaw -= right;
        pitch = Mth.clamp(pitch + up, MIN_PITCH, MAX_PITCH);
    }

    void zoom(float factor) {
        aimed = null;
        zoom = Mth.clamp(zoom * factor, MIN_ZOOM, MAX_ZOOM);
    }

    private static BlockState state(Lesson.Placed placed) {
        return placed.blockState().orElseThrow();
    }

    private Vec3 target(Lesson.Camera camera) {
        return camera.at().orElse(bounds.getCenter());
    }

    private void lay(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, QUIETLY);
        blocks.add(pos);
    }

    private void join() {
        if (ModList.get().isLoaded("mekanism")) {
            LessonPipes.join(level, blocks, ends);
        }
    }

    private long elapsed() {
        return Util.getMillis() - startedAt;
    }

    private void advance() {
        List<Laid> due = waiting.stream().filter(laid -> laid.at() <= elapsed()).toList();
        boolean configures = !isConfigured && elapsed() >= configuresAt;
        if (due.isEmpty() && !configures) {
            return;
        }
        due.forEach(laid -> lay(laid.pos(), laid.state()));
        waiting.removeAll(due);
        if (configures) {
            ends.addAll(step.pipeEnds());
            isConfigured = true;
        }
        join();
    }

    private void aim() {
        long now = Util.getMillis();
        float share = Math.min(1, Math.min(0.1F, (now - drawnAt) / 1000F) * TURNS_PER_SECOND);
        drawnAt = now;
        if (aimed != null) {
            yaw += (aimed.yaw() - yaw) * share;
            pitch += (aimed.pitch() - pitch) * share;
            zoom += (aimed.zoom() - zoom) * share;
            target = target.lerp(target(aimed), share);
        }
    }

    /** From blocks to GUI pixels; the north of the scene faces the player at yaw 0. */
    private void place(PoseStack pose) {
        float around = (float) Math.hypot(bounds.getXsize(), bounds.getZsize()) / 2;
        float tilt = pitch * Mth.DEG_TO_RAD;
        float high = (float) bounds.getYsize() / 2 * Mth.cos(tilt) + around * Mth.sin(tilt);
        float scale = Math.min((width / 2F - SIDE) / around, (height / 2F - TOP) / high) * zoom;
        pose.translate(width / 2F, height / 2F, DEPTH);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        pose.translate(-target.x, -target.y, -target.z);
    }

    Vec2 project(Vec3 point) {
        PoseStack pose = new PoseStack();
        place(pose);
        Vector3f at = pose.last().pose().transformPosition(point.toVector3f());
        return new Vec2(at.x, at.y);
    }

    void draw(GuiGraphics graphics, int width, int height) {
        this.width = width;
        this.height = height;
        advance();
        aim();
        level.onRenderFrame();

        graphics.flush();
        ArfKit.scissor(graphics, 0, 0, width, height);
        RenderSystem.enableDepthTest();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        place(pose);
        PlanFloor.draw(pose, buffers, (float) bounds.getCenter().x, (float) bounds.getCenter().z);
        buffers.endBatch();
        world(pose.last().pose(), buffers);
        step.notes().forEach(note -> note.box().ifPresent(box -> PlanLines.accent(pose, buffers.getBuffer(PlanLines.THROUGH), box)));
        buffers.endBatch();
        pose.popPose();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        graphics.disableScissor();
        Lighting.setupFor3DItems();
    }

    /** GuideME draws with a pose of its own, so the place of the scene goes into the model view matrix. */
    private void world(Matrix4f place, MultiBufferSource.BufferSource buffers) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(place);
        RenderSystem.applyModelViewMatrix();
        Lighting.setupLevel();
        // GuideME runs these in its own render: before them the blocks are lit by the player's sky, dark at night
        while (level.getLightEngine().hasLightWork()) {
            level.getLightEngine().runLightUpdates();
        }
        try {
            GuidebookLevelRenderer.getInstance().renderContent(level, buffers);
            items(buffers);
            buffers.endBatch();
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private void items(MultiBufferSource buffers) {
        PoseStack pose = new PoseStack();
        for (Lesson.Shown shown : step.show()) {
            pose.pushPose();
            pose.translate(shown.at().x, shown.at().y + 0.04 * Mth.sin(Util.getMillis() % 2400 / 2400F * Mth.TWO_PI), shown.at().z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw - 180));
            pose.mulPose(Axis.XP.rotationDegrees(-pitch));
            pose.scale(shown.size(), shown.size(), shown.size());
            item(shown.item(), ItemDisplayContext.GUI, pose, buffers);
            pose.popPose();
        }
        for (Lesson.Moving moving : step.move()) {
            float length = length(moving.path());
            float first = elapsed() / 1000F * BLOCKS_PER_SECOND;
            for (float at = first % APART; at < length; at += APART) {
                if (at <= first) {
                    Vec3 where = along(moving.path(), at);
                    pose.pushPose();
                    pose.translate(where.x, where.y - 0.1, where.z);
                    pose.scale(CARRIED_SIZE, CARRIED_SIZE, CARRIED_SIZE);
                    item(moving.item(), ItemDisplayContext.GROUND, pose, buffers);
                    pose.popPose();
                }
            }
        }
    }

    private void item(ResourceLocation id, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers) {
        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(BuiltInRegistries.ITEM.get(id)), context, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                pose, buffers, level, 0);
    }

    static float length(List<Vec3> path) {
        float length = 0;
        for (int i = 1; i < path.size(); i++) {
            length += (float) path.get(i).distanceTo(path.get(i - 1));
        }
        return length;
    }

    /** The point {@code distance} blocks down the path. */
    static Vec3 along(List<Vec3> path, float distance) {
        float left = distance;
        for (int i = 1; i < path.size(); i++) {
            float part = (float) path.get(i).distanceTo(path.get(i - 1));
            if (left <= part) {
                return path.get(i - 1).lerp(path.get(i), left / part);
            }
            left -= part;
        }
        return path.getLast();
    }

    /** The world the scene stands in, for the check that closing the page lets it go. */
    Object world() {
        return level;
    }
}
