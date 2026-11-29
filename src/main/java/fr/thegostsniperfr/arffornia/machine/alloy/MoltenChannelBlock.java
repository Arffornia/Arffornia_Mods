package fr.thegostsniperfr.arffornia.machine.alloy;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A refractory trough that carries molten metal from a kiln to the Alloy Furnace crucible. Placed, it is always empty;
 * {@link #MOLTEN} is only drawn by the formed furnace while it works.
 */
public class MoltenChannelBlock extends Block {
    public static final MapCodec<MoltenChannelBlock> CODEC = simpleCodec(MoltenChannelBlock::new);
    public static final BooleanProperty MOLTEN = BooleanProperty.create("molten");
    private static final VoxelShape SHAPE = Shapes.join(Block.box(0, 0, 0, 16, 8, 16), Block.box(3, 3, 3, 13, 8, 13), BooleanOp.ONLY_FIRST);

    public MoltenChannelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(MOLTEN, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MOLTEN);
    }
}
