package fr.thegostsniperfr.arffornia.client.station;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** The capsule's hull; a subclass only to reach {@link RenderType}'s protected state shards. */
final class CapsuleRenderTypes extends RenderType {
    /** Flat-shaded coloured quads, alpha-blended so the hull can fade with distance. */
    static final RenderType HULL = create("arffornia_capsule_hull", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            1 << 12, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    private CapsuleRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling, boolean sort,
                               Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
    }
}
