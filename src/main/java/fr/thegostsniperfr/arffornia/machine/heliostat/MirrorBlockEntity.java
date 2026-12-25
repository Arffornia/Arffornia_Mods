package fr.thegostsniperfr.arffornia.machine.heliostat;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.progression.MergedProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionLinked;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Which receiver a mirror serves, and the field generation of that receiver when it was linked: a receiver broken and
 * placed again starts a new field, so its old mirrors no longer count until linked again.
 */
public class MirrorBlockEntity extends BlockEntity implements ProgressionLinked {
    @Nullable
    private BlockPos receiver;
    private long fieldId;
    private long progressionId = ModAttachments.NO_PROGRESSION;

    public MirrorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HELIOSTAT_MIRROR_BE.get(), pos, state);
    }

    /** The team the mirror belongs to; {@link ModAttachments#NO_PROGRESSION} for a mirror placed before ownership. */
    public long progressionId() {
        return progressionId;
    }

    public void claim(long progressionId) {
        this.progressionId = progressionId;
        setChanged();
    }

    @Override
    public long linkedProgression() {
        return progressionId;
    }

    @Override
    public void linkToProgression(long progressionId) {
        claim(progressionId);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            MergedProgressions.loaded(serverLevel, this);
        }
    }

    public Optional<BlockPos> receiver() {
        return Optional.ofNullable(receiver);
    }

    public boolean servesField(BlockPos receiverPos, long receiverFieldId) {
        return receiverPos.equals(receiver) && fieldId == receiverFieldId;
    }

    void link(BlockPos receiverPos, long receiverFieldId) {
        receiver = receiverPos.immutable();
        fieldId = receiverFieldId;
        setChanged();
    }

    void unlink() {
        receiver = null;
        fieldId = 0;
        setChanged();
    }

    public Component statusLine() {
        if (receiver == null) {
            return Component.translatable("chat.arffornia.heliostat.mirror_unlinked");
        }
        return Component.translatable("chat.arffornia.heliostat.mirror_linked", receiver.getX(), receiver.getY(), receiver.getZ());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("progressionId", progressionId);
        if (receiver != null) {
            tag.putLong("receiver", receiver.asLong());
            tag.putLong("fieldId", fieldId);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        receiver = tag.contains("receiver") ? BlockPos.of(tag.getLong("receiver")) : null;
        fieldId = tag.getLong("fieldId");
        progressionId = tag.contains("progressionId") ? tag.getLong("progressionId") : ModAttachments.NO_PROGRESSION;
    }
}
