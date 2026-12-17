package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlockEntity;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The performance benchmark's factory (spec 032): many working Smelters, Tunnel Kilns across chunk borders, Settling
 * Tanks, a Heliostat Field, a running Particle Accelerator ring and a finished Space Elevator, built through the same
 * helpers as the dev scenes. The server benchmark ({@code make perf}) times its ticks; the client benchmark
 * ({@code make perf-client}, scene {@code perf}) times frames from fixed views of it.
 */
public final class PerfScenario {
    public static final int DEFAULT_SMELTERS = 50;
    public static final int KILNS = 4;
    public static final int TANKS = 2;
    private static final int UPKEEP_TICKS = 20;
    private static final int SMELTER_COLUMNS = 10;
    private static final int SMELTER_SPACING = 6;
    /** Bench-local positions of each group, chosen so no two footprints overlap and kilns cross chunk borders. */
    private static final BlockPos KILN_ROW = new BlockPos(14, 0, 40);
    private static final BlockPos TANK_ROW = new BlockPos(74, 0, 4);
    private static final BlockPos HELIOSTAT = new BlockPos(100, 0, 20);
    private static final BlockPos ELEVATOR = new BlockPos(75, 0, 40);
    private static final BlockPos ACCELERATOR = new BlockPos(142, 0, 0);
    /** Bench-local corners of everything above, with a margin; the harness keeps these chunks loaded. */
    private static final BlockPos AREA_MIN = new BlockPos(-8, 0, -8);
    private static final BlockPos AREA_MAX = new BlockPos(172, 0, 66);

    /** What was built: masters by block entity type id, and the world-space centre of the factory. */
    public record Layout(BlockPos origin, Map<String, List<BlockPos>> masters, Vec3 centre, Vec3 elevatorTower) {
        public int machineCount() {
            return masters.values().stream().mapToInt(List::size).sum();
        }

        /** Masters of each type by state right now ({@code RUNNING}, {@code OUTPUT_FULL}...; {@code standing} for the tower). */
        public Map<String, Map<String, Integer>> states(ServerLevel level) {
            Map<String, Map<String, Integer>> states = new LinkedHashMap<>();
            masters.forEach((type, positions) -> positions.forEach(pos -> states.computeIfAbsent(type, key -> new java.util.TreeMap<>())
                    .merge(level.isLoaded(pos) ? stateOf(level.getBlockEntity(pos)) : "unloaded", 1, Integer::sum)));
            return states;
        }

        /** Masters of each type doing work right now (recipe running, mirrors heating, tower standing). */
        public Map<String, Integer> working(ServerLevel level) {
            Map<String, Integer> working = new LinkedHashMap<>();
            masters.forEach((type, positions) -> working.put(type,
                    (int) positions.stream().filter(pos -> level.isLoaded(pos) && isWorking(level.getBlockEntity(pos))).count()));
            return working;
        }

