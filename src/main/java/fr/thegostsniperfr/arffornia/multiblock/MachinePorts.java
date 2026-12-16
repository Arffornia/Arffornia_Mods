package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The ports of a formed machine as its screen's Ports panel lists them: one row per port block, switched on or off as
 * a whole on the faces it shows outside the structure (a port can be switched off, never reversed: {@link PortKind}).
 * The Wrench still sets single faces, so a port can be partly off.
 */
public final class MachinePorts {
    /** At most this many ports travel to the screen: two 16-bit data slots of 2-bit states. */
    public static final int MAX = 16;
    public static final int STATE_SLOTS = 2;
    private static final int PER_SLOT = 8;

    public enum State {
        ON, PARTIAL, OFF;

        static final State[] VALUES = values();
    }

    /** A port as the client sees it: what it carries and the side it faces. */
    public record Entry(PortKind kind, Direction face) {
        public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                PortKind.STREAM_CODEC, Entry::kind,
                Direction.STREAM_CODEC, Entry::face,
                Entry::new);
        public static final StreamCodec<ByteBuf, List<Entry>> LIST_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list(MAX));
    }

    private MachinePorts() {
    }

    /** Where {@code machine}'s port blocks stand, in the order of its parts, at most {@link #MAX}. */
    public static List<BlockPos> positions(MachineBlockEntity machine) {
        List<BlockPos> ports = new ArrayList<>();
        if (!(machine instanceof MultiblockMachineBlockEntity multiblock) || machine.getLevel() == null) {
            return ports;
        }
        for (BlockPos pos : multiblock.parts()) {
            if (ports.size() < MAX && part(machine, pos) != null) {
                ports.add(pos.immutable());
            }
        }
        return ports;
    }

    /** The port part at {@code pos} when it still belongs to {@code machine}; null otherwise. */
    @Nullable
    private static MultiblockPartBlockEntity part(MachineBlockEntity machine, BlockPos pos) {
        Level level = machine.getLevel();
        if (!(machine instanceof MultiblockMachineBlockEntity multiblock) || level == null || !level.isLoaded(pos)
                || !multiblock.parts().contains(pos)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.belongsTo(machine.getBlockPos())
                && part.port().isPresent() ? part : null;
    }

    /** The faces of the port at {@code pos} that look out of the structure. */
    static Set<Direction> outward(MultiblockMachineBlockEntity machine, BlockPos pos) {
        Set<Direction> faces = EnumSet.noneOf(Direction.class);
        for (Direction face : Direction.values()) {
            BlockPos next = pos.relative(face);
            if (!machine.parts().contains(next) && !next.equals(machine.getBlockPos())) {
                faces.add(face);
            }
        }
        return faces;
    }

    public static List<Entry> entries(MachineBlockEntity machine, List<BlockPos> positions) {
        List<Entry> entries = new ArrayList<>();
        for (BlockPos pos : positions) {
            MultiblockPartBlockEntity part = part(machine, pos);
            if (part == null) {
                continue;
            }
            Set<Direction> faces = outward((MultiblockMachineBlockEntity) machine, pos);
            Direction face = faces.stream().filter(d -> d.getAxis().isHorizontal()).findFirst()
                    .orElse(faces.stream().findFirst().orElse(Direction.UP));
            entries.add(new Entry(part.port().orElseThrow(), face));
        }
        return entries;
    }

    /** The port's state over its outward faces; OFF when it is gone. */
    public static State state(MachineBlockEntity machine, BlockPos pos) {
        MultiblockPartBlockEntity part = part(machine, pos);
        if (part == null) {
            return State.OFF;
        }
        Set<Direction> faces = outward((MultiblockMachineBlockEntity) machine, pos);
        long on = faces.stream().filter(face -> part.side(face) != SideMode.NONE).count();
        return on == 0 ? State.OFF : on == faces.size() ? State.ON : State.PARTIAL;
    }

    /** Switches every outward face of the port at {@code pos} on or off; false when that is no port of {@code machine}. */
    public static boolean setEnabled(MachineBlockEntity machine, BlockPos pos, boolean enabled) {
        MultiblockPartBlockEntity part = part(machine, pos);
        if (part == null) {
            return false;
        }
        SideMode mode = enabled ? part.port().orElseThrow().sideCycle().getFirst() : SideMode.NONE;
        for (Direction face : outward((MultiblockMachineBlockEntity) machine, pos)) {
            part.setSide(face, mode);
        }
        return true;
    }

    /** Data slot {@code slot} of the states: 2 bits per port, {@value #PER_SLOT} ports per slot. */
    public static int pack(List<State> states, int slot) {
        int packed = 0;
        for (int i = 0; i < PER_SLOT; i++) {
            int index = slot * PER_SLOT + i;
            if (index < states.size()) {
                packed |= states.get(index).ordinal() << (2 * i);
            }
        }
        return packed;
    }

    public static State unpack(int[] slots, int index) {
        int slot = index / PER_SLOT;
        if (index < 0 || slot >= slots.length) {
            return State.OFF;
        }
        int bits = slots[slot] >> (2 * (index % PER_SLOT)) & 3;
        return bits < State.VALUES.length ? State.VALUES[bits] : State.OFF;
    }
}
