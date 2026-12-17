package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.scene.PerfScenario;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.server.timings.ObjectTimings;
import net.neoforged.neoforge.server.timings.TimeTracker;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The server performance benchmark of spec 032 ({@code make perf}): builds {@link PerfScenario} next to a player on an
 * in-memory connection, then times every server tick, every block entity tick (NeoForge's {@link TimeTracker}) and
 * every clientbound byte, and writes them as JSON for {@code tools/perf/check.py}. It is registered only when
 * {@code -Darffornia.perf.out} is set, and its template lives in the {@code arffornia_perf} namespace, so the normal
 * GameTest run never sees it and the perf run ({@code runPerfServer}) runs nothing else.
 */
@GameTestHolder(Arffornia.MODID)
public final class PerfBenchmark {
    static final String OUT = "arffornia.perf.out";
    private static final String TEMPLATE = "arffornia_perf:bench";
    private static final int SETTLE_TICKS = Integer.getInteger("arffornia.perf.settleTicks", 100);
    private static final int BASELINE_TICKS = Integer.getInteger("arffornia.perf.baselineTicks", 300);
    private static final int WARMUP_TICKS = Integer.getInteger("arffornia.perf.warmupTicks", 600);
    private static final int MEASURE_TICKS = Integer.getInteger("arffornia.perf.measureTicks", 1200);
    private static final int SMELTERS = Integer.getInteger("arffornia.perf.smelters", PerfScenario.DEFAULT_SMELTERS);
    /** TimeTracker keeps 99 samples per block entity; reading every 98 ticks loses none. */
    private static final int TRACKER_WINDOW = 98;
    private static final int VIEW_DISTANCE = 10;

    private PerfBenchmark() {
    }

    @GameTestGenerator
    public static Collection<TestFunction> perf() {
        if (System.getProperty(OUT) == null) {
            return List.of();
        }
        int ticks = SETTLE_TICKS + BASELINE_TICKS + WARMUP_TICKS + MEASURE_TICKS;
        return List.of(new TestFunction("perf", "perfbenchmark.factory", TEMPLATE, Rotation.NONE, ticks + 1200, 0, true,
                helper -> new Run(helper).start()));
    }

    private enum Phase { SETTLE, BASELINE, WARMUP, MEASURE, DONE }

    private static final class Run {
        private final GameTestHelper helper;
        private final ServerLevel level;
        private final MinecraftServer server;
        private final BlockPos origin;
        private final List<ChunkPos> chunks;
        private ServerPlayer player;
        private EmbeddedChannel channel;
        private ProtocolInfo<ClientGamePacketListener> protocol;
        private PerfScenario.Layout layout;
        private Phase phase = Phase.SETTLE;
        private int phaseTick;
        private long tickStart;
        private long buildNanos;
        private final List<Long> baseline = new ArrayList<>();
        private final List<Long> measured = new ArrayList<>();
        /** Per block entity type: one sample per entity and tracker window, in nanoseconds per tick. */
        private final Map<String, List<Double>> entityNanos = new TreeMap<>();
        private final Map<String, Integer> entityCounts = new TreeMap<>();
        private final Map<String, long[]> packets = new TreeMap<>();
        private Map<String, Integer> workingAtStart = Map.of();
        private Map<String, Integer> workingAtEnd = Map.of();
        private Map<String, Map<String, Integer>> statesAtEnd = Map.of();
        private Throwable failure;

        Run(GameTestHelper helper) {
            this.helper = helper;
            this.level = helper.getLevel();
            this.server = level.getServer();
            BlockPos corner = helper.absolutePos(BlockPos.ZERO).offset(24, 0, 24);
            this.origin = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(corner.getX() & ~15, 0, corner.getZ() & ~15));
            this.chunks = PerfScenario.chunksAround(origin);
        }

        void start() {
            for (ChunkPos chunk : chunks) {
                level.setChunkForced(chunk.x, chunk.z, true);
            }
            server.getPlayerList().setViewDistance(VIEW_DISTANCE);
            server.getPlayerList().setSimulationDistance(VIEW_DISTANCE);
            player = join();
            protocol = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(server.registryAccess(), ConnectionType.NEOFORGE));
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, ServerTickEvent.Pre.class, this::onTickPre);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ServerTickEvent.Post.class, this::onTickPost);
            helper.succeedWhen(() -> {
                if (failure != null) {
                    throw new GameTestAssertException("perf benchmark failed: " + failure);
                }
                if (phase != Phase.DONE) {
                    throw new GameTestAssertException("perf benchmark still running: " + phase);
                }
            });
        }

        private ServerPlayer join() {
            // A client asks for its own view distance; the default (2 chunks) would watch almost none of the factory.
            ClientInformation client = new ClientInformation("en_us", VIEW_DISTANCE, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, true);
            CommonListenerCookie cookie = new CommonListenerCookie(new GameProfile(UUID.randomUUID(), "perf"), 0, client, false, ConnectionType.NEOFORGE);
            ServerPlayer joined = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(connection);
            NetworkRegistry.configureMockConnection(connection);
            server.getPlayerList().placeNewPlayer(connection, joined, cookie);
            joined.setGameMode(GameType.CREATIVE);
            Vec3 eye = eye();
            joined.teleportTo(level, eye.x, eye.y, eye.z, 0, 0);
            return joined;
        }

        private Vec3 eye() {
            return Vec3.atCenterOf(origin).add(71, 30, 29);
        }

        private void onTickPre(ServerTickEvent.Pre event) {
            tickStart = System.nanoTime();
        }

        private void onTickPost(ServerTickEvent.Post event) {
            long nanos = System.nanoTime() - tickStart;
            if (phase == Phase.DONE || failure != null) {
                return;
            }
            try {
                // The client acknowledges chunk batches; without it the server stops sending chunks and their updates.
                player.connection.chunkSender.onChunkBatchReceivedByClient(64);
                drainPackets(phase == Phase.MEASURE);
                step(nanos);
            } catch (Throwable e) {
                Arffornia.LOGGER.error("Perf benchmark failed", e);
                failure = e;
                finish();
            }
        }

        private void step(long nanos) throws IOException {
            phaseTick++;
            switch (phase) {
                case SETTLE -> {
                    if (phaseTick >= SETTLE_TICKS) {
                        // On during the baseline too, so the MSPT delta holds the factory and not the tracker's own cost.
                        TimeTracker.BLOCK_ENTITY_UPDATE.enable(3600);
                        next(Phase.BASELINE);
                    }
                }
                case BASELINE -> {
                    baseline.add(nanos);
                    if (phaseTick >= BASELINE_TICKS) {
                        long started = System.nanoTime();
                        PerfScenario.prepare(server, level, player);
                        layout = PerfScenario.build(server, level, player, origin, SMELTERS);
                        // Building the ring moves the player to its boosters; the network numbers are taken from the eye.
                        Vec3 eye = eye();
                        player.teleportTo(level, eye.x, eye.y, eye.z, 0, 0);
                        buildNanos = System.nanoTime() - started;
                        Arffornia.LOGGER.info("Perf benchmark built {} masters in {} ms", layout.machineCount(), buildNanos / 1_000_000);
                        next(Phase.WARMUP);
                    }
                }
                case WARMUP -> {
                    if (phaseTick >= WARMUP_TICKS) {
                        workingAtStart = layout.working(level);
                        TimeTracker.BLOCK_ENTITY_UPDATE.reset();
                        TimeTracker.BLOCK_ENTITY_UPDATE.enable(3600);
                        next(Phase.MEASURE);
                    }
                }
                case MEASURE -> {
                    measured.add(nanos);
                    if (phaseTick % TRACKER_WINDOW == 0) {
                        readTracker();
                    }
                    if (phaseTick >= MEASURE_TICKS) {
                        workingAtEnd = layout.working(level);
                        statesAtEnd = layout.states(level);
                        write();
                        finish();
                    }
                }
                case DONE -> {
                }
            }
        }

        private void next(Phase to) {
            phase = to;
            phaseTick = 0;
        }

        private void finish() {
            phase = Phase.DONE;
            TimeTracker.BLOCK_ENTITY_UPDATE.reset();
            for (ChunkPos chunk : chunks) {
                level.setChunkForced(chunk.x, chunk.z, false);
            }
        }

        private void readTracker() {
            Map<String, Integer> counts = new TreeMap<>();
            for (ObjectTimings<BlockEntity> timing : TimeTracker.BLOCK_ENTITY_UPDATE.getTimingData()) {
                BlockEntity entity = timing.getObject().get();
                if (entity == null) {
                    continue;
                }
                String type = typeOf(entity);
                // getAverageTimings divides the 99 slots' sum by 99; the window filled 98 of them.
                double perTick = timing.getAverageTimings() * 99 / TRACKER_WINDOW;
                entityNanos.computeIfAbsent(type, key -> new ArrayList<>()).add(perTick);
                counts.merge(type, 1, Integer::sum);
            }
            counts.forEach((type, count) -> entityCounts.merge(type, count, Math::max));
            TimeTracker.BLOCK_ENTITY_UPDATE.reset();
            TimeTracker.BLOCK_ENTITY_UPDATE.enable(3600);
        }

        private void drainPackets(boolean count) {
            Object message;
            while ((message = channel.readOutbound()) != null) {
                if (count && message instanceof Packet<?> packet) {
                    countPacket(packet);
                }
            }
        }

        @SuppressWarnings("unchecked")
        private void countPacket(Packet<?> packet) {
            if (packet instanceof BundlePacket<?> bundle) {
                for (Packet<?> sub : bundle.subPackets()) {
                    countPacket(sub);
                }
                return;
            }
            String key = packet.getClass().getSimpleName();
            if (packet instanceof ClientboundBlockEntityDataPacket data) {
                BlockEntity entity = level.isLoaded(data.getPos()) ? level.getBlockEntity(data.getPos()) : null;
                key = "be_data:" + (entity == null ? "unknown" : typeOf(entity));
            } else if (packet instanceof ClientboundCustomPayloadPacket custom) {
                key = "payload:" + custom.payload().type().id();
            }
            long bytes;
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess(), ConnectionType.NEOFORGE);
            try {
                protocol.codec().encode(buf, (Packet<? super ClientGamePacketListener>) packet);
                bytes = buf.writerIndex();
            } catch (RuntimeException e) {
                bytes = -1;
            } finally {
                buf.release();
            }
            long[] totals = packets.computeIfAbsent(key, k -> new long[3]);
            totals[0]++;
            if (bytes >= 0) {
                totals[1] += bytes;
            } else {
                totals[2]++;
            }
        }

        private static String typeOf(BlockEntity entity) {
            return String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()));
        }

        private void write() throws IOException {
            JsonObject root = new JsonObject();
            root.addProperty("schema", 1);
            root.addProperty("kind", "server");
            root.addProperty("time", Instant.now().toString());
            root.addProperty("commit", System.getProperty("arffornia.perf.commit", "unknown"));
            JsonObject env = new JsonObject();
            env.addProperty("java", System.getProperty("java.version"));
            env.addProperty("cpus", Runtime.getRuntime().availableProcessors());
            env.addProperty("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
            env.addProperty("max_heap_mb", Runtime.getRuntime().maxMemory() >> 20);
            root.add("env", env);

            JsonObject scenario = new JsonObject();
            scenario.addProperty("smelters", SMELTERS);
            scenario.addProperty("masters", layout.machineCount());
            scenario.addProperty("forced_chunks", chunks.size());
            scenario.addProperty("view_distance", VIEW_DISTANCE);
            scenario.addProperty("build_ms", buildNanos / 1e6);
            JsonObject masters = new JsonObject();
            layout.masters().forEach((type, list) -> {
                JsonObject group = new JsonObject();
                group.addProperty("count", list.size());
                group.addProperty("working_at_start", workingAtStart.getOrDefault(type, 0));
                group.addProperty("working_at_end", workingAtEnd.getOrDefault(type, 0));
                group.addProperty("watched_by_player", list.stream().filter(pos -> level.getChunkSource().chunkMap
                        .getPlayers(new ChunkPos(pos), false).contains(player)).count());
                JsonObject states = new JsonObject();
                statesAtEnd.getOrDefault(type, Map.of()).forEach(states::addProperty);
                group.add("states_at_end", states);
                masters.add(type, group);
            });
            scenario.add("masters_by_type", masters);
            JsonObject ticks = new JsonObject();
            ticks.addProperty("settle", SETTLE_TICKS);
            ticks.addProperty("baseline", BASELINE_TICKS);
            ticks.addProperty("warmup", WARMUP_TICKS);
            ticks.addProperty("measure", MEASURE_TICKS);
            scenario.add("ticks", ticks);
            root.add("scenario", scenario);

            JsonObject mspt = new JsonObject();
            mspt.add("baseline", stats(baseline));
            mspt.add("loaded", stats(measured));
            mspt.addProperty("delta_median_ms", round(percentile(measured, 0.5) - percentile(baseline, 0.5)));
            mspt.addProperty("delta_mean_ms", round(mean(measured) - mean(baseline)));
            root.add("mspt", mspt);

            JsonObject entities = new JsonObject();
            entityNanos.forEach((type, samples) -> {
                JsonObject group = new JsonObject();
                int count = entityCounts.getOrDefault(type, 0);
                double meanUs = samples.stream().mapToDouble(Double::doubleValue).average().orElse(0) / 1000;
                List<Double> sorted = samples.stream().sorted().toList();
                group.addProperty("count", count);
                group.addProperty("mean_us_per_entity", round(meanUs));
                group.addProperty("p95_us_per_entity", round(sorted.get((int) Math.min(sorted.size() - 1, sorted.size() * 0.95)) / 1000));
                group.addProperty("total_us_per_tick", round(meanUs * count));
                entities.add(type, group);
            });
            root.add("block_entities", entities);

            JsonObject network = new JsonObject();
            double seconds = MEASURE_TICKS / 20.0;
            long totalBytes = packets.values().stream().mapToLong(t -> t[1]).sum();
            network.addProperty("note", "uncompressed clientbound bytes to one player in the middle of the factory");
            network.addProperty("bytes_per_second", round(totalBytes / seconds));
            JsonObject byKind = new JsonObject();
            packets.forEach((key, totals) -> {
                JsonObject group = new JsonObject();
                group.addProperty("packets_per_second", round(totals[0] / seconds));
                group.addProperty("bytes_per_second", round(totals[1] / seconds));
                if (totals[2] > 0) {
                    group.addProperty("unmeasured_packets", totals[2]);
                }
                byKind.add(key, group);
            });
            network.add("by_kind", byKind);
            root.add("network", network);

            Path out = Path.of(System.getProperty(OUT));
            Files.createDirectories(out.toAbsolutePath().getParent());
            Files.writeString(out, new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n", StandardCharsets.UTF_8);
            Arffornia.LOGGER.info("Perf benchmark wrote {}", out.toAbsolutePath());
        }

        private static JsonObject stats(List<Long> nanos) {
            JsonObject stats = new JsonObject();
            stats.addProperty("ticks", nanos.size());
            stats.addProperty("mean_ms", round(mean(nanos)));
            stats.addProperty("median_ms", round(percentile(nanos, 0.5)));
            stats.addProperty("p95_ms", round(percentile(nanos, 0.95)));
            stats.addProperty("max_ms", round(nanos.stream().mapToLong(Long::longValue).max().orElse(0) / 1e6));
            stats.addProperty("tps", round(Math.min(20, 1000 / Math.max(50, mean(nanos)))));
            JsonArray worst = new JsonArray();
            long[] sorted = nanos.stream().mapToLong(Long::longValue).sorted().toArray();
            Arrays.stream(sorted, Math.max(0, sorted.length - 5), sorted.length).forEach(n -> worst.add(round(n / 1e6)));
            stats.add("worst_ms", worst);
            return stats;
        }

        private static double mean(List<Long> nanos) {
            return nanos.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        }

        private static double percentile(List<Long> nanos, double q) {
            if (nanos.isEmpty()) {
                return 0;
            }
            long[] sorted = nanos.stream().mapToLong(Long::longValue).sorted().toArray();
            return sorted[(int) Math.min(sorted.length - 1, sorted.length * q)] / 1e6;
        }

        private static double round(double value) {
            return Math.round(value * 1000) / 1000.0;
        }
    }
}
