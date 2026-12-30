package fr.thegostsniperfr.arffornia.client.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.DefaultedGeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;

import java.util.HashMap;
import java.util.Map;

/** Draws a cosmetic exported by Arffornia_Assets {@code tools/pix/geckolib.mjs}: one renderer per cosmetic, one {@link CosmeticMotion} per wearer. */
final class CosmeticModel extends GeoObjectRenderer<CosmeticMotion> {
    private static final Map<ResourceLocation, CosmeticModel> MODELS = new HashMap<>();

    private CosmeticModel(ResourceLocation key) {
        super(new DefaultedGeoModel<CosmeticMotion>(key) {
            @Override
            protected String subtype() {
                return "cosmetic";
            }

            @Override
            public void handleAnimations(CosmeticMotion motion, long id, AnimationState<CosmeticMotion> state, float partialTick) {
                state.setData(DataTickets.TICK, motion.clock());
                super.handleAnimations(motion, id, state, partialTick);
            }
        });
    }

    static CosmeticModel of(ResourceLocation key) {
        return MODELS.computeIfAbsent(key, CosmeticModel::new);
    }

    RenderType renderType(CosmeticMotion motion) {
        return RenderType.entityCutoutNoCull(getTextureLocation(motion));
    }

    /** Draws at the origin of {@code pose}, y up, the front towards -z. */
    void draw(PoseStack pose, CosmeticMotion motion, MultiBufferSource buffers, int light, float partialTick) {
        RenderType type = renderType(motion);
        render(pose, motion, buffers, type, buffers.getBuffer(type), light, partialTick);
    }

    /** GeckoLib moves an object to the middle of its block; a cosmetic stands on its own origin. */
    @Override
    public void preRender(PoseStack pose, CosmeticMotion motion, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int light, int overlay, int colour) {
        super.preRender(pose, motion, model, buffers, buffer, isReRender, partialTick, light, overlay, colour);
        pose.translate(-0.5F, -0.51F, -0.5F);
    }
}
