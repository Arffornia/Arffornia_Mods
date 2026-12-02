package fr.thegostsniperfr.arffornia.machine.accelerator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * An accelerator pylon (spec 022): three blocks high (base, mast, head), placed and broken as one. Only the head has a
 * block entity, and it never ticks; the beam runs through the head. The tier sets the sharpest bend the beam may take
 * there. Pistons and other movers cannot push it (research rule R7).
 */
public class PylonBlock extends BaseEntityBlock {
    public static final MapCodec<PylonBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.fieldOf("max_bend").forGetter(PylonBlock::maxBend),
            propertiesCodec()
    ).apply(instance, PylonBlock::new));

    public enum Part implements StringRepresentable {
        BASE, MAST, HEAD;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        int height() {
            return ordinal();
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final VoxelShape BASE_SHAPE = Block.box(2, 0, 2, 14, 16, 14);
    private static final VoxelShape MAST_SHAPE = Block.box(5, 0, 5, 11, 16, 11);
    private static final VoxelShape HEAD_SHAPE = Block.box(3, 0, 3, 13, 14, 13);

    private final int maxBend;

    public PylonBlock(int maxBend, Properties properties) {
        super(properties);
        this.maxBend = maxBend;
        registerDefaultState(stateDefinition.any().setValue(PART, Part.BASE));
    }

    /** The sharpest bend, in degrees, a beam may take at this pylon: Mk1 45, Mk2 60, Mk3 90. */
    public int maxBend() {
        return maxBend;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    /** Where the head of the pylon that the block at {@code pos} belongs to stands: the beam's node. */
    public static BlockPos headOf(BlockState state, BlockPos pos) {
        return pos.above(Part.HEAD.height() - state.getValue(PART).height());
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() + 2 >= level.getMaxBuildHeight()) {
            return null;
        }
        for (int up = 1; up <= 2; up++) {
            if (!level.getBlockState(pos.above(up)).canBeReplaced(context)) {
                return null;
            }
        }
        return MachineProgressions.canPlace(context) ? defaultBlockState() : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) {
            return;
        }
        level.setBlock(pos.above(), state.setValue(PART, Part.MAST), Block.UPDATE_ALL);
        level.setBlock(pos.above(2), state.setValue(PART, Part.HEAD), Block.UPDATE_ALL);
        if (placer instanceof ServerPlayer player && level.getBlockEntity(pos.above(2)) instanceof PylonBlockEntity pylon) {
            pylon.linkToProgression(Progressions.activeProgressionOf(player));
        }
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(PART)) {
            case BASE -> BASE_SHAPE;
            case MAST -> MAST_SHAPE;
            case HEAD -> HEAD_SHAPE;
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == Part.HEAD ? new PylonBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(headOf(state, pos)) instanceof PylonBlockEntity pylon) {
            player.displayClientMessage(pylon.statusLine(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /**
     * Whichever block of the pylon goes first takes the other two with it, without drops, so a pylon drops once. The
     * head tells its ring it is gone, whether the ring's Injector is loaded or not.
     */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (state.getValue(PART) == Part.HEAD && level instanceof ServerLevel serverLevel) {
                AcceleratorRings.get(serverLevel).pylonRemoved(serverLevel, pos);
            }
            BlockPos base = pos.below(state.getValue(PART).height());
            for (Part part : Part.values()) {
                BlockPos other = base.above(part.height());
                if (!other.equals(pos) && level.getBlockState(other).is(this) && level.getBlockState(other).getValue(PART) == part) {
                    level.setBlock(other, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
