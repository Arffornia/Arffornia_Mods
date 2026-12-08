package fr.thegostsniperfr.arffornia.client.accelerator;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** Render types of the accelerator FX; a subclass only to reach {@link RenderType}'s protected state shards. */
public final class AcceleratorRenderTypes extends RenderType {
    /**
     * Additive light that writes no depth, so overlapping glow layers add up in any order instead of hiding each
     * other, and blocks still hide it.
     */
    public static final RenderType GLOW = create("arffornia_accelerator_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            1 << 18, false, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setOutputState(WEATHER_TARGET)
                    .createCompositeState(false));

    /** Dark, alpha-blended: the stage 11 beam's black core and a lost beam's scorched trail, which light cannot draw. */
    static final RenderType SOOT = create("arffornia_accelerator_soot", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            1 << 15, false, true, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setOutputState(WEATHER_TARGET)
                    .createCompositeState(false));

    private AcceleratorRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling, boolean sort,
                                   Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
    }
}
