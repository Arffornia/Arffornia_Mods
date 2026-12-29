package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.thegostsniperfr.arffornia.client.gui.LiveLevel;
import fr.thegostsniperfr.arffornia.machine.alloy.MoltenChannelBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Draws a formed structure whose shape varies as the blocks it was built from, since no single model fits every size.
 * Each part shows whether the machine works or burns ({@link MultiblockMachineBlockEntity#lookOf}), and passes from one look to the other
 * softly ({@link LiveLevel}). Each part's block is drawn without the
 * sides its neighbours cover, joined like it was before the structure formed; a showpiece gets a baked model instead (spec 022).
 * The blocks change with the game's ticks only, so they are worked out at most once a tick, and less often from afar.
 */
public class BuiltBlocksRenderer<T extends MultiblockMachineBlockEntity> implements BlockEntityRenderer<T> {
    private static final int REFRESH_TICKS = 20;
    private static final int MILLIS_PER_TICK = 50;

    private record Piece(BlockPos pos, BlockState state, ModelData data, Set<Direction> covered) {
    }

    private record Built(long at, List<Piece> pieces) {
    }

    private record Levels(LiveLevel work, LiveLevel fire) {
    }

    private final Map<T, Built> built = new WeakHashMap<>();
    private final Map<T, Levels> levels = new WeakHashMap<>();
    private final MachineRecordings<T> recordings = new MachineRecordings<>();

    @Override
    public void render(T machine, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        Level level = machine.getLevel();
        if (level == null || machine.parts().isEmpty()) {
            return;
        }
        if (!MachineRecordings.isInTheWorld(machine)) {
            blocks(machine, level, poseStack, buffers);
            contents(machine, level, partialTick, poseStack, buffers);
            return;
        }
        int ticks = MachineRecordings.redrawTicks(machine);
        if (ticks == MachineDetail.LIVE) {
            recordings.draw(machine, 1, poseStack, buffers, (pose, mesh) -> blocks(machine, level, pose, mesh));
            contents(machine, level, partialTick, poseStack, buffers);
        } else {
            recordings.draw(machine, ticks, poseStack, buffers, (pose, mesh) -> {
                blocks(machine, level, pose, mesh);
                contents(machine, level, partialTick, pose, mesh);
            });
        }
    }

    /** What shows inside the blocks, moving every frame for a player beside it. */
    protected void contents(T machine, Level level, float partialTick, PoseStack poseStack, MultiBufferSource buffers) {
    }

    private void blocks(T machine, Level level, PoseStack poseStack, MultiBufferSource buffers) {
        float work = work(machine, level);
        float fire = levels(machine).fire().update(machine.burning(), level.getGameTime() * MILLIS_PER_TICK);
        for (Piece piece : pieces(machine, level)) {
            BlockState cold = MultiblockMachineBlockEntity.lookOf(piece.state(), false);
            BlockState hot = MultiblockMachineBlockEntity.lookOf(piece.state(), true);
            float lit = cold == hot ? 0 : machine.litLevel(piece.state(), work, fire);
            if (lit < 1) {
                draw(poseStack, buffers, level, machine.getBlockPos(), piece, cold, 1);
            }
            if (lit > 0) {
                draw(poseStack, buffers, level, machine.getBlockPos(), piece, hot, lit);
            }
        }
    }

    private Levels levels(T machine) {
        return levels.computeIfAbsent(machine, key -> new Levels(new LiveLevel(), new LiveLevel()));
    }

    /** How much of the machine's work shows, from 0 stopped to 1 at work. */
    protected float work(T machine, Level level) {
        return levels(machine).work().update(machine.working(), level.getGameTime() * MILLIS_PER_TICK);
    }

    private List<Piece> pieces(T machine, Level level) {
        long now = level.getGameTime();
        Built known = built.get(machine);
        if (known == null || now - known.at() >= REFRESH_TICKS || now < known.at()) {
            known = new Built(now, look(machine, level));
            if (hasEveryPart(machine, level)) {
                built.put(machine, known);
            }
        }
        return known.pieces();
    }

    /** Parts can reach the client after their master; a look made without them is not kept. */
    private static boolean hasEveryPart(MultiblockMachineBlockEntity machine, Level level) {
        return machine.parts().stream().map(level::getBlockEntity)
                .allMatch(entity -> entity instanceof MultiblockPartBlockEntity part ? !part.original().isAir() : entity != null);
    }

    private static List<Piece> look(MultiblockMachineBlockEntity machine, Level level) {
        Map<BlockPos, BlockState> originals = new HashMap<>();
        originals.put(machine.getBlockPos(), machine.original());
        for (BlockPos pos : machine.parts()) {
            if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && !part.original().isAir()) {
                originals.put(pos, part.original());
            }
        }
        BuiltBlocksView view = new BuiltBlocksView(level, originals);
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        return originals.entrySet().stream().map(entry -> {
            BlockPos pos = entry.getKey();
            BlockState state = entry.getValue();
            Set<Direction> covered = EnumSet.noneOf(Direction.class);
            for (Direction side : Direction.values()) {
                if (!Block.shouldRenderFace(state, view, pos, side, pos.relative(side))) {
                    covered.add(side);
                }
            }
            return new Piece(pos, state, dispatcher.getBlockModel(state).getModelData(view, pos, state, ModelData.EMPTY), covered);
        }).toList();
    }

    /**
     * Under {@code alpha} 1 the block is laid see-through over its other look, whose faces are the same ones: in the sheet that has
     * its own buffer and is drawn after the solid blocks, or another machine's renderer would push it out before what it lies on.
     */
    private static void draw(PoseStack poseStack, MultiBufferSource buffers, Level level, BlockPos origin, Piece piece, BlockState state, float alpha) {
        BlockPos pos = piece.pos();
        boolean isMolten = state.getBlock() instanceof MoltenChannelBlock && state.getValue(MoltenChannelBlock.MOLTEN);
        int light = isMolten ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(level, pos);
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        poseStack.pushPose();
        poseStack.translate(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
        if (state.getRenderShape() == RenderShape.MODEL) {
            BakedModel model = new Uncovered(dispatcher.getBlockModel(state), piece.covered());
            for (RenderType layer : model.getRenderTypes(state, RandomSource.create(state.getSeed(pos)), piece.data())) {
                VertexConsumer buffer = alpha < 1
                        ? new GhostVertexConsumer(buffers.getBuffer(Sheets.translucentCullBlockSheet()), alpha)
                        : buffers.getBuffer(RenderTypeHelper.getEntityRenderType(layer, false));
                dispatcher.getModelRenderer().renderModel(poseStack.last(), buffer,
                        state, model, 1, 1, 1, light, OverlayTexture.NO_OVERLAY, piece.data(), layer);
            }
        } else {
            dispatcher.renderSingleBlock(state, poseStack, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        }
        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(T machine) {
        return machine.bounds();
    }

    @Override
    public boolean shouldRender(T machine, Vec3 camera) {
        return MachineDetail.isInView(machine.bounds(), camera);
    }

    @Override
    public boolean shouldRenderOffScreen(T machine) {
        return true;
    }

    private static final class Uncovered extends BakedModelWrapper<BakedModel> {
        private final Set<Direction> covered;

        private Uncovered(BakedModel model, Set<Direction> covered) {
            super(model);
            this.covered = covered;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
                                        @Nullable RenderType layer) {
            return side != null && covered.contains(side) ? List.of() : super.getQuads(state, side, random, data, layer);
        }
    }
}
