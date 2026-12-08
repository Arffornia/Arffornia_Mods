package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** The guidance trail's solid cores; a subclass only to reach {@link RenderType}'s protected state shards. */
final class TrailRenderTypes extends RenderType {
    /**
     * Alpha-blended and unlit, so a core reads on a bright floor at noon, where additive glow washes out, and stays
     * bright at night; depth-tested, so walls hide the motes behind them.
     */
    static final RenderType CORE = create("arffornia_trail_core", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            1 << 12, false, true, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    private TrailRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling, boolean sort,
                             Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
    }
}
