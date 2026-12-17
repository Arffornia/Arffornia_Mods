package fr.thegostsniperfr.arffornia.client.screen.cutaway;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.client.multiblock.MultiblockMachineRenderer;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtil;

import java.util.Map;

/**
 * SPIKE: the world renderer of a formed machine, drawn into a GUI pose with a cut plane. Vertices in front of the cut
 * (model +z, the machine's front) are pressed flat onto it, so the casing reads as sliced; quads wholly in front are
 * dropped. The pose of a few bones is copied during the same render pass, because GeckoLib's bones belong to the shared
 * baked model and the next world render overwrites them.
 */
final class CutawayRenderer extends MultiblockMachineRenderer {
    /** Unit: blocks, the space GeckoLib bakes vertices in. Above the model's front (23.8 px) nothing is cut. */
    static final float NO_CUT = 1.6F;
    private static final float PRESS = 0.004F;

    private final Map<String, Matrix4f> bonePoses;
    private final Vector4f scratch = new Vector4f();
    float cutZ = NO_CUT;

    CutawayRenderer(ResourceLocation model, Map<String, Matrix4f> bonePoses) {
        super(model);
        this.bonePoses = bonePoses;
    }

    /** The screen sets the whole pose; the world placement would offset the model by the master's place in the structure. */
    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
    }

    @Override
    public void renderRecursively(PoseStack poseStack, MultiblockMachineBlockEntity machine, GeoBone bone, RenderType renderType,
                                  MultiBufferSource buffers, VertexConsumer buffer, boolean isReRender, float partialTick,
                                  int packedLight, int packedOverlay, int colour) {
        Matrix4f pose = isReRender ? null : bonePoses.get(bone.getName());
        if (pose != null) {
            poseStack.pushPose();
            RenderUtil.prepMatrixForBone(poseStack, bone);
            pose.set(poseStack.last().pose());
            poseStack.popPose();
        }
        super.renderRecursively(poseStack, machine, bone, renderType, buffers, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
    }

    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f pose, Vector3f normal, VertexConsumer buffer, int packedLight,
                                     int packedOverlay, int colour) {
        GeoVertex[] vertices = quad.vertices();
        if (cutZ < NO_CUT) {
            boolean inFront = true;
            for (GeoVertex vertex : vertices) {
                inFront &= vertex.position().z() > cutZ + 1.0E-4F;
            }
            if (inFront) {
                return;
            }
        }
        for (GeoVertex vertex : vertices) {
            Vector3f position = vertex.position();
            float z = position.z();
            if (z > cutZ) {
                // pressed, not clamped: nested cubes keep their order on the cut face instead of z-fighting
                z = cutZ + (z - cutZ) * PRESS;
            }
            pose.transform(position.x(), position.y(), z, 1.0F, scratch);
            buffer.addVertex(scratch.x(), scratch.y(), scratch.z(), colour, vertex.texU(), vertex.texV(), packedOverlay, packedLight,
                    normal.x(), normal.y(), normal.z());
        }
    }
}
