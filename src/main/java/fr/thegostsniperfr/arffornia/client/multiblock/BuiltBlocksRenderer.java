package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.thegostsniperfr.arffornia.machine.alloy.MoltenChannelBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Draws a formed structure whose shape varies as the blocks it was built from, since no single model fits every size.
 * Molten channels are drawn full and glowing while the machine works. Each part's block is drawn every frame, which is
 * fine for test machines of a few dozen blocks; a showpiece gets a baked model instead (spec 022).
 */
public class BuiltBlocksRenderer<T extends MultiblockMachineBlockEntity> implements BlockEntityRenderer<T> {
    @Override
    public void render(T machine, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        Level level = machine.getLevel();
        if (level == null || machine.parts().isEmpty()) {
            return;
        }
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        BlockPos origin = machine.getBlockPos();
        draw(dispatcher, poseStack, buffers, level, origin, origin, machine.original(), machine.working());
        for (BlockPos pos : machine.parts()) {
            if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && !part.original().isAir()) {
                draw(dispatcher, poseStack, buffers, level, origin, pos, part.original(), machine.working());
            }
        }
    }

    private static void draw(BlockRenderDispatcher dispatcher, PoseStack poseStack, MultiBufferSource buffers, Level level,
                             BlockPos origin, BlockPos pos, BlockState state, boolean working) {
        int light = LevelRenderer.getLightColor(level, pos);
        if (state.getBlock() instanceof MoltenChannelBlock && working) {
            state = state.setValue(MoltenChannelBlock.MOLTEN, true);
            light = LightTexture.FULL_BRIGHT;
        }
        poseStack.pushPose();
        poseStack.translate(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
        dispatcher.renderSingleBlock(state, poseStack, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(T machine) {
        return machine.bounds();
    }

    @Override
    public boolean shouldRenderOffScreen(T machine) {
        return true;
    }
}
