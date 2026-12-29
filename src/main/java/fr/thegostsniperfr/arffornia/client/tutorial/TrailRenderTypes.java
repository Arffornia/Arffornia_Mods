package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** The guidance trail's orbs; a subclass only to reach {@link RenderType}'s protected state shards. */
final class TrailRenderTypes extends RenderType {
    /** The game's own experience orbs: 16x16 frames, four in a row. A resource pack that redraws them redraws the trail. */
    static final ResourceLocation ORBS = ResourceLocation.withDefaultNamespace("textures/entity/experience_orb.png");

    /**
     * Alpha-blended and unlit, so an orb reads on a bright floor at noon and stays bright at night; depth-tested, so
     * walls hide the ones behind them.
     */
    static final RenderType ORB = create("arffornia_trail_orb", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS,
            1 << 12, false, true, CompositeState.builder()
                    .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new TextureStateShard(ORBS, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    private TrailRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling, boolean sort,
                             Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
    }
}
