package fr.thegostsniperfr.arffornia.machine.assembler;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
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

/**
 * The formed Assembler (spec 028): runs {@code arffornia:machine} recipes whose machine is {@code arffornia:assembler}.
 * Until its model exists (Arffornia_Assets#26) it is drawn as the blocks it was built from.
 */
public class AssemblerBlock extends MultiblockMasterBlock {
    public static final MapCodec<AssemblerBlock> CODEC = simpleCodec(AssemblerBlock::new);

    public AssemblerBlock(Properties properties) {
        super(properties);
    }

    public AssemblerBlock() {
        this(Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL)
                .noOcclusion().pushReaction(PushReaction.BLOCK));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** Smoke from a firebox while it works, so a coal-fired Assembler shows it burns. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine) || !machine.working() || random.nextInt(2) != 0) {
            return;
        }
        for (BlockPos part : machine.parts()) {
            if (level.getBlockEntity(part) instanceof MultiblockPartBlockEntity firebox && firebox.original().is(ModBlocks.FIREBOX.get())) {
                level.addParticle(ParticleTypes.SMOKE, part.getX() + 0.5 + random.nextGaussian() * 0.1, part.getY() + 1.05,
                        part.getZ() + 0.5 + random.nextGaussian() * 0.1, 0.0, 0.05, 0.0);
            }
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AssemblerBlockEntity(pos, state);
    }
}
