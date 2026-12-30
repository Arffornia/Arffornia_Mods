package fr.thegostsniperfr.arffornia.machine.smelter;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.particle.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** The formed Smelter: a 3x3x3 coal-fired kiln (Arffornia_Assets {@code smelter_beehive_s3}) that runs {@code arffornia:machine} recipes whose machine is {@code arffornia:smelter}. */
public class SmelterBlock extends MultiblockMasterBlock {
    public static final MapCodec<SmelterBlock> CODEC = simpleCodec(SmelterBlock::new);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final int PUFF_TICKS = 2;
    public static final double PUFF_SPEED = 0.085;
    private static final VoxelShape HEARTH = Block.box(0, 0, 0, 16, 3, 16);

    public SmelterBlock(Properties properties) {
        super(properties);
    }

    public SmelterBlock() {
        this(Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.STONE)
                .noOcclusion().dynamicShape().pushReaction(PushReaction.BLOCK).lightLevel(state -> state.getValue(LIT) ? 13 : 0));
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    public Set<PortKind> modelledPorts() {
        return Set.of(PortKind.ITEM_INPUT, PortKind.ITEM_OUTPUT, PortKind.FIREBOX);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    /** The model's hearth slab is all that fills the footprint: the kiln stands half a block inside its walls. */
    @Override
    protected VoxelShape supportShape(int layer) {
        return layer == 0 ? HEARTH : Shapes.empty();
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** The smoke does not wait for {@link #animateTick}, which reaches a block about once a second at 12 blocks and never past 32. */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() ? super.getTicker(level, state, type) : (tickLevel, pos, tickState, blockEntity) -> {
            if (tickLevel.getGameTime() % PUFF_TICKS == 0 && blockEntity instanceof MultiblockMachineBlockEntity machine && machine.burning()) {
                puff(tickLevel, machine.modelPoint(17, 48.5, -17));
            }
        };
    }

    private static void puff(Level level, Vec3 chimney) {
        RandomSource random = level.getRandom();
        level.addAlwaysVisibleParticle(ModParticles.SMELTER_SMOKE.get(), true, chimney.x + random.nextGaussian() * 0.08, chimney.y - 0.15,
                chimney.z + random.nextGaussian() * 0.08, 0.0, PUFF_SPEED + random.nextDouble() * 0.008, 0.0);
    }

    /** Sparks between the bars of the firebox while the fire burns. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine) || !machine.burning()) {
            return;
        }
        if (random.nextInt(4) == 0) {
            Vec3 mouth = machine.modelPoint((random.nextDouble() - 0.5) * 8, 8, 21);
            level.addParticle(ParticleTypes.SMALL_FLAME, mouth.x, mouth.y, mouth.z, 0.0, 0.01, 0.0);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SmelterBlockEntity(pos, state);
    }
}
