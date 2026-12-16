package fr.thegostsniperfr.arffornia.machine.smelter;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The formed Smelter. Built with a fluid output port in place of a brick, it keeps what it distils, such as wood tar (spec 028).
 * <p>
 * A Smelter formed before the coal-fired layout has its ports where the model no longer shows them and an energy port the
 * tier-0 Smelter no longer takes. Its blocks cannot be rearranged without making or destroying some, so it stands idle
 * until a player comes within {@value #NOTICE_RANGE} blocks, then comes apart as if its controller were broken: every
 * block goes back, its items and fuel drop at the controller in front of that player, who is told to rebuild it. Waiting
 * for a player keeps the drops from despawning in a chunk that ticks with nobody around.
 */
public class SmelterBlockEntity extends MultiblockMachineBlockEntity {
    public static final int FLUID_CAPACITY = 4_000;
    /** The layout a saved Smelter was formed with; a save without it predates the coal-fired Smelter. */
    public static final int LAYOUT = 2;
    private static final String LAYOUT_TAG = "layout";
    private static final int NOTICE_RANGE = 32;

    private boolean legacyLayout;

    public SmelterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SMELTER_BE.get(), MachineTypes.SMELTER, pos, state);
    }

    @Override
    protected int fluidOutputCapacity() {
        return FLUID_CAPACITY;
    }

    /** Whether this Smelter was formed with the earlier layout and will come apart once a player is near. */
    public boolean legacyLayout() {
        return legacyLayout;
    }

    @Override
    public void serverTick(ServerLevel level) {
        if (legacyLayout) {
            if (level.getGameTime() % 20 == 0 && level.hasNearbyAlivePlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5, NOTICE_RANGE)) {
                legacyLayout = false;
                takeApart(level);
            }
            return;
        }
        super.serverTick(level);
    }

    private void takeApart(ServerLevel level) {
        BlockPos pos = worldPosition;
        // replacing the master runs the same path as breaking it: parts restored, contents dropped
        level.setBlock(pos, original(), Block.UPDATE_ALL);
        Component notice = Component.translatable("chat.arffornia.smelter.rebuild").withStyle(ChatFormatting.GOLD);
        level.players().stream()
                .filter(player -> player.distanceToSqr(pos.getCenter()) <= (double) NOTICE_RANGE * NOTICE_RANGE)
                .forEach(player -> player.sendSystemMessage(notice));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!legacyLayout) {
            tag.putInt(LAYOUT_TAG, LAYOUT);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        legacyLayout = tag.getInt(LAYOUT_TAG) < LAYOUT && !parts().isEmpty();
    }
}
