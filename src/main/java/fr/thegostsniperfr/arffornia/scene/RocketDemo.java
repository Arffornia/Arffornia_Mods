package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.level.levelgen.Heightmap;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.compat.create.QuayLine;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * {@code make rocket-demo}: a level clearing in a generated landscape, late in the afternoon, to play by hand as any
 * player: no operator rights, nothing to mine. The player holds the kit and what its three phases cost, and chooses
 * among the first goals of the real progression, with their names, unlocks and deliveries. What the first goal asks for
 * comes in the inventory; what the next ones ask for lies in the chest of a Create belt that feeds a quay. The second
 * goal opens stage 3, so the site grows and the boosters fly from the third launch.
 */
public final class RocketDemo {
    public static final String SCENE = "rocket_demo";
    /** Found once by reading the noise of many seeds: level ground in a meadow, water in front, hills behind. */
    public static final long SEED = 8;
    private static final int SPOT_X = -368, SPOT_Z = -148;
    /** From the clearing towards the water. */
    private static final Direction FRONT = Direction.SOUTH;
    private static final int LATE_AFTERNOON = 12_100, CHECK_TICKS = 10, STAGE_AFTER = 2, OPENED_STAGE = 3;
    private static final int HALF_WIDE = 45, HALF_DEEP = 45, STAND_AHEAD = 12;

    /** As the website publishes it; {@code asks} and {@code unlocks} are item ids, the first with a count. */
    private record Goal(String key, int stage, String en, String fr, List<String> requires, List<String> asks, List<String> unlocks) {
    }

    private static final List<Goal> GOALS = List.of(
            new Goal("tutorial/first_power", 1, "First power", "Première énergie", List.of(), List.of("create:andesite_alloy 32"), List.of("create:hand_crank")),
            new Goal("tutorial/water_power", 1, "Water power", "La force de l'eau", List.of(), List.of("arffornia:tarred_plank 16"), List.of("create:water_wheel")),
            new Goal("tutorial/first_automation", 1, "First automation", "Première automatisation", List.of("tutorial/first_power"),
                    List.of("arffornia:drive_core 8", "arffornia:osmium_lattice 8", "create:shaft 1"), List.of("create:mechanical_mixer", "create:mechanical_press")),
            new Goal("tutorial/ore_doubling", 1, "Ore doubling", "Doubler ses minerais", List.of("tutorial/first_automation"),
                    List.of("mekanism:ingot_osmium 64"), List.of("mekanism:enrichment_chamber", "mekanism:metallurgic_infuser", "mekanism:steel_casing")),
            new Goal("create/item_drain", 2, "Saw and Spill", "Scie et vidange", List.of("tutorial/water_power"),
                    List.of("create:whisk 13"), List.of("create:chute", "create:fluid_pipe", "create:item_drain", "create:mechanical_saw")),
            new Goal("mekanism/basic_universal_cable", 2, "Wired Up", "Tout est câblé", List.of("tutorial/first_automation"), List.of("mekanism:basic_control_circuit 51"),
                    List.of("mekanism:basic_mechanical_pipe", "mekanism:basic_thermodynamic_conductor", "mekanism:basic_tier_installer", "mekanism:basic_universal_cable")),
            new Goal("mekanism/precision_sawmill", 2, "Mekanism Fundamentals", "Les fondamentaux Mekanism", List.of("tutorial/first_automation"),
                    List.of("mekanism:elite_control_circuit 51"), List.of("mekanism:combiner", "mekanism:crusher", "mekanism:osmium_compressor", "mekanism:precision_sawmill")));

    @Nullable
    private static String supplied;
    @Nullable
    private static QuayLine line;
    /** The post the line was laid for. */
    @Nullable
    private static ElevatorAt fed;
    private static volatile boolean isReady;

    private record ElevatorAt(BlockPos post, Direction facing) {
    }

    private RocketDemo() {
    }

