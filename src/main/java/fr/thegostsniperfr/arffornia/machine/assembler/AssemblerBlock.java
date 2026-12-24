package fr.thegostsniperfr.arffornia.machine.assembler;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Set;

/**
 * The formed Assembler (spec 028): runs {@code arffornia:machine} recipes whose machine is {@code arffornia:assembler}.
 * Its model is Arffornia_Assets {@code assembler}: a 5x2x3 forge line whose chimneys stand one block above the structure.
 */
public class AssemblerBlock extends MultiblockMasterBlock {
    public static final MapCodec<AssemblerBlock> CODEC = simpleCodec(AssemblerBlock::new);

    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public AssemblerBlock(Properties properties) {
        super(properties);
    }

    public AssemblerBlock() {
        this(Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL)
                .noOcclusion().dynamicShape().pushReaction(PushReaction.BLOCK).lightLevel(state -> state.getValue(LIT) ? 13 : 0));
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    public Set<PortKind> modelledPorts() {
        return Set.of(PortKind.ITEM_INPUT, PortKind.ITEM_OUTPUT, PortKind.FLUID_INPUT, PortKind.FIREBOX);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** The line's bench is closed; above it the frame is open. */
    @Override
    protected VoxelShape supportShape(int layer) {
        return layer == 0 ? Shapes.block() : Shapes.empty();
    }

    /** Smoke from both chimneys while the fire burns, and the engine's exhaust while that fire drives it. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine) || !machine.burning()) {
            return;
        }
        smoke(level, random, machine.modelPoint(-34, 58.5, -10.3));
        smoke(level, random, machine.modelPoint(-16, 58.5, 3.5));
        if (machine.working()) {
            Vec3 exhaust = machine.modelPoint(-14.3, 47.5, -7.2);
            level.addParticle(ParticleTypes.WHITE_SMOKE, exhaust.x, exhaust.y, exhaust.z, 0.0, 0.05, 0.0);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AssemblerBlockEntity(pos, state);
    }
}
