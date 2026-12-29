package fr.thegostsniperfr.arffornia.client.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The pets of the players around, drawn by this client alone: no entity, so nothing to hit, push or feed. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class Pets {
    private static final double FARTHEST = 32;
    /** What a pet climbs in one step, and how deep it looks for the floor. */
    private static final double CLIMB = 1.1, DROP = 4;
    private static final RenderType SHADOW = RenderType.entityShadow(ResourceLocation.withDefaultNamespace("textures/misc/shadow.png"));
    private static final float SHADOW_RADIUS = 0.4F;
    private static final Map<UUID, Pet> PETS = new HashMap<>();
    private static ClientLevel world;

    private record Pet(ResourceLocation key, PetSteps steps, CosmeticMotion motion) {
        static Pet of(ResourceLocation key) {
            PetSteps steps = new PetSteps();
            return new Pet(key, steps, new CosmeticMotion(key, steps::speed));
        }
    }

    private Pets() {
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != world) {
            PETS.clear();
            world = level;
        }
        if (level == null || mc.isPaused()) {
            return;
        }
        PETS.keySet().removeIf(owner -> level.getPlayerByUUID(owner) == null);
        for (Player owner : level.players()) {
            ResourceLocation key = WornCosmetics.pet(owner).filter(worn -> CosmeticClient.isNear(owner.position(), FARTHEST)).orElse(null);
            if (key == null) {
                PETS.remove(owner.getUUID());
                continue;
            }
            Pet pet = PETS.compute(owner.getUUID(), (id, last) -> last != null && last.key.equals(key) ? last : Pet.of(key));
            if (canFollow(owner) && !isHighUp(level, owner)) {
                pet.steps.tick(owner.position(), owner.getYRot(), (x, y, z) -> floor(level, x, y, z));
            } else {
                pet.steps.putAway();
            }
        }
    }

    private static boolean canFollow(Player owner) {
        return owner.isAlive() && !owner.isPassenger() && !owner.isFallFlying() && !owner.getAbilities().flying && !owner.isInWater() && !owner.isInLava();
    }

    /** The server does not say that another player flies, only where they are. */
    private static boolean isHighUp(ClientLevel level, Player owner) {
        return !owner.onGround() && level.noCollision(owner, owner.getBoundingBox().expandTowards(0, -DROP, 0));
    }

    private static double floor(ClientLevel level, double x, double y, double z) {
        BlockHitResult hit = level.clip(new ClipContext(new Vec3(x, y + CLIMB, z), new Vec3(x, y - DROP, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? Double.NaN : hit.getLocation().y;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || PETS.isEmpty() || world == null || TutorialCamera.active()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        for (Pet pet : PETS.values()) {
            Vec3 at = pet.steps.position(partialTick);
            if (!pet.steps.isOut() || !event.getFrustum().isVisible(AABB.ofSize(at.add(0, 0.5, 0), 1.5, 1.5, 1.5))) {
                continue;
            }
            float size = pet.steps.size(partialTick);
            PoseStack pose = new PoseStack();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            if (Minecraft.getInstance().options.entityShadows().get()) {
                drawShadow(pose.last(), buffers.getBuffer(SHADOW), size * SHADOW_RADIUS);
                buffers.endBatch(SHADOW);
            }
            pose.mulPose(Axis.YP.rotationDegrees(180 - pet.steps.yaw(partialTick)));
            pose.scale(size, size, size);
            CosmeticModel model = CosmeticModel.of(pet.key);
            model.draw(pose, pet.motion, buffers, LevelRenderer.getLightColor(world, BlockPos.containing(at.x, at.y + 0.5, at.z)), partialTick);
            buffers.endBatch(model.renderType(pet.motion));
        }
    }

    /** The game's own shadow is for entities only. */
    private static void drawShadow(PoseStack.Pose pose, VertexConsumer buffer, float radius) {
        for (int[] corner : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
            buffer.addVertex(pose, (corner[0] * 2 - 1) * radius, 0.02F, (corner[1] * 2 - 1) * radius)
                    .setColor(1, 1, 1, 0.5F).setUv(corner[0], corner[1]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        }
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        PETS.clear();
    }
}