    public static void start(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        SceneBuilder.prepareWorld(server, level, player);
        level.setDayTime(LATE_AFTERNOON);
        publish(server, player);
        level.getChunk(SPOT_X >> 4, SPOT_Z >> 4);
        BlockPos spot = level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR, new BlockPos(SPOT_X, 0, SPOT_Z));
        DemoGround.level(level, spot, FRONT, HALF_WIDE, HALF_DEEP);
        BlockPos stand = spot.relative(FRONT, STAND_AHEAD);
        player.setGameMode(Boolean.getBoolean("arffornia.scene.creative") ? GameType.CREATIVE : GameType.SURVIVAL);
        player.teleportTo(level, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, FRONT.getOpposite().toYRot(), 0);
        player.setRespawnPosition(level.dimension(), stand, FRONT.getOpposite().toYRot(), true, false);
        player.getInventory().clearContent();
        // All at once: the game would otherwise tell of new recipes at every step.
        player.awardRecipes(server.getRecipeManager().getRecipes());
        give(player, ModBlocks.SPACE_ELEVATOR.get().asItem(), 1);
        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            ElevatorPhases.cost(phase).forEach(cost -> give(player, cost.item(), cost.count()));
        }
        give(player, Items.COOKED_BEEF, 32);
        isReady = true;
    }

    /** The world is prepared and the player stands in it. */
    public static boolean isReady() {
        return isReady;
    }

    /** Puts the goals on the in-memory website, in the player's language, and starts the team on its first evening. */
    private static void publish(MinecraftServer server, ServerPlayer player) {
        InMemoryProgressionBackend website = ProgressionBackends.fake();
        String language = player.clientInformation().language();
        int id = 9000;
        for (Goal goal : GOALS) {
            website.putModelMilestone(new ArfforniaApiDtos.ModelMilestone(goal.key(), goal.stage(), goal.requires(), Map.of("en", goal.en(), "fr", goal.fr()),
                    goal.unlocks().stream().map(item -> new ArfforniaApiDtos.ModelItem(item, 1)).toList(),
                    new ArfforniaApiDtos.ModelValidation(goal.asks().stream().map(ask -> ask.split(" ")).map(ask -> new ArfforniaApiDtos.ModelItem(ask[0], Integer.parseInt(ask[1]))).toList())));
            website.putMilestone(new ArfforniaApiDtos.MilestoneDetails(id++, goal.key(), language.startsWith("fr") ? goal.fr() : goal.en(), "", goal.stage(), goal.stage(), 0,
                    goal.unlocks().stream().map(item -> new ArfforniaApiDtos.MilestoneUnlock(item, item, null)).toList(),
                    goal.asks().stream().map(ask -> ask.split(" ")).map(ask -> new ArfforniaApiDtos.MilestoneRequirement(ask[0], ask[0], Integer.parseInt(ask[1]))).toList()));
        }
        long team = Progressions.activeProgressionOf(player);
        website.linkPlayer(player.getUUID(), team).setOpenStage(team, 1);
        ProgressionModels.apply(server, ProgressionModel.of(website.model(), "demo"));
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
    }

    /** Lays the belt beside the finished site, supplies each goal as it is chosen, and opens the stage after the second. */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_TICKS != 0 || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        ProgressionSnapshot team = Progressions.find(server, Progressions.activeProgressionOf(player)).orElse(null);
        if (team == null) {
            return;
        }
        ServerLevel level = server.overworld();
        SpaceElevatorBlockEntity.loaded(server, team.id()).filter(elevator -> elevator.phase() >= ElevatorPhases.LAST).ifPresent(elevator -> {
            ElevatorAt here = new ElevatorAt(elevator.getBlockPos(), elevator.facing());
            if (!here.equals(fed) && ModList.get().isLoaded("create")) {
                if (line != null) {
                    line.remove(level);
                    if (!team.completedKeys().isEmpty()) {
                        supplied = null;
                    }
                }
                fed = here;
                line = linesOf(elevator).getFirst();
                line.build(level);
            } else if (line != null) {
                line.keepTurning(level);
            }
        });
        if (team.completedKeys().size() >= STAGE_AFTER && team.openStage() < OPENED_STAGE) {
            ProgressionBackends.fake().setOpenStage(team.id(), OPENED_STAGE);
            Progressions.store(server, new ProgressionSnapshot(team.id(), team.completedMilestones(), null, false, team.completedKeys(), OPENED_STAGE));
        }
        if (team.hasOpenTarget() && team.targetKey() != null && !team.targetKey().equals(supplied)) {
            supplied = team.targetKey();
            GOALS.stream().filter(goal -> goal.key().equals(supplied)).findFirst().ifPresent(goal -> supply(level, player, goal, team.completedKeys().isEmpty()));
        }
    }

    private static void supply(ServerLevel level, ServerPlayer player, Goal goal, boolean isFirst) {
        if (line != null) {
            line.empty(level);
        }
        SyncedProgressionState.setWhereToDeliver(isFirst || line == null ? null : Component.translatable("hud.arffornia.target.demo_chest"));
        for (String ask : goal.asks()) {
            String[] part = ask.split(" ");
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(part[0]));
            int count = Integer.parseInt(part[1]);
            if (!isFirst && line != null && level.getBlockEntity(line.chest()) instanceof ChestBlockEntity chest) {
                ItemHandlerHelper.insertItemStacked(new InvWrapper(chest), new ItemStack(item, count), false);
            } else {
                give(player, item, count);
            }
        }
    }

    /** The belt and its chest, for a run that fails. */
    public static String describe(MinecraftServer server) {
        return server.submit(() -> line == null ? "no line" : line.describe(server.overworld()) + ", chest "
                + (server.overworld().getBlockEntity(line.chest()) instanceof ChestBlockEntity chest ? chest.getItem(0) : "gone")).join();
    }

    /** The belts that fit beside the quay ports, at whatever level the site is or will be. */
    public static List<QuayLine> linesOf(SpaceElevatorBlockEntity elevator) {
        BlockPos post = elevator.getBlockPos();
        return ElevatorLayout.itemPorts(elevator.level()).stream().map(port -> ElevatorLayout.toWorld(post, elevator.facing(), port))
                .flatMap(port -> Direction.Plane.HORIZONTAL.stream().flatMap(out -> Stream.of(out.getClockWise(), out.getCounterClockWise()).map(drive -> new QuayLine(port, out, drive))))
                .filter(line -> line.cells().stream().map(cell -> ElevatorLayout.toLocal(post, elevator.facing(), cell)).allMatch(RocketDemo::isOnlyFloor)).toList();
    }

    /** Bare ground or painted floor, the same at every level of the site. */
    private static boolean isOnlyFloor(BlockPos local) {
        long painted = IntStream.rangeClosed(0, RocketSite.LAST_LEVEL).filter(level -> ElevatorLayout.isCell(level, ElevatorPhases.LAST, local)).count();
        return (painted == 0 || painted > RocketSite.LAST_LEVEL)
                && IntStream.rangeClosed(0, RocketSite.LAST_LEVEL).noneMatch(level -> ElevatorLayout.isPart(level, ElevatorPhases.LAST, local));
    }

    private static void give(ServerPlayer player, Item item, int count) {
        for (int left = count; left > 0; left -= item.getDefaultMaxStackSize()) {
            ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }
}
