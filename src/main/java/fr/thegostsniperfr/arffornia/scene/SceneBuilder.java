package fr.thegostsniperfr.arffornia.scene;

import java.util.Map;
import java.util.HashMap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.tutorial.SandboxMilestones;
import fr.thegostsniperfr.arffornia.tutorial.PlotMarkers;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankBlockEntity;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Builds the named scenes of the dev screenshot harness ({@code make scene}) in a flat world, the way a player would:
 * place the trigger blocks, fill in what the structure's own {@code missing()} asks for, then use the Wrench. Never
 * reached in normal play: only {@code SceneRun} calls it, and only under {@code -Darffornia.scene}.
 */
public final class SceneBuilder {
    /** The milestone the scene progression has completed; the recipe pack fixture gates its alloys on it. */
    public static final String SCENE_MILESTONE = "alloy_furnace";
    private static final long PROGRESSION_ID = 990_001L;
    private static final int SPACING = 24;
    private static final int SMELTER_APART = 160;

    /**
     * One screenshot: the camera eye, the point it looks at, an optional menu to open first, a condition the server
     * must meet before the shot is taken, what to change in the world before it (time, weather), whether the HUD
     * shows, and how many frames to take {@link #FRAME_TICKS} apart from that moment (an animation, {@code name_00.png}...).
     */
    public record Shot(String name, Vec3 eye, Vec3 target, Optional<BlockPos> openMenu, Predicate<MinecraftServer> ready,
                       Consumer<MinecraftServer> setup, boolean gui, int frames) {
        public static final int FRAME_TICKS = 2;
        /**
         * A shot whose name ends with this first times a few hundred frames of its settled view, written to
         * {@code fps.txt}, so two builds can be compared on the same view.
         */
        public static final String FPS_SUFFIX = "_fps";
        /** A shot whose name ends with this times its screen's first frames, from before the screen opens. */
        public static final String OPENING_SUFFIX = "_opening";

        public Shot(String name, Vec3 eye, Vec3 target, Optional<BlockPos> openMenu, Predicate<MinecraftServer> ready,
                    Consumer<MinecraftServer> setup, boolean gui) {
            this(name, eye, target, openMenu, ready, setup, gui, 1);
        }

        public Shot(String name, Vec3 eye, Vec3 target, Optional<BlockPos> openMenu, Predicate<MinecraftServer> ready) {
            this(name, eye, target, openMenu, ready, server -> {
            }, false);
        }
    }

    private SceneBuilder() {
    }

    public static List<String> names() {
        return List.of("smelter", "alloy_furnace", "alloy_craft", "heliostat", "settling_tank", "tunnel_kiln", "tour", "accelerator", "accelerator_fx", "accelerator_rings", "elevator", "hand_blocks", "ports", "port_faces", "hand_machines", "machine_smelter", MachineLifeScene.SMOKE, MachineLifeScene.PORT, MachineLifeScene.SIGNS, "machine_assembler", "machine_brick", "perf", "rocket", "rocket_details", "rocket_levels", "rocket_teams", "rocket_night", "rocket_fps", "rocket_live", "rocket_sound", "rocket_play", "rocket_view", LaunchLandScene.SCENE, IslandWalkScene.SCENE, "rocket_film", "rocket_far", "rocket_bench", "rocket_bench_quick", "smelter_screen", "fire", "first_open", "gifts", "guide_labels", ChoiceScene.SCENE, CosmeticsScene.SCENE, CosmeticsScene.FPS_SCENE, "all");
    }

    /** Where the client pins the Space Elevator's placement preview for this shot, if it shows one. */
    public static Optional<BlockPos> elevatorPreviewSite(Shot shot) {
        return shot.name().startsWith(ElevatorScene.PREVIEW) ? Optional.of(ElevatorScene.previewSite(shot)) : Optional.empty();
    }

