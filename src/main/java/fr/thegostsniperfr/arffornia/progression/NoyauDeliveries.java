package fr.thegostsniperfr.arffornia.progression;

import com.mojang.util.UndashedUuid;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauLedger;
import fr.thegostsniperfr.arffornia.mixin.ChunkMapInvoker;
import fr.thegostsniperfr.arffornia.shop.PlayerFile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Carries what Noyau ports took to the {@link ProgressionEventOutbox}, exactly once through a crash. The website must
 * never count items the world could still give back, so a batch is sent only once the chunks around the port (the
 * Elevator, and the hopper or pipe that fed it) and the file of the player who fed it are on the disk without them.
 * Storage further away (an ME drive, a chest behind a long pipe) is written by the game's own chunk saves, within
 * seconds: until then a crash can give its items back, as it can for any item moved between chunks.
 * The Elevator keeps the batch until the website answers and hands it over again, under the same event id, whenever
 * it loads. Server thread only.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class NoyauDeliveries {
    static final int TICKS_BETWEEN_SENDS = 100;

    private static final Set<SpaceElevatorBlockEntity> WAITING = new LinkedHashSet<>();
    private static final Set<SpaceElevatorBlockEntity> GIVEN_THIS_TICK = new LinkedHashSet<>();
    private static final Map<String, SpaceElevatorBlockEntity> SENT = new HashMap<>();

    private NoyauDeliveries() {
    }

    /** {@code elevator} holds batches to send. */
    public static void waiting(SpaceElevatorBlockEntity elevator) {
        WAITING.add(elevator);
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        WAITING.clear();
        GIVEN_THIS_TICK.clear();
        SENT.clear();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (SpaceElevatorBlockEntity elevator : GIVEN_THIS_TICK) {
            saveAround(elevator);
            savePlayers(elevator);
        }
        GIVEN_THIS_TICK.clear();
        if (event.getServer().getTickCount() % TICKS_BETWEEN_SENDS == 0) {
            sendWaiting();
        }
    }

    /** An Elevator whose last batches are unanswered keeps collecting: an outage makes one bigger batch, not a queue. */
    private static void sendWaiting() {
        for (SpaceElevatorBlockEntity elevator : List.copyOf(WAITING)) {
            if (elevator.isRemoved()) {
                WAITING.remove(elevator);
            } else if (elevator.noyau().all().stream().noneMatch(batch -> SENT.get(batch.id()) == elevator) && savePlayers(elevator)) {
                WAITING.remove(elevator);
                saveAround(elevator);
                handOverOnceWritten(elevator);
            }
        }
    }

    /**
     * {@code player} just gave items by hand. Their file is only written every few minutes, the Elevator's chunk
     * every few seconds: both are written at the end of this tick, so no crash finds the items on both sides.
     */
    public static void givenByHand(SpaceElevatorBlockEntity elevator) {
        GIVEN_THIS_TICK.add(elevator);
    }

    private static boolean savePlayers(SpaceElevatorBlockEntity elevator) {
        MinecraftServer server = elevator.getLevel().getServer();
        for (String actor : elevator.noyau().all().stream().map(NoyauLedger.Batch::actor).flatMap(Optional::stream).distinct().toList()) {
            ServerPlayer player = server.getPlayerList().getPlayer(UndashedUuid.fromStringLenient(actor));
            if (player != null) {
                try {
                    PlayerFile.of(server).save(player);
                } catch (IOException e) {
                    Arffornia.LOGGER.error("Could not save {} after a Noyau delivery; it is sent once that works.", player.getGameProfile().getName(), e);
                    return false;
                }
            }
        }
        return true;
    }

    private static void saveAround(SpaceElevatorBlockEntity elevator) {
        ServerLevel level = (ServerLevel) elevator.getLevel();
        BlockPos port = elevator.noyauPort();
        Set<ChunkPos> chunks = new HashSet<>(List.of(new ChunkPos(elevator.getBlockPos()), new ChunkPos(port)));
        Direction.Plane.HORIZONTAL.forEach(side -> chunks.add(new ChunkPos(port.relative(side))));
        for (ChunkPos chunk : chunks) {
            LevelChunk loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z);
            if (loaded != null) {
                ((ChunkMapInvoker) level.getChunkSource().chunkMap).arffornia$save(loaded);
            }
        }
    }

    /**
     * Sends {@code elevator}'s batches once every chunk write queued so far is on the disk; its chunk must be among
     * them. Also called when the chunk unloads, right after the game queued its write.
     */
    public static void handOverOnceWritten(SpaceElevatorBlockEntity elevator) {
        ServerLevel level = (ServerLevel) elevator.getLevel();
        List<NoyauLedger.Batch> batches = elevator.noyau().close();
        batches.forEach(batch -> SENT.put(batch.id(), elevator));
        ChunkMap chunks = level.getChunkSource().chunkMap;
        CompletableFuture<Void> written = chunks.chunkScanner() instanceof IOWorker worker ? worker.synchronize(true) : CompletableFuture.completedFuture(null);
        written.whenCompleteAsync((ignored, error) -> {
            if (error != null) {
                Arffornia.LOGGER.error("Could not write the Space Elevator at {}; its Noyau deliveries wait.", elevator.getBlockPos(), error);
                batches.forEach(batch -> SENT.remove(batch.id(), elevator));
                if (!elevator.isRemoved()) {
                    WAITING.add(elevator);
                }
                return;
            }
            // Answered or forgotten meanwhile: an account reset must not be followed by what came before it.
            handOver(level.getServer(), elevator.getLinkedProgressionId(), batches.stream().filter(batch -> SENT.get(batch.id()) == elevator).toList());
        }, level.getServer());
    }

    /** The Elevator is taken down, and with it the only copy of these batches: the outbox is written at once. */
    public static void handOverNow(SpaceElevatorBlockEntity elevator) {
        MinecraftServer server = elevator.getLevel().getServer();
        List<NoyauLedger.Batch> batches = elevator.noyau().close();
        WAITING.remove(elevator);
        if (!batches.isEmpty()) {
            handOver(server, elevator.getLinkedProgressionId(), batches);
            server.overworld().getDataStorage().save();
        }
    }

    private static void handOver(MinecraftServer server, long progressionId, List<NoyauLedger.Batch> batches) {
        ProgressionEventOutbox outbox = ProgressionEventOutbox.get(server);
        batches.forEach(batch -> outbox.addDelivery(progressionId, batch.id(), batch.delivery(), batch.occurredAt(), batch.actor()));
        ProgressionEventSender.send(server, progressionId);
    }

    static void counted(List<ProgressionEventOutbox.Pending> events) {
        settle(events, false);
    }

    /** The website will not count these: the Elevator gives the items back. */
    static void refused(MinecraftServer server, List<ProgressionEventOutbox.Pending> events) {
        if (events.stream().anyMatch(event -> event.delivery().isPresent())) {
            // Written before the items come back: a crash must not send again what was given back.
            server.overworld().getDataStorage().save();
        }
        settle(events, true);
    }

    private static void settle(List<ProgressionEventOutbox.Pending> events, boolean isRefused) {
        for (ProgressionEventOutbox.Pending event : events) {
            SpaceElevatorBlockEntity elevator = SENT.remove(event.id());
            // An unloaded Elevator still holds the batch in its chunk: it hears the same answer when it comes back.
            if (elevator != null && !elevator.isRemoved()) {
                elevator.settleDelivery(event.id(), isRefused);
            } else if (isRefused && event.delivery().isPresent()) {
                Arffornia.LOGGER.warn("No loaded Space Elevator to give {} back to (progression {}).", event.delivery().get(), event.progressionId());
            }
        }
    }

    /** The progression starts over: nothing taken before may count for it. */
    public static void forget(MinecraftServer server, long progressionId) {
        ProgressionEventOutbox outbox = ProgressionEventOutbox.get(server);
        outbox.remove(outbox.deliveries(progressionId).stream().map(ProgressionEventOutbox.Pending::id).collect(Collectors.toSet()));
        PlacedElevators.get(server).first(progressionId).ifPresent(at -> {
            ServerLevel level = server.getLevel(at.dimension());
            // Loads the chunk: a delivery left in it would be counted for the new start.
            if (level != null && level.getBlockEntity(at.pos()) instanceof SpaceElevatorBlockEntity elevator) {
                elevator.noyau().all().forEach(batch -> SENT.remove(batch.id()));
                WAITING.remove(elevator);
                elevator.forgetDeliveries();
            }
        });
    }
}
