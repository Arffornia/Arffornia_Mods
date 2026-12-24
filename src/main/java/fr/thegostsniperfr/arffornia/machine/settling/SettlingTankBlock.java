package fr.thegostsniperfr.arffornia.machine.settling;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.CuboidShape;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * The formed Settling Tank (a test machine of spec 022): a hollow box of tank casing whose interior holds one fluid.
 * Its definition must be a hollow {@code arffornia:cuboid} no larger than {@link SettlingTankBlockEntity#MAX_SIZE}.
 */
public class SettlingTankBlock extends MultiblockMasterBlock {
    public static final MapCodec<SettlingTankBlock> CODEC = simpleCodec(SettlingTankBlock::new);

    public SettlingTankBlock(Properties properties) {
        super(properties);
    }

    public SettlingTankBlock() {
        this(Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.COPPER)
                .noOcclusion().pushReaction(PushReaction.BLOCK));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public void checkShape(MultiblockShape shape) {
        if (!(shape instanceof CuboidShape cuboid) || cuboid.interior() != CuboidShape.Interior.HOLLOW) {
            throw new IllegalArgumentException("the Settling Tank needs a hollow arffornia:cuboid shape");
        }
        if (!cuboid.max().fits(SettlingTankBlockEntity.MAX_SIZE)) {
            throw new IllegalArgumentException("the Settling Tank is capped at " + SettlingTankBlockEntity.MAX_SIZE + ", got " + cuboid.max());
        }
    }

    /** Lava left in it settles out slag. */
    @Override
    public boolean worksWithoutRecipes() {
        return true;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SettlingTankBlockEntity(pos, state);
    }
}
