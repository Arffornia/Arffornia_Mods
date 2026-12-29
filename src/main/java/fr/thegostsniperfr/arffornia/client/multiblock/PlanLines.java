package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;

import java.util.OptionalDouble;

/**
 * Vanilla's lines, seen through what stands before them, for a block hidden by its neighbours. They go to the main target:
 * with "Fabulous!" graphics vanilla's own lines go to one that no screen shows.
 */
public final class PlanLines extends RenderType {
    public static final RenderType THROUGH = create("arffornia_plan_lines", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, CompositeState.builder()
            .setShaderState(RENDERTYPE_LINES_SHADER).setLineState(new LineStateShard(OptionalDouble.empty())).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setDepthTestState(NO_DEPTH_TEST).setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));

    /** An orange box inside a dark one: orange alone is lost on the mod's own orange blocks. */
    public static void accent(PoseStack pose, VertexConsumer lines, AABB box) {
        LevelRenderer.renderLineBox(pose, lines, box.inflate(0.012), 0.08F, 0.04F, 0.06F, 1.0F);
        LevelRenderer.renderLineBox(pose, lines, box, 1.0F, 0.56F, 0.12F, 1.0F);
    }

    private PlanLines(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
    }
}