        public List<ChunkPos> chunks() {
            List<ChunkPos> chunks = new ArrayList<>();
            BlockPos min = origin.offset(AREA_MIN);
            BlockPos max = origin.offset(AREA_MAX);
            for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
                for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                    chunks.add(new ChunkPos(x, z));
                }
            }
            return chunks;
        }
    }

    private PerfScenario() {
    }

    /** Noon, no weather, no mobs, and a scene progression on the player, as the dev scenes start. */
    public static void prepare(MinecraftServer server, ServerLevel level, ServerPlayer player) {
        SceneBuilder.prepareWorld(server, level, player);
    }

    /** At least nine masters in ten working: the client views wait for it before timing frames. */
    public static Predicate<MinecraftServer> mostlyWorking(Layout layout) {
        return server -> layout.working(server.overworld()).values().stream().mapToInt(Integer::intValue).sum() * 10
                >= layout.machineCount() * 9;
    }

    public static List<ChunkPos> chunksAround(BlockPos origin) {
        return new Layout(origin, Map.of(), Vec3.ZERO, Vec3.ZERO).chunks();
    }

    /** Builds the factory with its south-west corner at {@code origin} (the first air block above flat ground). */
    public static Layout build(MinecraftServer server, ServerLevel level, ServerPlayer player, BlockPos origin, int smelters) {
        Map<String, List<BlockPos>> masters = new LinkedHashMap<>();

        SceneBuilder.registerSmelterRecipe(server);
        for (int i = 0; i < smelters; i++) {
            BlockPos ground = origin.offset(i % SMELTER_COLUMNS * SMELTER_SPACING, 0, i / SMELTER_COLUMNS * SMELTER_SPACING);
            SceneBuilder.smelter(level, player, ground, "perf_smelter", true);
            record(level, masters, ground.above());
        }
        for (int i = 0; i < KILNS; i++) {
            BlockPos ground = origin.offset(KILN_ROW).offset(0, 0, i * 6);
            SceneBuilder.tunnelKiln(server, level, player, ground);
            record(level, masters, ground.offset(-6, 2, 0));
        }
        for (int i = 0; i < TANKS; i++) {
            BlockPos ground = origin.offset(TANK_ROW).offset(i * 8, 0, 0);
            SceneBuilder.settlingTank(level, player, ground);
            record(level, masters, new BlockPos(ground.getX(), ground.getY() + 3, ground.getZ() + 2));
        }
        BlockPos heliostat = origin.offset(HELIOSTAT);
        HeliostatScene.build(level, player, heliostat);
        record(level, masters, heliostat.above(6));
        BlockPos accelerator = origin.offset(ACCELERATOR);
        AcceleratorFxScene.Ring ring = AcceleratorFxScene.runningRing(level, player, accelerator);
        record(level, masters, accelerator.above());
        BlockPos elevator = origin.offset(ELEVATOR);
        ElevatorScene.place(level, player, elevator, ElevatorPhases.LAST);
        record(level, masters, elevator);

        Vec3 centre = Vec3.atCenterOf(origin.offset((AREA_MIN.getX() + AREA_MAX.getX()) / 2, 4, (AREA_MIN.getZ() + AREA_MAX.getZ()) / 2));
        Vec3 tower = Vec3.atCenterOf(elevator).add(0, 27, ElevatorLayout.CENTRE_Z);
        Layout layout = new Layout(origin, masters, centre, tower);
        // LOWEST and registered after the benchmark's own LOWEST listener, so the upkeep runs after the tick is timed.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ServerTickEvent.Post.class, event -> {
            if (event.getServer().getTickCount() % UPKEEP_TICKS == 0) {
                upkeep(level, layout, ring);
            }
        });
        return layout;
    }

    /**
     * The benchmark's supply lines: raw iron in, products out, energy full, the ring powered, so every machine keeps working for the
     * whole run. The benchmark measures machines, not logistics.
     */
    private static void upkeep(ServerLevel level, Layout layout, AcceleratorFxScene.Ring ring) {
        InjectorBlockEntity injector = ring.injector();
        if (injector.isRemoved()) {
            return;
        }
        AcceleratorFxScene.keepRunning(level, ring);
        layout.masters().values().forEach(positions -> positions.forEach(pos -> {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof MachineBlockEntity machine && machine != injector) {
                IItemHandler output = machine.itemView(SideMode.OUTPUT);
                for (int slot = 0; slot < output.getSlots(); slot++) {
                    output.extractItem(slot, Integer.MAX_VALUE, false);
                }
                IEnergyStorage energy = machine.energyView(SideMode.INPUT);
                while (energy.receiveEnergy(Integer.MAX_VALUE, false) > 0) {
                }
                if (machine instanceof TunnelKilnBlockEntity) {
                    machine.itemView(SideMode.INPUT).insertItem(0, new ItemStack(Items.RAW_IRON, 64), false);
                }
            }
        }));
    }

    /**
     * Timed client views ({@code _fps}): the whole factory from above, the Smelter field close, the tower, and the same
     * eye looking at the empty sky, whose difference with the others is the factory's frame cost.
     */
    public static List<Shot> views(Layout layout, Predicate<MinecraftServer> ready) {
        Vec3 smelters = Vec3.atCenterOf(layout.origin()).add(27, 2, 12);
        Vec3 overview = layout.centre().add(-40, 45, -70);
        Vec3 towerEye = layout.elevatorTower().add(-30, -10, -50);
        List<Shot> shots = new ArrayList<>();
        shots.add(new Shot("perf_sky" + Shot.FPS_SUFFIX, overview, overview.add(0, 60, -10), Optional.empty(), ready));
        shots.add(new Shot("perf_overview" + Shot.FPS_SUFFIX, overview, layout.centre(), Optional.empty(), ready));
        shots.add(new Shot("perf_smelters" + Shot.FPS_SUFFIX, smelters.add(-12, 10, -18), smelters, Optional.empty(), ready));
        shots.add(new Shot("perf_elevator" + Shot.FPS_SUFFIX, towerEye, layout.elevatorTower(), Optional.empty(), ready));
        return shots;
    }

    static String stateOf(BlockEntity entity) {
        if (entity instanceof InjectorBlockEntity injector) {
            return injector.runState().name();
        }
        if (entity instanceof MachineBlockEntity machine) {
            return machine.status().name();
        }
        return isWorking(entity) ? "WORKING" : "IDLE";
    }

    static boolean isWorking(BlockEntity entity) {
        if (entity instanceof InjectorBlockEntity injector) {
            return injector.isRunning();
        }
        if (entity instanceof MachineBlockEntity machine) {
            return machine.status() == MachineStatus.RUNNING;
        }
        if (entity instanceof ReceiverBlockEntity receiver) {
            return receiver.heat() > 0;
        }
        return entity instanceof SpaceElevatorBlockEntity elevator && elevator.phase() == ElevatorPhases.LAST;
    }

    private static void record(ServerLevel level, Map<String, List<BlockPos>> masters, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            throw new IllegalStateException("no block entity at " + pos + " (" + level.getBlockState(pos) + ")");
        }
        String type = String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()));
        masters.computeIfAbsent(type, key -> new ArrayList<>()).add(pos.immutable());
    }
}
