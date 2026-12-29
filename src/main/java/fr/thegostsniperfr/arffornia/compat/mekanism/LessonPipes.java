package fr.thegostsniperfr.arffornia.compat.mekanism;

import fr.thegostsniperfr.arffornia.lesson.Lesson;
import mekanism.common.content.network.transmitter.Transmitter;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.transmitter.TileEntityTransmitter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The pipes of a scene take the shape their neighbours give them. In a world the server works it out and tells the
 * client; a scene has no server, so this asks Mekanism and the neighbours the same questions and gives the answer to
 * the pipe the way the server does. Only called with Mekanism loaded.
 */
public final class LessonPipes {
    private LessonPipes() {
    }

    public static void join(Level level, Iterable<BlockPos> blocks, List<Lesson.PipeEnd> ends) {
        List<TileEntityTransmitter> pipes = new ArrayList<>();
        blocks.forEach(pos -> {
            if (level.getBlockEntity(pos) instanceof TileEntityTransmitter pipe) {
                pipes.add(pipe);
            }
        });
        for (TileEntityTransmitter pipe : pipes) {
            ConnectionType[] types = Stream.of(Direction.values()).map(side -> ConnectionType.NORMAL).toArray(ConnectionType[]::new);
            ends.stream().filter(end -> end.at().equals(pipe.getBlockPos())).forEach(end -> types[end.side().ordinal()] = type(end.end()));
            pipe.getTransmitter().setConnectionTypesRaw(types);
        }
        for (TileEntityTransmitter pipe : pipes) {
            CompoundTag tag = pipe.getReducedUpdateTag(level.registryAccess());
            tag.putByte("connections", pipe.getTransmitter().getPossibleTransmitterConnections());
            tag.putByte("acceptors", acceptors(level, pipe));
            pipe.handleUpdateTag(tag, level.registryAccess());
        }
    }

    private static ConnectionType type(Lesson.End end) {
        return switch (end) {
            case NORMAL -> ConnectionType.NORMAL;
            case PUSH -> ConnectionType.PUSH;
            case PULL -> ConnectionType.PULL;
            case NONE -> ConnectionType.NONE;
        };
    }

    /** One bit per side with something to fill or empty. Mekanism's own look-up only works in a server level. */
    private static byte acceptors(Level level, TileEntityTransmitter pipe) {
        Transmitter<?, ?, ?> transmitter = pipe.getTransmitter();
        byte sides = 0;
        for (Direction side : Direction.values()) {
            BlockPos beside = pipe.getBlockPos().relative(side);
            boolean isPipe = level.getBlockEntity(beside) instanceof TileEntityTransmitter;
            if (!isPipe && transmitter.canConnect(side) && transmitter.getSupportedTransmissionTypes().stream().map(LessonPipes::carried)
                    .anyMatch(capability -> capability != null && level.getCapability(capability, beside, side.getOpposite()) != null)) {
                sides |= (byte) (1 << side.ordinal());
            }
        }
        return sides;
    }

    @Nullable
    private static BlockCapability<?, Direction> carried(TransmissionType type) {
        return switch (type) {
            case ITEM -> Capabilities.ItemHandler.BLOCK;
            case FLUID -> Capabilities.FluidHandler.BLOCK;
            case ENERGY -> Capabilities.EnergyStorage.BLOCK;
            default -> null;
        };
    }

    /** Sets an end in a real world, as the configurator does. */
    public static void configure(Level level, BlockPos pos, Direction side, Lesson.End end) {
        if (level.getBlockEntity(pos) instanceof TileEntityTransmitter pipe) {
            pipe.getTransmitter().setConnectionTypeRaw(side, type(end));
            pipe.getTransmitter().onModeChange(side);
            pipe.getTransmitter().refreshConnections();
        }
    }

    /** Takes every joint of the pipes away, without a word to the network, for the check that {@link #join} puts them back. */
    public static void separate(Level level, Iterable<BlockPos> blocks) {
        blocks.forEach(pos -> {
            if (level.getBlockEntity(pos) instanceof TileEntityTransmitter pipe) {
                CompoundTag tag = pipe.getReducedUpdateTag(level.registryAccess());
                tag.putByte("connections", (byte) 0);
                tag.putByte("acceptors", (byte) 0);
                pipe.handleUpdateTag(tag, level.registryAccess());
            }
        });
    }

    /** How many clicks of the configurator lead from an untouched end to {@code end}. */
    public static int clicksTo(Lesson.End end) {
        int clicks = 0;
        for (ConnectionType now = ConnectionType.NORMAL; now != type(end); now = now.getNext()) {
            clicks++;
        }
        return clicks;
    }

    /** The shape of the pipe at {@code pos}: what each side of it is joined as. Empty when there is no pipe. */
    public static Map<Direction, String> shape(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TileEntityTransmitter pipe
                ? Stream.of(Direction.values()).collect(java.util.stream.Collectors.toMap(side -> side, side -> pipe.getTransmitter().getConnectionType(side).name())) : Map.of();
    }
}