    public static List<Shot> build(MinecraftServer server, String scene) {
        ServerLevel level = server.overworld();
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        prepareWorld(server, level, player);
        BlockPos origin = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.ZERO);
        List<Shot> shots = new ArrayList<>();
        int slot = 0;
        if (scene.equals("smelter") || scene.equals("all")) {
            shots.addAll(smelter(level, player, origin.offset(SPACING * slot, 0, 0), "smelter_idle", false));
            // the working one stands beyond the render distance of the idle one's shots, so each shot shows one machine
            shots.addAll(smelter(level, player, origin.offset(SPACING * slot++, 0, SMELTER_APART), "smelter_working", true));
        }
        if (scene.equals("alloy_furnace") || scene.equals("all")) {
            shots.addAll(alloyFurnace(level, player, origin.offset(SPACING * slot++, 0, 0), "alloy2_idle", 2, false));
            shots.addAll(alloyFurnace(level, player, origin.offset(SPACING * slot++, 0, 0), "alloy2_working", 2, true));
            shots.addAll(alloyFurnace(level, player, origin.offset(SPACING * slot++, 0, 0), "alloy3_idle", 3, false));
            shots.addAll(alloyFurnace(level, player, origin.offset(SPACING * slot++, 0, 0), "alloy3_working", 3, true));
            shots.addAll(hologram(level, player, origin.offset(SPACING * slot++, 0, 0)));
        }
        if (scene.equals("alloy_craft") || scene.equals("all")) {
            shots.addAll(alloyCraft(level, player, origin.offset(SPACING * slot++, 0, 0)));
        }
        if (scene.equals("settling_tank") || scene.equals("all")) {
            shots.addAll(settlingTank(level, player, origin.offset(SPACING * slot++, 0, 0)));
        }
        if (scene.equals("tunnel_kiln") || scene.equals("all")) {
            shots.addAll(tunnelKiln(server, level, player, origin.offset(SPACING * slot++, 0, 0)));
        }
        if (scene.equals("heliostat") || scene.equals("all")) {
            shots.addAll(HeliostatScene.build(level, player, origin.offset(SPACING * slot++ + 16, 0, 0)));
        }
        if (scene.equals("accelerator") || scene.equals("all")) {
            shots.addAll(AcceleratorScene.build(level, player, origin.offset(SPACING * slot + 48, 0, 0)));
        }
        if (scene.equals("accelerator_fx")) {
            shots.addAll(AcceleratorFxScene.run(level, player, origin));
        }
        if (scene.equals("accelerator_rings")) {
            shots.addAll(AcceleratorFxScene.fiveRings(level, player, origin));
        }
        if (scene.startsWith("zone:")) {
            shots.addAll(ZoneScene.build(server, level, scene.substring("zone:".length())));
        }
        if (scene.equals("smelter_screen")) {
            shots.addAll(smelterScreen(level, player, origin));
        }
        if (scene.equals("fire")) {
            shots.addAll(fire(level, player, origin));
        }
        if (scene.equals("first_open")) {
            shots.addAll(firstOpen(level, player, origin));
        }
        if (scene.equals("elevator")) {
            shots.addAll(ElevatorScene.build(server, level, player, origin));
        }
        if (scene.equals("hand_blocks")) {
            shots.addAll(HandBlocksScene.build(level, origin));
        }
        if (scene.equals("ports")) {
            shots.addAll(PortsScene.build(level, player, origin));
        }
        if (scene.equals("port_faces")) {
            shots.addAll(PortFacesScene.build(level, player, origin));
        }
        if (scene.equals("hand_machines")) {
            shots.addAll(HandMachinesScene.build(level, player, origin));
        }
        if (scene.equals("rocket")) {
            shots.addAll(RocketScene.pictures(level, player, origin));
        }
        if (scene.equals("rocket_details")) {
            shots.addAll(RocketScene.details(level, player, origin));
        }
        if (scene.equals("rocket_night")) {
            shots.addAll(RocketScene.night(level, player, origin));
        }
        if (scene.equals("rocket_levels")) {
            shots.addAll(RocketScene.levels(level, player, origin));
        }
        if (scene.equals("rocket_teams")) {
            shots.addAll(RocketScene.teams(level, player, origin));
        }
        if (scene.equals("rocket_film")) {
            shots.addAll(RocketScene.film(level, player, origin));
        }
        if (scene.equals("rocket_play")) {
            shots.addAll(RocketScene.play(level, player, origin));
        }
        if (scene.equals(LaunchLandScene.SCENE)) {
            shots.addAll(LaunchLandScene.build(level, player, origin));
        }
        if (scene.equals(IslandWalkScene.SCENE)) {
            shots.addAll(IslandWalkScene.build(player));
        }
        if (scene.equals("rocket_view")) {
            shots.addAll(RocketScene.view(level, player, origin));
        }
        if (scene.equals("rocket_sound")) {
            shots.addAll(RocketScene.sound(level, player, origin));
            shots.addAll(MachineModelsScene.sound(level, player, origin.offset(800, 0, 0)));
        }
        if (scene.equals(FarLaunchScene.NAME)) {
            shots.addAll(FarLaunchScene.build(level, player));
        }
        if (scene.equals("rocket_live")) {
            shots.addAll(RocketScene.live(level, player, origin));
        }
        if (scene.startsWith("rocket_bench")) {
            shots.addAll(RocketScene.bench(level, player, origin, scene.endsWith("quick")));
        }
        if (scene.equals("rocket_fps")) {
            shots.addAll(RocketScene.timings(level, player, origin));
        }
        if (scene.equals(StageOpeningScene.SCENE)) {
            shots.addAll(StageOpeningScene.build(level, player, origin));
        }
        if (scene.equals("guide_labels")) {
            shots.addAll(GuideLabelsScene.build(level, player, origin));
        }
        if (scene.equals(ChoiceScene.SCENE)) {
            shots.addAll(ChoiceScene.build(origin));
        }
        if (scene.equals(CosmeticsScene.SCENE)) {
            shots.addAll(CosmeticsScene.build(level, player, origin));
        }
        if (scene.equals(CosmeticsScene.FPS_SCENE)) {
            shots.addAll(CosmeticsScene.crowd(level, origin));
        }
        if (scene.equals("gifts")) {
            shots.addAll(GiftScene.build(player, origin));
        }
        if (scene.equals("machine_smelter")) {
            shots.addAll(MachineModelsScene.smelter(level, player, origin));
        }
        if (scene.equals(MachineLifeScene.SMOKE)) {
            shots.addAll(MachineLifeScene.smoke(level, player, origin));
        }
        if (scene.equals(MachineLifeScene.PORT)) {
            shots.addAll(MachineLifeScene.port(level, player, origin));
        }
        if (scene.equals(MachineLifeScene.SIGNS)) {
            shots.addAll(MachineLifeScene.signs(level, player, origin));
        }
        if (scene.equals("machine_brick")) {
            shots.addAll(MachineModelsScene.brick(level, player, origin));
        }
        if (scene.equals("machine_assembler")) {
            shots.addAll(MachineModelsScene.assembler(level, player, origin));
        }
        if (scene.equals("perf")) {
            PerfScenario.Layout layout = PerfScenario.build(server, level, player, origin,
                    Integer.getInteger("arffornia.perf.smelters", PerfScenario.DEFAULT_SMELTERS));
            shots.addAll(PerfScenario.views(layout, PerfScenario.mostlyWorking(layout)));
        }
        if (scene.equals("tour")) {
            shots.addAll(tour(server, level, player, new BlockPos(origin.getX(), 120, origin.getZ())));
        }
        if (shots.isEmpty()) {
            throw new IllegalArgumentException("Unknown scene " + scene + "; known: " + names());
        }
        return shots;
    }

    static void prepareWorld(MinecraftServer server, ServerLevel level, ServerPlayer player) {
        level.setDayTime(6000);
        level.setWeatherParameters(1_000_000, 0, false, false);
        GameRules rules = level.getGameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        ProgressionBackends.fake().createProgression(PROGRESSION_ID);
        Progressions.store(server, new ProgressionSnapshot(PROGRESSION_ID, Set.of(), null, false, Set.of(SCENE_MILESTONE), 2));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, PROGRESSION_ID);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    // ---- Smelter ---------------------------------------------------------------------------------------------------

    /** Iron ingots and charcoal for its shipped blister steel recipe, whole batches, so pictures show what players really put in. */
    static void chargeSmelter(IItemHandler input) {
        for (ItemStack stack : List.of(new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.CHARCOAL, 64))) {
            if (!ItemHandlerHelper.insertItem(input, stack, false).isEmpty()) {
                throw new IllegalStateException("The Smelter refused " + stack);
            }
        }
    }

    static List<Shot> smelter(ServerLevel level, ServerPlayer player, BlockPos ground, String name, boolean working) {
        BlockPos controller = ground.above();
        place(level, controller, ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        fill(level, controller, Direction.SOUTH);
        form(level, player, controller);
        // the controller faces south: fuel hatch under it, ore input in the middle of the top, output low on the east side
        BlockPos centre = controller.north();
        if (working) {
            fireSmelter(level, centre.above(), centre.offset(0, -1, 1));
        }
        Vec3 middle = Vec3.atCenterOf(centre);
        Predicate<MinecraftServer> ready = working ? isWorking(level, controller) : server -> true;
        Vec3 hatch = Vec3.atCenterOf(centre.offset(0, -1, 1));
        return List.of(
                new Shot(name + "_front", middle.add(3, 1.2, 7), middle.add(0, 1, 0), Optional.empty(), ready),
                new Shot(name + "_hatch", hatch.add(1.5, 1.2, 3.5), hatch, Optional.empty(), ready),
                new Shot(name + "_hopper", middle.add(-3.5, 4.5, 4.5), middle.add(0, 2, 0), Optional.empty(), ready),
                new Shot(name + "_side", middle.add(8, 1.2, 1), middle.add(0, 1, 0), Optional.empty(), ready),
                new Shot(name + "_west", middle.add(-8, 1.2, 1), middle.add(0, 1, 0), Optional.empty(), ready),
                new Shot(name + "_back", middle.add(-2, 1.2, -8), middle.add(0, 1, 0), Optional.empty(), ready),
                new Shot(name + "_close8", middle.add(4.6, 4.4, 5.6), middle.add(0, 1, 0), Optional.empty(), ready),
                new Shot(name + "_far16", middle.add(9.2, 7.5, 11.2), middle.add(0, 1, 0), Optional.empty(), ready));
    }

    /**
     * What the first open of the Smelter's screen costs ({@code make scene-gpu SCENE=first_open}): the time of every frame from the click on, written to
     * {@code opening.txt}, for the player's inventory (what any first screen costs), then twice for the Smelter.
     */
    private static List<Shot> firstOpen(ServerLevel level, ServerPlayer player, BlockPos origin) {
        BlockPos controller = origin.above();
        smelter(level, player, origin, "first_open", true);
        Vec3 middle = Vec3.atCenterOf(controller.north());
        List<Shot> shots = new ArrayList<>();
        for (String name : List.of("inventory", "smelter", "smelter_again")) {
            shots.add(new Shot(name + Shot.OPENING_SUFFIX, middle.add(2.5, 2.5, 7.5), middle.add(0, 0.5, -3),
                    name.equals("inventory") ? Optional.empty() : Optional.of(controller), isWorking(level, controller), server -> {
            }, true));
        }
        return shots;
    }

    /** Frames shot per arrival, 33 ms each: a whole second, longer than the arrival, so its end and the still screen are in. */
    private static final int ARRIVAL_FRAMES = 30;

    /**
     * The Smelter's open-machine screen ({@code make scene-gpu SCENE=smelter_screen}): frame times of a working Smelter with no screen, then
     * with its screen open, at GUI scale 2 and 4; the arrival frame by frame from two places, each after its world view
     * (33 ms per frame so the GIFs play at their real speed), and timed at its busiest moment
     * ({@code _at<ms>_fps}); the screen still at GUI scale 2, 3 and 4; and a second Smelter fed iron but no coal, stopped,
     * with its screen.
     */
    private static List<Shot> smelterScreen(ServerLevel level, ServerPlayer player, BlockPos origin) {
        List<Shot> shots = new ArrayList<>();
        BlockPos controller = origin.above();
        place(level, controller, ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        fill(level, controller, Direction.SOUTH);
        form(level, player, controller);
        BlockPos centre = controller.north();
        fireSmelter(level, centre.above(), centre.offset(0, -1, 1));
        Predicate<MinecraftServer> ready = isWorking(level, controller);
        Vec3 middle = Vec3.atCenterOf(centre);
        Vec3 eye = middle.add(2.5, 2.5, 7.5);
        Vec3 target = middle.add(0, 0.5, -3);
        Optional<BlockPos> menu = Optional.of(controller);
        for (String scale : List.of("_gs2", "_gs4")) {
            shots.add(new Shot("smelter_screen_closed" + scale + Shot.FPS_SUFFIX, eye, target, Optional.empty(), ready, server -> {
            }, true));
            shots.add(new Shot("smelter_screen_open" + scale + Shot.FPS_SUFFIX, eye, target, menu, ready, server -> {
            }, true));
        }
        // the arrival frame by frame from two places, each after the world view it starts from (no screen, same camera):
        // where the scenes look from, and low on the left, looking up at the kiln from under its front corner; then
        // timed at its busiest moment (mid-flight, the front wall melting, sparks and glow at their height)
        Vec3 low = middle.add(-3.2, -0.6, 4.2);
        Vec3 lowTarget = middle.add(0.3, 1.4, 0);
        for (String place : List.of("", "_low")) {
            Vec3 from = place.isEmpty() ? eye : low;
            Vec3 at = place.isEmpty() ? target : lowTarget;
            shots.add(new Shot("smelter_screen_world" + place + "_gs3", from, at, Optional.empty(), ready, server -> {
            }, true));
            shots.add(new Shot("smelter_screen_gs3_arrival" + place, from, at, menu, ready, server -> {
            }, true, ARRIVAL_FRAMES));
        }
        shots.add(new Shot("smelter_screen_gs2_arrival_at225" + Shot.FPS_SUFFIX, eye, target, menu, ready, server -> {
        }, true));
        for (String scale : List.of("_gs2", "_gs3", "_gs4")) {
            shots.add(new Shot("smelter_screen_running" + scale, eye, target, menu, ready, server -> {
            }, true));
        }
        BlockPos stopped = origin.offset(0, 0, SMELTER_APART).above();
        place(level, stopped, ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        fill(level, stopped, Direction.SOUTH);
        form(level, player, stopped);
        BlockPos hopper = stopped.north().above().above();
        level.setBlock(hopper, Blocks.HOPPER.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(hopper) instanceof HopperBlockEntity hopperEntity) {
            hopperEntity.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        }
        Vec3 stoppedMiddle = Vec3.atCenterOf(stopped.north());
        for (String scale : List.of("_gs2", "_gs3")) {
            shots.add(new Shot("smelter_screen_no_fuel" + scale, stoppedMiddle.add(2.5, 2.5, 7.5), stoppedMiddle.add(0, 0.5, -3), Optional.of(stopped),
                    server -> true, server -> {
            }, true));
        }
        return shots;
    }

    private static final int LAST_COAL_TICKS = 400;
    private static final int FIRE_FRAMES = 40;

    /**
     * Fires with nothing to craft that go out while they are filmed ({@code make scene SCENE=fire}): the Smelter's screen, the
     * Assembler's, then the Alloy Furnace in the world. The first frames still burn, the last ones are cold.
     */
    private static List<Shot> fire(ServerLevel level, ServerPlayer player, BlockPos origin) {
        BlockPos smelter = origin.above();
        place(level, smelter, ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        fill(level, smelter, Direction.SOUTH);
        form(level, player, smelter);
        BlockPos assembler = origin.offset(SPACING, 1, 0);
        place(level, assembler, ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.SOUTH);
        fill(level, assembler, Direction.SOUTH);
        BlockPos.betweenClosedStream(assembler.offset(-5, -1, -5), assembler.offset(5, 3, 5)).filter(pos -> level.getBlockState(pos).is(ModBlocks.ENERGY_INPUT_PORT.get()))
                .map(BlockPos::immutable).toList()
                .forEach(pos -> level.setBlock(pos, PortBlock.of(PortKind.FIREBOX, level.getBlockState(pos).getValue(PortBlock.FACING)), Block.UPDATE_ALL));
        form(level, player, assembler);
        alloyFurnace(level, player, origin.offset(2 * SPACING, 0, 0), "fire", 2, false);
        BlockPos crucible = crucibleAt(origin.offset(2 * SPACING, 0, 0));
        Vec3 firebox = Vec3.atCenterOf(crucible.relative(Direction.WEST, 4));
        return List.of(
                dyingFire("fire_smelter_screen", level, smelter, Vec3.atCenterOf(smelter).add(2.5, 2.5, 7.5), Vec3.atCenterOf(smelter), true),
                dyingFire("fire_assembler_screen", level, assembler, Vec3.atCenterOf(assembler).add(2.5, 2.5, 7.5), Vec3.atCenterOf(assembler), true),
                dyingFire("fire_alloy_furnace", level, crucible, firebox.add(-2.2, 0.6, 0.6), firebox, false));
    }

    private static Shot dyingFire(String name, ServerLevel level, BlockPos master, Vec3 eye, Vec3 target, boolean isScreen) {
        MultiblockMachineBlockEntity machine = (MultiblockMachineBlockEntity) level.getBlockEntity(master);
        return new Shot(name, eye, target, isScreen ? Optional.of(master) : Optional.empty(), server -> machine.burnLeft() <= 30, server -> {
            CompoundTag tag = machine.saveWithoutMetadata(level.registryAccess());
            tag.putInt("burnLeft", LAST_COAL_TICKS);
            tag.putInt("burnTotal", LAST_COAL_TICKS);
            machine.loadWithComponents(tag, level.registryAccess());
        }, isScreen, FIRE_FRAMES);
    }

    /** Coal in the Smelter's hatch, its charge in the input port and more iron in a vanilla hopper on top, as a player feeds it. */
    private static void fireSmelter(ServerLevel level, BlockPos inputPort, BlockPos firebox) {
        chargeSmelter(level.getCapability(Capabilities.ItemHandler.BLOCK, inputPort, Direction.UP));
        BlockPos hopper = inputPort.above();
        level.setBlock(hopper, Blocks.HOPPER.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(hopper) instanceof HopperBlockEntity hopperEntity) {
            for (int slot = 0; slot < hopperEntity.getContainerSize(); slot++) {
                hopperEntity.setItem(slot, new ItemStack(Items.IRON_INGOT, 64));
            }
        }
        IItemHandler fuel = level.getCapability(Capabilities.ItemHandler.BLOCK, firebox, Direction.SOUTH);
        if (fuel == null || !fuel.insertItem(0, new ItemStack(Items.COAL, 16), false).isEmpty()) {
            throw new IllegalStateException("The Smelter's hatch refused coal at " + firebox);
        }
    }

    // ---- Alloy Furnace ---------------------------------------------------------------------------------------------

    /** Kiln sides around the crucible, in the order kilns are added; each kiln's controller faces the crucible. */
    private static final List<Direction> KILN_SIDES = List.of(Direction.WEST, Direction.EAST, Direction.NORTH);

    private static BlockPos crucibleAt(BlockPos ground) {
        return ground.above();
    }

    /** Crucible, one channel and one kiln controller per kiln, stone-brick footings under the floating parts. */
    private static void placeAlloyTriggers(ServerLevel level, BlockPos crucible, int kilns) {
        level.setBlock(crucible, ModBlocks.ALLOY_CRUCIBLE.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(crucible.below(), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
        for (Direction side : KILN_SIDES.subList(0, kilns)) {
            BlockPos channel = crucible.relative(side);
            level.setBlock(channel, ModBlocks.MOLTEN_CHANNEL.get().defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(channel.below(), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
            place(level, channel.relative(side), ModBlocks.SMELTER_CONTROLLER.get(), side.getOpposite());
        }
    }

    private static List<Shot> alloyFurnace(ServerLevel level, ServerPlayer player, BlockPos ground, String name, int kilns, boolean working) {
        BlockPos crucible = crucibleAt(ground);
        placeAlloyTriggers(level, crucible, kilns);
        fill(level, crucible, Direction.SOUTH);
        // no energy in it: fire shows only while the furnace runs on coal
        level.setBlock(crucible.relative(Direction.WEST, 4), PortBlock.of(PortKind.FIREBOX, Direction.WEST), Block.UPDATE_ALL);
        MachineBlockEntity furnace = form(level, player, crucible);
        if (working) {
            ((MultiblockMachineBlockEntity) furnace).fuel().insertItem(0, new ItemStack(Items.COAL, 64), false);
            insert(furnace, new ItemStack(Items.COPPER_INGOT, 64));
            insert(furnace, new ItemStack(item("mekanism:ingot_tin"), 32));
        }
        Vec3 centre = Vec3.atCenterOf(crucible).add(0, 0, kilns == 3 ? -1.5 : 0);
        Predicate<MinecraftServer> ready = working ? isWorking(level, crucible) : server -> true;
        List<Shot> shots = new ArrayList<>(orbit(name, centre, kilns == 3 ? 11 : 9, ready));
        Vec3 crucibleCentre = Vec3.atCenterOf(crucible);
        shots.add(new Shot(name + "_channels", crucibleCentre.add(0, 3.5, 2.5), crucibleCentre, Optional.empty(), ready));
        for (Block block : List.of(ModBlocks.SMELTER_CONTROLLER.get(), ModBlocks.FIREBOX.get(), ModBlocks.ITEM_INPUT_PORT.get())) {
            closeUp(level, (MultiblockMachineBlockEntity) furnace, block, name, ready, 1.6, 12).ifPresent(shots::add);
        }
        return shots;
    }

    /** Frames of the first {@code block} of the furnace from right in front of it, a few turns of its animation if it moves. */
    private static Optional<Shot> closeUp(ServerLevel level, MultiblockMachineBlockEntity furnace, Block block, String name, Predicate<MinecraftServer> ready,
                                          double away, int frames) {
        return furnace.parts().stream()
                .filter(pos -> level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.original().is(block)).findFirst()
                .map(pos -> {
                    BlockState built = ((MultiblockPartBlockEntity) level.getBlockEntity(pos)).original();
                    Direction front = built.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElseGet(() -> built.getValue(BlockStateProperties.FACING));
                    Vec3 centre = Vec3.atCenterOf(pos);
                    Vec3 eye = centre.add(Vec3.atLowerCornerOf(front.getNormal()).scale(away)).add(0.3, 0.4, 0.3);
                    return new Shot(name + "_" + BuiltInRegistries.BLOCK.getKey(block).getPath(), eye, centre, Optional.empty(), ready, server -> {
                    }, false, frames);
                });
    }

    /** The item input port of an Alloy Furnace, {@code away} blocks in front of it. */
    static List<Shot> furnacePort(ServerLevel level, ServerPlayer player, BlockPos ground, String name, boolean working, double away, int frames) {
        alloyFurnace(level, player, ground, name, 2, working);
        BlockPos crucible = crucibleAt(ground);
        return closeUp(level, (MultiblockMachineBlockEntity) level.getBlockEntity(crucible), ModBlocks.ITEM_INPUT_PORT.get(), name,
                working ? isWorking(level, crucible) : server -> true, away, frames).stream().toList();
    }

    /** An unformed furnace with one brick missing, seen with the Wrench in hand: the hologram should show it. */
    private static List<Shot> hologram(ServerLevel level, ServerPlayer player, BlockPos ground) {
        BlockPos crucible = crucibleAt(ground);
        placeAlloyTriggers(level, crucible, 2);
        fill(level, crucible, Direction.SOUTH);
        BlockPos eastKilnCentre = crucible.relative(Direction.EAST, 3);
        level.setBlock(eastKilnCentre.above().south(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(eastKilnCentre.above().north().east(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WRENCH.get()));
        Vec3 target = Vec3.atCenterOf(crucible);
        // Within the creative reach (5 blocks), or the crosshair does not hit the crucible and no hologram shows.
        return List.of(new Shot("hologram_missing_bricks", target.add(1, 2.5, 3.5), target, Optional.empty(), server -> true));
    }

    /** Exactly one bronze craft through the recipe pack: 3 copper + 1 tin, then the furnace screen with the output. */
    private static List<Shot> alloyCraft(ServerLevel level, ServerPlayer player, BlockPos ground) {
        BlockPos crucible = crucibleAt(ground);
        placeAlloyTriggers(level, crucible, 2);
        fill(level, crucible, Direction.SOUTH);
        MachineBlockEntity furnace = form(level, player, crucible);
        Item bronze = item("mekanism:ingot_bronze");
        feed(furnace, new ItemStack(Items.COPPER_INGOT, 3));
        feed(furnace, new ItemStack(item("mekanism:ingot_tin"), 1));
        Predicate<MinecraftServer> crafted = server -> server.overworld().getBlockEntity(crucible) instanceof MachineBlockEntity machine
                && machine.items().getStackInSlot(MachineTypes.ALLOY_FURNACE.layout().outputSlot(0)).is(bronze);
        Vec3 target = Vec3.atCenterOf(crucible);
        return List.of(
                new Shot("alloy_craft_world", target.add(0, 3, 7), target, Optional.empty(), crafted),
                new Shot("alloy_craft_screen", target.add(0, 3, 7), target, Optional.of(crucible), crafted));
    }

    // ---- Settling Tank ---------------------------------------------------------------------------------------------

    /**
     * A 5x5x5 tank, glass windows in its front and east faces, filled to 60 % with lava and settling slag, then its
     * screen. The controller faces south, towards the camera.
     */
    static List<Shot> settlingTank(ServerLevel level, ServerPlayer player, BlockPos ground) {
        return settlingTank(level, player, ground, Map.of());
    }

    /** With other blocks at some places of its shell, given from {@code ground}. */
    static List<Shot> settlingTank(ServerLevel level, ServerPlayer player, BlockPos ground, Map<BlockPos, BlockState> others) {
        BlockPos low = ground.offset(-2, 1, -2);
        BlockPos high = low.offset(4, 4, 4);
        BlockPos controller = new BlockPos(low.getX() + 2, low.getY() + 2, high.getZ());
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            int faces = 0;
            for (Direction.Axis axis : Direction.Axis.values()) {
                faces += (pos.get(axis) == low.get(axis) ? 1 : 0) + (pos.get(axis) == high.get(axis) ? 1 : 0);
            }
            boolean window = faces == 1 && (pos.getZ() == high.getZ() || pos.getX() == high.getX());
            Block block = faces == 0 ? Blocks.AIR : window ? Blocks.GLASS : ModBlocks.SETTLING_TANK_CASING.get();
            level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
        }
        place(level, controller, ModBlocks.SETTLING_TANK_CONTROLLER.get(), Direction.SOUTH);
        level.setBlock(controller.relative(Direction.NORTH, 4), PortBlock.of(PortKind.FLUID_INPUT, Direction.NORTH), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(low.getX(), low.getY() + 2, low.getZ() + 2), PortBlock.of(PortKind.FLUID_OUTPUT, Direction.WEST), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(high.getX(), low.getY() + 1, low.getZ() + 1), PortBlock.of(PortKind.ITEM_OUTPUT, Direction.EAST), Block.UPDATE_ALL);
        others.forEach((offset, state) -> level.setBlock(ground.offset(offset), state, Block.UPDATE_ALL));
        SettlingTankBlockEntity tank = (SettlingTankBlockEntity) form(level, player, controller);
        tank.tank().fill(new FluidStack(Fluids.LAVA, tank.tank().getCapacity() * 3 / 5), IFluidHandler.FluidAction.EXECUTE);
        Predicate<MinecraftServer> settling = server -> server.overworld().getBlockEntity(controller) instanceof SettlingTankBlockEntity machine
                && machine.status() == MachineStatus.RUNNING;
        Vec3 centre = Vec3.atCenterOf(low.offset(2, 2, 2));
        List<Shot> shots = new ArrayList<>(orbit("settling_tank", centre, 10, settling));
        shots.add(new Shot("settling_tank_screen", centre.add(0, 3, 9), centre, Optional.of(controller), settling));
        return shots;
    }

    // ---- Tunnel Kiln -----------------------------------------------------------------------------------------------

    /**
     * A 12-segment kiln running east, glass in the south wall of its segments, firing raw iron (a scene-only recipe) so lots ride the
     * conveyor, then its screen. Built the way a player would: entry, exit, then what the hologram asks for.
     */
    static List<Shot> tunnelKiln(MinecraftServer server, ServerLevel level, ServerPlayer player, BlockPos ground) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "scene/tunnel_iron");
        MachineRecipe recipe = new MachineRecipe(MachineTypes.TUNNEL_KILN.id(), Optional.empty(),
                List.of(SizedIngredient.of(Items.RAW_IRON, 1)), List.of(new ItemStack(Items.IRON_INGOT)), 400, 240);
        RecipeManager manager = server.getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(holder -> holder.id().equals(id));
        recipes.add(new RecipeHolder<>(id, recipe));
        manager.replaceRecipes(recipes);

        int segments = 12;
        BlockPos entry = ground.offset(-6, 2, 0);
        place(level, entry, ModBlocks.TUNNEL_KILN_ENTRY.get(), Direction.WEST);
        level.setBlock(entry.east(segments + 1), ModBlocks.TUNNEL_KILN_EXIT.get().defaultBlockState(), Block.UPDATE_ALL);
        fill(level, entry, Direction.WEST);
        for (int step = 1; step <= segments; step++) {
            level.setBlock(entry.east(step).south(), Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
        }
        MachineBlockEntity kiln = form(level, player, entry);
        feed(kiln, new ItemStack(Items.RAW_IRON, 64));
        Predicate<MinecraftServer> riding = server2 -> server2.overworld().getBlockEntity(entry) instanceof TunnelKilnBlockEntity machine
                && machine.lots().size() >= 8;
        Vec3 centre = Vec3.atCenterOf(entry.east(segments / 2 + 1));
        List<Shot> shots = new ArrayList<>();
        shots.add(new Shot("tunnel_kiln_front", centre.add(4, 4, 10), centre, Optional.empty(), riding));
        shots.add(new Shot("tunnel_kiln_side", centre.add(0, 0.5, 5), centre, Optional.empty(), riding));
        shots.add(new Shot("tunnel_kiln_entry", Vec3.atCenterOf(entry).add(-5, 3, 4), Vec3.atCenterOf(entry), Optional.empty(), riding));
        // Within the menu's reach of the entry, or the screen closes at once.
        shots.add(new Shot("tunnel_kiln_screen", Vec3.atCenterOf(entry).add(2, 3, 5), Vec3.atCenterOf(entry), Optional.of(entry), riding));
        return shots;
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------

    private static Item item(String id) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (!BuiltInRegistries.ITEM.containsKey(key)) {
            throw new IllegalStateException(id + " is not registered: the scene run needs its mod in run/scene/mods");
        }
        return BuiltInRegistries.ITEM.get(key);
    }

    static void place(ServerLevel level, BlockPos pos, Block block, Direction facing) {
        level.setBlock(pos, block.defaultBlockState().setValue(ControllerBlock.FACING, facing), Block.UPDATE_ALL);
    }

    /** Places what the structure's hologram would ask for, until nothing is missing. */
    static void fill(ServerLevel level, BlockPos trigger, Direction facing) {
        var shape = MultiblockDefinitions.forTrigger(level, level.getBlockState(trigger).getBlock()).orElseThrow().shape();
        for (int pass = 0; pass < 4; pass++) {
            List<BlockPlacement> missing = shape.missing(level, trigger, facing);
            if (missing.isEmpty()) {
                return;
            }
            missing.forEach(placement -> level.setBlock(placement.pos(), placement.state(), Block.UPDATE_ALL));
        }
        throw new IllegalStateException("The structure at " + trigger + " still misses blocks after filling");
    }

    static MachineBlockEntity form(ServerLevel level, ServerPlayer player, BlockPos trigger) {
        Multiblocks.Result result = Multiblocks.tryForm(level, trigger, player).orElseThrow();
        if (result != Multiblocks.Result.FORMED || !(level.getBlockEntity(trigger) instanceof MachineBlockEntity machine)) {
            throw new IllegalStateException("The structure at " + trigger + " did not form: " + result);
        }
        return machine;
    }

    private static void insert(MachineBlockEntity machine, ItemStack stack) {
        IItemHandler inputs = machine.itemView(SideMode.INPUT);
        ItemStack rest = stack;
        for (int slot = 0; slot < inputs.getSlots() && !rest.isEmpty(); slot++) {
            rest = inputs.insertItem(slot, rest, false);
        }
        if (!rest.isEmpty()) {
            throw new IllegalStateException("The machine refused " + rest);
        }
    }

    static void feed(MachineBlockEntity machine, ItemStack stack) {
        insert(machine, stack);
        IEnergyStorage energy = machine.energyView(SideMode.INPUT);
        int received;
        do {
            received = energy.receiveEnergy(Integer.MAX_VALUE, false);
        } while (received > 0);
    }

    private static Predicate<MinecraftServer> isWorking(ServerLevel level, BlockPos master) {
        return server -> level.getBlockEntity(master) instanceof MultiblockMachineBlockEntity machine
                && machine.working();
    }

    // ---- Tutorial plot (spec 023) --------------------------------------------------------------------------------

    /**
     * The tour's plot high in the sky, as a player meets it: asleep from the arrival and from above, then awake (every
     * lamp group lit, a Space Elevator on its pad) and the Elevator's screen with the sandbox goal.
     */
    private static List<Shot> tour(MinecraftServer server, ServerLevel level, ServerPlayer player, BlockPos base) {
        StructureTemplate template = server.getStructureManager().get(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial/factory_v1")).orElseThrow();
        template.placeInWorld(level, base, base, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
        Map<String, List<BlockPos>> groups = new HashMap<>();
        PlotMarkers.apply(level, base, template, (spawn, yaw) -> {
        }, groups::putAll);
        Vec3 o = Vec3.atLowerCornerOf(base);
        Vec3 pad = o.add(17.5, 7, 13.5);
        Vec3 arrival = o.add(17.5, 6.6, 27.5);
        BlockPos elevator = base.offset(17, 6, 13);
        Predicate<MinecraftServer> asleep = s -> true;
        // The first test wakes the factory and answers false, so the shot waits until the client has the new blocks.
        Predicate<MinecraftServer> wake = s -> {
            if (!level.getBlockState(elevator).is(ModBlocks.SPACE_ELEVATOR.get())) {
                groups.values().forEach(lamps -> PlotMarkers.powerOn(level, lamps));
                level.setBlock(elevator, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(elevator.above(), ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
                if (level.getBlockEntity(elevator) instanceof SpaceElevatorBlockEntity be) {
                    SandboxMilestones.get("tutorial/first_power").ifPresent(milestone -> {
                        be.setCachedMilestoneDetails(milestone.details(player.clientInformation().language()));
                        for (int slot = 0; slot < milestone.deliver().size(); slot++) {
                            be.itemHandler.setStackInSlot(slot, milestone.deliver().get(slot).copy());
                        }
                    });
                }
                return false;
            }
            return true;
        };
        return List.of(
                new Shot("tour_arrival", arrival, pad, Optional.empty(), asleep),
                new Shot("tour_aerial", o.add(36, 18, 38), o.add(17, 4, 14), Optional.empty(), asleep),
                new Shot("tour_back", o.add(-6, 20, -8), o.add(17, 5, 15), Optional.empty(), asleep),
                new Shot("tour_awake_arrival", arrival, pad, Optional.empty(), wake),
                new Shot("tour_awake_aerial", o.add(36, 18, 38), o.add(17, 4, 14), Optional.empty(), wake),
                new Shot("tour_awake_workshop", o.add(12, 9, 14), o.add(7, 5.5, 7), Optional.empty(), wake),
                new Shot("tour_awake_smelter", o.add(22, 9, 14), o.add(27, 6, 7), Optional.empty(), wake),
                new Shot("tour_elevator_screen", o.add(17.5, 7.6, 16.5), pad.add(0, -0.5, 0), Optional.of(elevator), wake));
    }

    /** Three fixed angles: front three-quarter, side and high three-quarter from behind. */
    private static List<Shot> orbit(String name, Vec3 centre, double distance, Predicate<MinecraftServer> ready) {
        return List.of(
                new Shot(name + "_front", centre.add(distance * 0.6, distance * 0.45, distance * 0.8), centre, Optional.empty(), ready),
                new Shot(name + "_side", centre.add(distance, distance * 0.15, 0), centre, Optional.empty(), ready),
                new Shot(name + "_back_high", centre.add(-distance * 0.55, distance * 0.9, -distance * 0.65), centre, Optional.empty(), ready));
    }
}
