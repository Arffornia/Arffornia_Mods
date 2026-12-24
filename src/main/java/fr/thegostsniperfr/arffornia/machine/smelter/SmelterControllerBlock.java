package fr.thegostsniperfr.arffornia.machine.smelter;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** The controller with a small kiln in its window. */
public class SmelterControllerBlock extends ControllerBlock {
    public static final MapCodec<SmelterControllerBlock> CODEC = simpleCodec(SmelterControllerBlock::new);

    /** The kiln of the window burns. Always so in the world, where it shows what the block makes; only a formed Alloy Furnace draws it cold. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public SmelterControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, true));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }
}
