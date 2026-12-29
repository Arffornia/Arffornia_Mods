package fr.thegostsniperfr.arffornia.client.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.WeakHashMap;

/** The hat on the head part, so it takes every pose of the head: sneaking, swimming, gliding, asleep. Never drawn in first person, as the body is not. */
final class HatLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    static final double FARTHEST = 48;
    /** The neck, which is the origin of the head part, in the hat models' own height. */
    private static final float NECK = 24 / 16F;

    private record Worn(ResourceLocation key, CosmeticMotion motion) {
    }

    private final Map<AbstractClientPlayer, Worn> worn = new WeakHashMap<>();

    HatLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float age, float headYaw, float headPitch) {
        WornCosmetics.hat(player).filter(key -> CosmeticClient.isNear(player.position(), FARTHEST)).ifPresent(key -> {
            Worn hat = worn.compute(player, (wearer, last) -> last != null && last.key.equals(key) ? last : new Worn(key, new CosmeticMotion(key, () -> 0)));
            pose.pushPose();
            getParentModel().head.translateAndRotate(pose);
            pose.scale(-1, -1, 1);
            pose.translate(0, -NECK, 0);
            CosmeticModel.of(key).draw(pose, hat.motion, buffers, light, partialTick);
            pose.popPose();
        });
    }
}
