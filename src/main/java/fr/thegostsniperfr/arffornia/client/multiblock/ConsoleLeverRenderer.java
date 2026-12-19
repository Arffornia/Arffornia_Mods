package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ConsoleLever;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Draws the console's launch lever, which the controller's block model leaves out, swung to
 * {@link SpaceElevatorBlockEntity#leverLean}. The model's quads are read once per resource reload; each frame only
 * pushes about a dozen quads into the batched solid block sheet.
 */
final class ConsoleLeverRenderer {
    static final ModelResourceLocation MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "block/space_elevator_console_lever"));
    /** The lever's pivot in the model (Arffornia_Assets space_elevator_console.mjs, turned to block px, front north). */
    private static final float PIVOT_X = 14 / 16F;
    private static final float PIVOT_Y = 5.75F / 16F;
    private static final float PIVOT_Z = 9 / 16F;

    /** Render thread only. */
    private static final PoseStack LEVER_POSE = new PoseStack();
    private static final Quaternionf TURN = new Quaternionf();
    private static final float[] FULL_BRIGHTNESS = {1, 1, 1, 1};
    private static final int[] LIGHT = new int[4];
    private static BakedModel cachedModel;
    private static final List<BakedQuad> QUADS = new ArrayList<>();

    private ConsoleLeverRenderer() {
    }

    static void render(SpaceElevatorBlockEntity elevator, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (elevator.getLevel() == null) {
            return;
        }
        // the model holds the lever at rest; a vanilla x rotation of -lean leans it towards the front (north)
        draw(pose, buffers.getBuffer(Sheets.solidBlockSheet()), elevator.facing(),
                ConsoleLever.REST_DEGREES - elevator.leverLean(partialTick), light);
    }

    /** The lever at rest, for the kit's placement ghost, which has no block entity. */
    static void drawAtRest(PoseStack pose, VertexConsumer consumer, Direction facing, int light) {
        draw(pose, consumer, facing, 0, light);
    }

    /**
     * Works on its own pose copy and arrays rather than push/pop, new quaternions and the short putBulkData (which
     * allocates two arrays per quad); vanilla still allocates its normal vectors inside putBulkData.
     */
    private static void draw(PoseStack pose, VertexConsumer consumer, Direction facing, float swing, int light) {
        PoseStack.Pose lever = LEVER_POSE.last();
        lever.pose().set(pose.last().pose());
        lever.normal().set(pose.last().normal());
        LEVER_POSE.translate(0.5F, 0, 0.5F);
        LEVER_POSE.mulPose(TURN.rotationY((float) Math.toRadians(180 - facing.toYRot())));
        LEVER_POSE.translate(-0.5F, 0, -0.5F);
        if (swing != 0) {
            LEVER_POSE.translate(PIVOT_X, PIVOT_Y, PIVOT_Z);
            LEVER_POSE.mulPose(TURN.rotationX((float) Math.toRadians(swing)));
            LEVER_POSE.translate(-PIVOT_X, -PIVOT_Y, -PIVOT_Z);
        }
        Arrays.fill(LIGHT, light);
        for (BakedQuad quad : quads()) {
            consumer.putBulkData(lever, quad, FULL_BRIGHTNESS, 1, 1, 1, 1, LIGHT, OverlayTexture.NO_OVERLAY, false);
        }
    }

    private static List<BakedQuad> quads() {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(MODEL);
        if (model != cachedModel) {
            cachedModel = model;
            QUADS.clear();
            RandomSource random = RandomSource.create();
            for (Direction side : Direction.values()) {
                random.setSeed(42L);
                QUADS.addAll(model.getQuads(null, side, random, ModelData.EMPTY, null));
            }
            random.setSeed(42L);
            QUADS.addAll(model.getQuads(null, null, random, ModelData.EMPTY, null));
        }
        return QUADS;
    }
}
