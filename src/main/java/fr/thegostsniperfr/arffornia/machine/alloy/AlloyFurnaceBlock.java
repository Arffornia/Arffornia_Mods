package fr.thegostsniperfr.arffornia.machine.alloy;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.List;

/**
 * The formed Alloy Furnace (a test machine of spec 022): its kilns, channels and crucible run {@code arffornia:machine}
 * recipes whose machine is {@code arffornia:alloy_furnace}. It is drawn as the blocks it was built from, the channels
 * filled with molten metal while it works.
 */
public class AlloyFurnaceBlock extends MultiblockMasterBlock {
    public static final MapCodec<AlloyFurnaceBlock> CODEC = simpleCodec(AlloyFurnaceBlock::new);

    public AlloyFurnaceBlock(Properties properties) {
        super(properties);
    }

    public AlloyFurnaceBlock() {
        this(Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.STONE)
                .noOcclusion().pushReaction(PushReaction.BLOCK).lightLevel(state -> 9));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** Heat over the crucible and lava sparks along one channel at a time while it works. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine) || !machine.working()) {
            return;
        }
        level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.5 + random.nextGaussian() * 0.1, pos.getY() + 1.05,
                pos.getZ() + 0.5 + random.nextGaussian() * 0.1, 0.0, 0.04, 0.0);
        List<BlockPos> parts = machine.parts();
        if (parts.isEmpty() || random.nextInt(3) != 0) {
            return;
        }
        BlockPos part = parts.get(random.nextInt(parts.size()));
        if (level.getBlockEntity(part) instanceof MultiblockPartBlockEntity channel && channel.original().getBlock() instanceof MoltenChannelBlock) {
            level.addParticle(ParticleTypes.LAVA, part.getX() + 0.5, part.getY() + 0.45, part.getZ() + 0.5, 0.0, 0.0, 0.0);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AlloyFurnaceBlockEntity(pos, state);
    }
}
