package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.MachineFrame.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A launch site drawn in a screen as it stands now: its level, its rocket and what lies on its quay. */
public final class RocketMiniature {
    private static final float PITCH = 16 * Mth.DEG_TO_RAD, YAW = 32 * Mth.DEG_TO_RAD;
    /** The blocks the picture is high and wide: the crane's tip and the pad's corners at that turn. */
    private static final float HIGH = 78, WIDE = 62;
    /** In front of the well, under the items' counts and the tooltips. */
    private static final float DEPTH = 120;
    /** For what is drawn over the picture: in front of its nearest corner. */
    public static final float IN_FRONT = 260;
    private static final Vector3f TO_BUILD = new Vector3f(1, 0.62F, 0.25F);

    private final RocketView view = new RocketView(BlockPos.ZERO, Direction.SOUTH);
    private long lastFrame;

    /** Draws the site in {@code area}, in the coordinates of the current pose, which only moves and scales. */
    public void draw(GuiGraphics g, SpaceElevatorBlockEntity site, Rect area, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        long now = System.nanoTime();
        float elapsed = Math.min(1, (now - lastFrame) / 1e9F);
        lastFrame = now;
        double tick = minecraft.level.getGameTime() + partialTick;
        view.moment(site, tick, tick / 20, elapsed);
        g.flush();
        float scale = Math.min((area.h() - 6) / HIGH, (area.w() - 4) / WIDE);
        view.matrix.set(RenderSystem.getModelViewMatrix()).mul(g.pose().last().pose())
                .translate(area.x() + area.w() / 2F, area.bottom() - 3 - WIDE / 2 * Mth.sin(PITCH) * scale, DEPTH)
                .scale(scale, -scale, scale).rotateX(PITCH).rotateY(YAW);
        ArfKit.scissor(g, area.x() + 1, area.y() + 1, area.right() - 1, area.bottom() - 1);
        RocketRenderer.drawInGui(view, new Matrix4f(RenderSystem.getProjectionMatrix()), (float) (tick / 20 % 1000), TO_BUILD);
        g.disableScissor();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }
}
