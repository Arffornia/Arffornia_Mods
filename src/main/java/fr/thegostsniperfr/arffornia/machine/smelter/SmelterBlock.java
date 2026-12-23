package fr.thegostsniperfr.arffornia.machine.smelter;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.particle.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The formed Smelter: a 3x3x3 coal-fired kiln (Arffornia_Assets {@code smelter_beehive_s1}) that runs {@code arffornia:machine} recipes whose machine is {@code arffornia:smelter}. */
public class SmelterBlock extends MultiblockMasterBlock {
    public static final MapCodec<SmelterBlock> CODEC = simpleCodec(SmelterBlock::new);
    private static final VoxelShape HEARTH = Block.box(0, 0, 0, 16, 3, 16);

    public SmelterBlock(Properties properties) {
        super(properties);
    }

    public SmelterBlock() {
        this(Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3.5F, 6.0F).sound(SoundType.STONE)
                .noOcclusion().dynamicShape().pushReaction(PushReaction.BLOCK).lightLevel(state -> 7));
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

    /** Smoke from the chimney and sparks at the heat window while it smelts; positions from the S1 model's {@code meta.fx}. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine) || !machine.working()) {
            return;
        }
        AABB bounds = machine.bounds();
        Vec3 centre = bounds.getCenter();
        Direction front = state.getValue(FACING);
        // the model's +x, seen from the front: east when the controller faces south, flipped on a mirrored build
        Direction right = machine.mirrored() ? front.getClockWise() : front.getCounterClockWise();
        Vec3 chimney = at(centre, bounds.minY, front, right, 8, 46, -11);
        // animateTick reaches one block only a few times a second, and rarely at 16 blocks: each call sends up three
        // long-lived puffs, so the column stays readable at range
        for (int puff = 0; puff < 3; puff++) {
            level.addAlwaysVisibleParticle(ModParticles.KILN_SMOKE.get(), true, chimney.x + random.nextGaussian() * 0.04,
                    chimney.y + puff * 0.15, chimney.z + random.nextGaussian() * 0.04, 0.0, 0.03 + random.nextDouble() * 0.015, 0.0);
        }
        if (random.nextInt(4) == 0) {
            // in front of the frame (z 17.4), or the opaque glass hides the flame
            Vec3 window = at(centre, bounds.minY, front, right, (random.nextDouble() - 0.5) * 4.8, 10, 17.6 + random.nextDouble() * 0.8);
            level.addParticle(ParticleTypes.SMALL_FLAME, window.x, window.y, window.z, 0.0, 0.01, 0.0);
        }
    }

    /** A point of the model ({@code meta.fx} of {@code smelter_beehive_s1}, px from the footprint centre, y up) in the world. */
    private static Vec3 at(Vec3 centre, double floor, Direction front, Direction right, double x, double y, double z) {
        return new Vec3(centre.x + (right.getStepX() * x + front.getStepX() * z) / 16.0, floor + y / 16.0,
                centre.z + (right.getStepZ() * x + front.getStepZ() * z) / 16.0);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SmelterBlockEntity(pos, state);
    }
}
