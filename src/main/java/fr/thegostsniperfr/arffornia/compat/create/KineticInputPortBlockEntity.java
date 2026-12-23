package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.multiblock.FormsInPlace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** The kinetic input port: a stress consumer of {@link KineticDrive#STRESS_PER_RPM} SU per RPM that remembers its machine. */
public class KineticInputPortBlockEntity extends KineticBlockEntity implements KineticDrive, FormsInPlace {
    @Nullable
    private BlockPos structure;

    public KineticInputPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public KineticInputPortBlockEntity(BlockPos pos, BlockState state) {
        this(CreateCompat.KINETIC_INPUT_PORT_BE.get(), pos, state);
    }

    @Override
    public float calculateStressApplied() {
        lastStressApplied = STRESS_PER_RPM;
        return lastStressApplied;
    }

    @Override
    public boolean turnsFastEnough() {
        return Math.abs(getSpeed()) >= MIN_RPM && !isOverStressed();
    }

    @Override
    public void joinStructure(BlockPos master) {
        structure = master;
        setChanged();
    }

    @Override
    public void leaveStructure() {
        structure = null;
        setChanged();
    }

    @Override
    public boolean isInStructure() {
        return structure != null;
    }

    /** The master of the structure this port drives, or null when it stands alone. */
    @Nullable
    public BlockPos structure() {
        return structure;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (structure != null) {
            tag.put("structure", NbtUtils.writeBlockPos(structure));
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        structure = NbtUtils.readBlockPos(tag, "structure").orElse(null);
    }
}
