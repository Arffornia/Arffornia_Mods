package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

import java.util.List;
import java.util.Map;

/**
 * The Assembler's model with the real items of its craft on the line: the bones {@code item_slot_0} and {@code item_slot_1}
 * carry what goes in, {@code item_slot_2} the part it makes, {@code item_out} what waits in the output slot. An energy
 * port in the firebox's place is drawn as the block it is.
 */
public class AssemblerRenderer extends MultiblockMachineRenderer {
    private static final String RESULT = "item_slot_2";
    private static final String OUTPUT = "item_out";
    /** Below this height (px) the result is in the exit, where the output lies. */
    private static final float RAIL = 16.0F;
    /** The block of the drive, a corner at the back of the structure (px of the model). */
    private static final double DRIVE_X = -32;
    private static final double DRIVE_Z = -8;
    private static final float HIDDEN = 0.05F;
    /** An item is as wide as a stop of the line lets it be, and a block no thicker than the tools' stroke leaves room for. */
    private static final float ITEM_SCALE = 0.5F;
    private static final float BLOCK_SCALE = 0.75F;
    private static final float BLOCK_THICKNESS = 0.25F;

    private final Map<String, Shown> shown = Map.of("item_slot_0", new Shown(), "item_slot_1", new Shown(), RESULT, new Shown(), OUTPUT, new Shown());
    private final PoseStack itemPose = new PoseStack();
    private boolean resultInTheExit;

    /** Where a bone of the line stood in the frame being drawn, and what it carries. */
    private static final class Shown {
        private final Matrix4f pose = new Matrix4f();
        private final Matrix3f normal = new Matrix3f();
        private ItemStack stack = ItemStack.EMPTY;
    }

    public AssemblerRenderer() {
        super(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "assembler"));
    }

    @Override
    public void render(MultiblockMachineBlockEntity machine, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        Level level = machine.getLevel();
        if (level == null || machine.parts().isEmpty()) {
            return;
        }
        resultInTheExit = false;
        super.render(machine, partialTick, poseStack, buffers, packedLight, packedOverlay);
        shown.forEach((bone, item) -> {
            boolean output = bone.equals(OUTPUT);
            if (!item.stack.isEmpty() && !(output && resultInTheExit)) {
                draw(item, output, level, machine.mirrored(), buffers, packedLight);
            }
            item.stack = ItemStack.EMPTY;
        });
        if (machine.fireboxes() == 0) {
            drawEnergyPort(machine, level, poseStack, buffers);
        }
    }

    /** The items wait until the model is drawn: another render type in between would close the buffer it fills. */
    @Override
    public void renderRecursively(PoseStack poseStack, MultiblockMachineBlockEntity machine, GeoBone bone, RenderType renderType, MultiBufferSource buffers,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        if (!isReRender && machine instanceof AssemblerBlockEntity assembler) {
            ItemStack stack = on(bone.getName(), assembler);
            if (!stack.isEmpty() && bone.getScaleX() > HIDDEN) {
                poseStack.pushPose();
                RenderUtil.prepMatrixForBone(poseStack, bone);
                RenderUtil.translateToPivotPoint(poseStack, bone);
                Shown item = shown.get(bone.getName());
                item.pose.set(poseStack.last().pose());
                item.normal.set(poseStack.last().normal());
                item.stack = stack;
                poseStack.popPose();
                resultInTheExit |= bone.getName().equals(RESULT) && bone.getPivotY() + bone.getPosY() < RAIL;
            }
        }
        super.renderRecursively(poseStack, machine, bone, renderType, buffers, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
    }

    private static ItemStack on(String bone, AssemblerBlockEntity machine) {
        List<ItemStack> inputs = machine.shownInputs();
        return switch (bone) {
            case "item_slot_0" -> inputs.isEmpty() ? ItemStack.EMPTY : inputs.getFirst();
            case "item_slot_1" -> inputs.isEmpty() ? ItemStack.EMPTY : inputs.getLast();
            case RESULT -> machine.shownResult();
            case OUTPUT -> machine.shownOutput();
            default -> ItemStack.EMPTY;
        };
    }

    /** Lying on the line, or standing in the exit as the part that just came down it. */
    private void draw(Shown item, boolean output, Level level, boolean mirrored, MultiBufferSource buffers, int light) {
        PoseStack poseStack = itemPose;
        poseStack.last().pose().set(item.pose);
        poseStack.last().normal().set(item.normal);
        if (mirrored) {
            poseStack.scale(-1.0F, 1.0F, 1.0F);
        }
        ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
        boolean block = renderer.getModel(item.stack, level, null, 0).isGui3d();
        if (output) {
            // the bone is on the tray the item stands on; a block shows at half its size, and a flat item has an empty margin under it
            poseStack.translate(0, block ? BLOCK_SCALE / 4 : ITEM_SCALE * 0.3, 0);
            poseStack.mulPose(Axis.XP.rotationDegrees(90));
        }
        // the bone is at the foot of the item: half its thickness up, in blocks
        poseStack.translate(0, (block ? BLOCK_THICKNESS / 2 : ITEM_SCALE / 16) / 2, 0);
        poseStack.scale(block ? BLOCK_SCALE : ITEM_SCALE, block ? BLOCK_THICKNESS : ITEM_SCALE, block ? BLOCK_SCALE : ITEM_SCALE);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90));
        renderer.renderStatic(item.stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poseStack, buffers, level, 0);
    }

    private static void drawEnergyPort(MultiblockMachineBlockEntity machine, Level level, PoseStack poseStack, MultiBufferSource buffers) {
        BlockPos pos = BlockPos.containing(machine.modelPoint(DRIVE_X, 8, DRIVE_Z));
        if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.original().is(ModBlocks.ENERGY_INPUT_PORT.get())) {
            BlockPos master = machine.getBlockPos();
            poseStack.pushPose();
            poseStack.translate(pos.getX() - master.getX(), pos.getY() - master.getY(), pos.getZ() - master.getZ());
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(part.original().setValue(PortBlock.WORKING, machine.working()), poseStack, buffers,
                    LevelRenderer.getLightColor(level, pos), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poseStack.popPose();
        }
    }

    /** The chimneys stand one block above the structure. */
    @Override
    public AABB getRenderBoundingBox(MultiblockMachineBlockEntity machine) {
        return machine.bounds().expandTowards(0, 1, 0);
    }
}
