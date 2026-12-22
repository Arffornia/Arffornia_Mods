package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * What a step points at (spec 023 Guide, viewer and HUD): blocks of the plot get an orange outline and a light beam,
 * inventory slots and screen widgets an outline. After 30 s without progress the outline pulses harder and the view
 * turns gently toward the block, once every 30 s; nothing is ever done for the player.
 */
public final class TutorialHighlights {
    private static final long NUDGE_AFTER_MS = 30_000;
    private static final int NUDGE_TICKS = 16;

    private static long lastNudgeAt;
    private static int nudgeTicks;

    private TutorialHighlights() {
    }

    private static float pulse() {
        float speed = TutorialClient.INSTANCE.stepAgeMs() > NUDGE_AFTER_MS ? 700f : 1600f;
        return 0.5f + 0.5f * Mth.sin((Util.getMillis() % (long) speed) / speed * Mth.TWO_PI);
    }

    static void renderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || TutorialClient.INSTANCE.highlights().isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float pulse = pulse();
        float g = 0.45f + 0.25f * pulse;
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (TutorialClient.Highlight highlight : TutorialClient.INSTANCE.highlights()) {
            if (highlight.kind() != TutorialClient.Kind.BLOCK || highlight.box() == null) {
                continue;
            }
            AABB box = highlight.box();
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), box.inflate(0.01 + 0.03 * pulse), 1f, g, 0.1f, 1f);
            pose.pushPose();
            pose.translate(box.minX + (box.getXsize() - 1) / 2, box.maxY, box.minZ + (box.getZsize() - 1) / 2);
            BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, event.getPartialTick().getGameTimeDeltaPartialTick(false), 1f,
                    mc.level.getGameTime(), 0, 24, 0xFFFF8C2E, 0.12f, 0.2f + 0.05f * pulse);
            pose.popPose();
        }
        buffers.endBatch();
        pose.popPose();
    }

    /** Slot and widget outlines over the screen a step names. */
    static void renderScreen(Screen screen, GuiGraphics g) {
        float pulse = pulse();
        int colour = TutorialPaint.HOT & 0x00FFFFFF | (int) (160 + 95 * pulse) << 24;
        for (TutorialClient.Highlight highlight : TutorialClient.INSTANCE.highlights()) {
            for (int[] rect : boxes(screen, highlight)) {
                int grow = (int) (1 + 2 * pulse);
                outline(g, rect[0] - grow, rect[1] - grow, rect[2] + 2 * grow, rect[3] + 2 * grow, colour);
                outline(g, rect[0] - grow - 1, rect[1] - grow - 1, rect[2] + 2 * grow + 2, rect[3] + 2 * grow + 2, colour & 0x60FFFFFF);
            }
        }
    }

    public static List<int[]> boxes(Screen screen, TutorialClient.Highlight highlight) {
        return switch (highlight.kind()) {
            case SLOT -> {
                int[] slot = slot(screen, highlight.slot());
                yield slot == null ? List.of() : List.of(slot);
            }
            case WIDGET -> screen instanceof TutorialWidgetHost host ? host.tutorialGuidance(highlight.widget(), highlight.milestone()).boxes() : List.of();
            case BLOCK -> List.of();
        };
    }

    /** What the open screen says to do about the widget the step names, or null. */
    @Nullable
    static Component screenHint(@Nullable Screen screen) {
        if (!(screen instanceof TutorialWidgetHost host)) {
            return null;
        }
        return TutorialClient.INSTANCE.highlights().stream().filter(highlight -> highlight.kind() == TutorialClient.Kind.WIDGET)
                .map(highlight -> host.tutorialGuidance(highlight.widget(), highlight.milestone()).hint()).filter(Objects::nonNull).findFirst().orElse(null);
    }

    static boolean hasScreenHighlight(Screen screen) {
        for (TutorialClient.Highlight highlight : TutorialClient.INSTANCE.highlights()) {
            if (!boxes(screen, highlight).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static int[] slot(Screen screen, int index) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) {
            return null;
        }
        for (Slot slot : container.getMenu().slots) {
            if (slot.container instanceof Inventory && slot.getContainerSlot() == index) {
                return new int[] {container.getGuiLeft() + slot.x - 1, container.getGuiTop() + slot.y - 1, 18, 18};
            }
        }
        return null;
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int colour) {
        g.fill(x, y, x + w, y + 1, colour);
        g.fill(x, y + h - 1, x + w, y + h, colour);
        g.fill(x, y + 1, x + 1, y + h - 1, colour);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }

    /** Turns the view toward the first highlighted block, a little each tick, once every 30 s without progress. */
    static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null || TutorialCamera.active()) {
            return;
        }
        long now = Util.getMillis();
        if (nudgeTicks == 0) {
            if (TutorialClient.INSTANCE.stepAgeMs() < NUDGE_AFTER_MS || now - lastNudgeAt < NUDGE_AFTER_MS) {
                return;
            }
            if (TutorialClient.INSTANCE.highlights().stream().noneMatch(h -> h.kind() == TutorialClient.Kind.BLOCK && h.trail())) {
                return;
            }
            lastNudgeAt = now;
            nudgeTicks = NUDGE_TICKS;
        }
        nudgeTicks--;
        AABB target = TutorialClient.INSTANCE.highlights().stream().filter(h -> h.kind() == TutorialClient.Kind.BLOCK && h.trail())
                .map(TutorialClient.Highlight::box).findFirst().orElse(null);
        if (target == null) {
            nudgeTicks = 0;
            return;
        }
        Vec3 d = target.getCenter().subtract(player.getEyePosition());
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * 0.12f);
        player.setXRot(player.getXRot() + (pitch - player.getXRot()) * 0.12f);
    }

    static void reset() {
        lastNudgeAt = Util.getMillis();
        nudgeTicks = 0;
    }
}
