package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.Codec;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Locale;

/**
 * What a port block lets through once its structure is formed. Each face can be switched off with the Wrench but never
 * reversed.
 */
public enum PortKind implements StringRepresentable {
    ITEM_INPUT(SideMode.INPUT),
    ITEM_OUTPUT(SideMode.OUTPUT),
    ENERGY_INPUT(SideMode.INPUT),
    FLUID_INPUT(SideMode.INPUT),
    FLUID_OUTPUT(SideMode.OUTPUT),
    /** Spec 028 firebox: takes furnace fuel for the machine's fire, nothing else. */
    FIREBOX(SideMode.INPUT),
    /** Spec 035: their blocks are registered only with Mekanism. */
    GAS_INPUT(SideMode.INPUT),
    GAS_OUTPUT(SideMode.OUTPUT);

    public static final Codec<PortKind> CODEC = StringRepresentable.fromEnum(PortKind::values);
    public static final StreamCodec<ByteBuf, PortKind> STREAM_CODEC = ByteBufCodecs.idMapper(i -> values()[i], PortKind::ordinal);

    private final SideMode mode;

    PortKind(SideMode mode) {
        this.mode = mode;
    }

    public List<SideMode> sideCycle() {
        return List.of(mode, SideMode.NONE);
    }

    public boolean carriesItems() {
        return this == ITEM_INPUT || this == ITEM_OUTPUT || this == FIREBOX;
    }

    public boolean carriesEnergy() {
        return this == ENERGY_INPUT;
    }

    public boolean carriesFluids() {
        return this == FLUID_INPUT || this == FLUID_OUTPUT;
    }

    public boolean carriesGas() {
        return this == GAS_INPUT || this == GAS_OUTPUT;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
