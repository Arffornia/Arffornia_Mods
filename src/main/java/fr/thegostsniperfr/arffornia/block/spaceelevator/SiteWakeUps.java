package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Calls the launch sites that just loaded back once their chunk ticks. A block tick cannot do it: the one saved with the
 * chunk is not in the game's queue yet when the block loads, so it can neither be cleared nor replaced, and it still
 * counts what was left of a flight when the chunk unloaded. Server thread only.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class SiteWakeUps {
    private static final int TICKS_BETWEEN_LOOKS = 10;
    private static final Set<SpaceElevatorBlockEntity> LOADED = new LinkedHashSet<>();

    private SiteWakeUps() {
    }

    public static void loaded(SpaceElevatorBlockEntity elevator) {
        LOADED.add(elevator);
    }

    public static void unloaded(SpaceElevatorBlockEntity elevator) {
        LOADED.remove(elevator);
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        LOADED.clear();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % TICKS_BETWEEN_LOOKS != 0) {
            return;
        }
        for (SpaceElevatorBlockEntity elevator : List.copyOf(LOADED)) {
            boolean isTicking = elevator.getLevel() instanceof ServerLevel level && level.getChunkSource().isPositionTicking(ChunkPos.asLong(elevator.getBlockPos()));
            if (elevator.isRemoved() || isTicking && elevator.wakeUp()) {
                LOADED.remove(elevator);
            }
        }
    }
}
