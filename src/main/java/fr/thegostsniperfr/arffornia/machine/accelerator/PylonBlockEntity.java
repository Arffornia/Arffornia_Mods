package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.progression.MergedProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionLinked;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * The head of a pylon: its role, booster level and colour tag, the progression it belongs to, and which ring it is in
 * (the Injector's position, its ring id and the ring generation it last saw). It never ticks. A pylon that loads with
 * a stale generation asks its ring to recheck it (research rule R4).
 */
public class PylonBlockEntity extends BlockEntity implements ProgressionLinked {
    public static final int MIN_BOOST = 1;
    public static final int MAX_BOOST = 3;

    @Nullable
    private BlockPos injector;
    private long ringId;
    private int generation;
    private PylonRole role = PylonRole.GUIDE;
    private int boost = MIN_BOOST;
    private DyeColor colour = DyeColor.WHITE;
    private long progressionId = ModAttachments.NO_PROGRESSION;

    public PylonBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ACCELERATOR_PYLON_BE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            MergedProgressions.loaded(serverLevel, this);
            if (injector != null) {
                AcceleratorRings.get(serverLevel).pylonLoaded(worldPosition);
            }
        }
    }

    public int maxBend() {
        return getBlockState().getBlock() instanceof PylonBlock pylon ? pylon.maxBend() : 0;
    }

    public Optional<BlockPos> injector() {
        return Optional.ofNullable(injector);
    }

    public boolean servesRing(BlockPos injectorPos, long injectorRingId) {
        return injectorPos.equals(injector) && ringId == injectorRingId;
    }

    public long ringId() {
        return ringId;
    }

    public int generation() {
        return generation;
    }

    void joinRing(BlockPos injectorPos, long injectorRingId, int ringGeneration) {
        injector = injectorPos.immutable();
        ringId = injectorRingId;
        generation = ringGeneration;
        changed();
    }

    void seeGeneration(int ringGeneration) {
        if (generation != ringGeneration) {
            generation = ringGeneration;
            setChanged();
        }
    }

    void leaveRing() {
        if (injector != null) {
            injector = null;
            ringId = 0;
            generation = 0;
            changed();
        }
    }

    public PylonRole role() {
        return role;
    }

    public int boost() {
        return boost;
    }

    public DyeColor colour() {
        return colour;
    }

    void configure(PylonRole newRole, int newBoost, DyeColor newColour) {
        role = newRole;
        boost = newBoost;
        colour = newColour;
        changed();
    }

    public long progressionId() {
        return progressionId;
    }

    @Override
    public long linkedProgression() {
        return progressionId;
    }

    @Override
    public void linkToProgression(long id) {
        progressionId = id;
        setChanged();
    }

    public Component statusLine() {
        Component roleName = Component.translatable(role.translationKey());
        if (injector == null) {
            return Component.translatable("chat.arffornia.accelerator.pylon_free", roleName);
        }
        return Component.translatable("chat.arffornia.accelerator.pylon_in_ring", roleName, injector.getX(), injector.getY(), injector.getZ());
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (injector != null) {
            tag.putLong("injector", injector.asLong());
            tag.putLong("ringId", ringId);
            tag.putInt("generation", generation);
        }
        tag.putInt("role", role.ordinal());
        tag.putInt("boost", boost);
        tag.putInt("colour", colour.getId());
        tag.putLong("linkedProgressionId", progressionId);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        injector = tag.contains("injector") ? BlockPos.of(tag.getLong("injector")) : null;
        ringId = tag.getLong("ringId");
        generation = tag.getInt("generation");
        role = PylonRole.byOrdinal(tag.getInt("role"));
        boost = Math.clamp(tag.getInt("boost"), MIN_BOOST, MAX_BOOST);
        colour = DyeColor.byId(tag.getInt("colour"));
        progressionId = tag.contains("linkedProgressionId") ? tag.getLong("linkedProgressionId") : ModAttachments.NO_PROGRESSION;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("role", role.ordinal());
        tag.putInt("colour", colour.getId());
        if (injector != null) {
            tag.putLong("injector", injector.asLong());
        }
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
