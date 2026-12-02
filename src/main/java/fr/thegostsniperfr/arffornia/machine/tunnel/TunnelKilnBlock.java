package fr.thegostsniperfr.arffornia.machine.tunnel;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.LineShape;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * The formed Tunnel Kiln (a test machine of spec 022): a straight tunnel of 3 to 24 segments between its entry and its
 * exit. Its definition must be an {@code arffornia:line} of at most {@link TunnelKilnBlockEntity#MAX_SEGMENTS}.
 */
public class TunnelKilnBlock extends MultiblockMasterBlock {
    public static final MapCodec<TunnelKilnBlock> CODEC = simpleCodec(TunnelKilnBlock::new);

    public TunnelKilnBlock(Properties properties) {
        super(properties);
    }

    public TunnelKilnBlock() {
        this(Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.5F, 6.0F).sound(SoundType.DEEPSLATE_BRICKS)
                .noOcclusion().pushReaction(PushReaction.BLOCK).lightLevel(state -> 7));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public void checkShape(MultiblockShape shape) {
        if (!(shape instanceof LineShape line)) {
            throw new IllegalArgumentException("the Tunnel Kiln needs an arffornia:line shape");
        }
        if (line.segments().min() < TunnelKilnBlockEntity.MIN_SEGMENTS || line.segments().max() > TunnelKilnBlockEntity.MAX_SEGMENTS) {
            throw new IllegalArgumentException("the Tunnel Kiln takes " + TunnelKilnBlockEntity.MIN_SEGMENTS + " to "
                    + TunnelKilnBlockEntity.MAX_SEGMENTS + " segments, got " + line.segments().min() + " to " + line.segments().max());
        }
    }

    /** Flames along the tunnel floor while it fires. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof TunnelKilnBlockEntity kiln) || !kiln.moving() || kiln.segments() < 1) {
            return;
        }
        Direction along = state.getValue(FACING).getOpposite();
        BlockPos spot = pos.relative(along, 1 + random.nextInt(kiln.segments()));
        level.addParticle(ParticleTypes.SMALL_FLAME, spot.getX() + 0.2 + random.nextDouble() * 0.6, spot.getY() + 0.1,
                spot.getZ() + 0.2 + random.nextDouble() * 0.6, 0.0, 0.01, 0.0);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TunnelKilnBlockEntity(pos, state);
    }
}
