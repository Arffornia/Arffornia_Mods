package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.particle.ModParticles;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Set;

/**
 * The block a structure's trigger becomes once formed. It holds the {@link MultiblockMachineBlockEntity}, is drawn by
 * its renderer and drops the trigger block it replaced.
 */
public abstract class MultiblockMasterBlock extends MachineBlock {
    protected MultiblockMasterBlock(Properties properties) {
        super(properties);
    }

    /**
     * Rejects a definition whose shape lets this machine grow past the hard limits its code sets (spec 022: a data file
     * may lower a cap, never raise it). Throws {@link IllegalArgumentException} with the reason.
     */
    public void checkShape(MultiblockShape shape) {
    }

    /** Whether this machine has a use of its own, in code. Any other one is of no use in a pack that gives it no recipe. */
    public boolean worksWithoutRecipes() {
        return false;
    }

    /** One {@code animateTick} of smoke from a chimney's mouth. */
    protected static void smoke(Level level, RandomSource random, Vec3 chimney) {
        // animateTick reaches one block only a few times a second, and rarely at 16 blocks: each call sends up three
        // long-lived puffs, so the column stays readable at range
        for (int puff = 0; puff < 3; puff++) {
            level.addAlwaysVisibleParticle(ModParticles.KILN_SMOKE.get(), true, chimney.x + random.nextGaussian() * 0.04,
                    chimney.y + puff * 0.15, chimney.z + random.nextGaussian() * 0.04, 0.0, 0.03 + random.nextDouble() * 0.015, 0.0);
        }
    }

    /** Where a block of the formed structure, {@code layer} blocks above its floor, can hold a lever, a torch or a rail. */
    protected VoxelShape supportShape(int layer) {
        return Shapes.block();
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine ? machine.supportShape(pos) : Shapes.block();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine) {
            machine.disassemble(pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MultiblockMachineBlockEntity machine) {
            return Multiblocks.dropsOf(machine.original(), params);
        }
        return List.of();
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine
                ? machine.original().getCloneItemStack(target, level, pos, player) : ItemStack.EMPTY;
    }

    @Override
    public boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine
                ? Multiblocks.canHarvest(machine.original(), level, pos, player) : super.canHarvestBlock(state, level, pos, player);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        float own = super.getDestroyProgress(state, player, level, pos);
        return level.getBlockEntity(pos) instanceof MultiblockMachineBlockEntity machine
                ? Multiblocks.destroyProgress(machine.original(), player, level, pos, own) : own;
    }

    /** The ports the machine's own model draws, each on the side the plan gives it. Any other port shows as the block it is. */
    public Set<PortKind> modelledPorts() {
        return Set.of();
    }
}
