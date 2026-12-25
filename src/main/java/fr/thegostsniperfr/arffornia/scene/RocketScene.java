package fr.thegostsniperfr.arffornia.scene;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import net.minecraft.core.GlobalPos;
import java.util.function.Predicate;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Timing;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.rocket.RocketTimeline;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import fr.thegostsniperfr.arffornia.rocket.RocketShow.Size;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * The rocket show held at its main moments ({@code rocket}), and the same moments timed at each quality level
 * ({@code rocket_fps}). The client reads the level, or {@code off}, from the shot's name.
 */
public final class RocketScene {
    /** Shot names that start with this set the client's rocket quality. */
    public static final String PREFIX = "rocket_";
    /** Played in real time to be listened to; every sound is logged. */
    public static final String SOUND = PREFIX + "sound_";
    public static final String FILM = PREFIX + "film_full";
    private static final int NOON = 5000, NIGHT = 17000;

    /** The first site with boosters: every part of the show is in it. */
    private static final int LEVEL = 2;
    private static final int POST_AHEAD = 9;
    /** Far enough for two sites of the biggest size not to share ground. */
    private static final int NEXT_SITE = 40;
    /** By then a new build step has come out of the ground. */
    private static final int RISE_TICKS = 160;

    private RocketScene() {
    }

    /** A finished site whose rocket stands on {@code base}, facing south. */
    private static void place(ServerLevel level, ServerPlayer player, BlockPos base) {
        ElevatorScene.place(level, player, controller(base), Direction.SOUTH, ElevatorPhases.LAST);
        ((SpaceElevatorBlockEntity) level.getBlockEntity(controller(base))).resize(LEVEL);
    }

    private static BlockPos controller(BlockPos base) {
        return base.offset(0, 0, POST_AHEAD);
    }

    /** The rocket of the live scene, for the client's log line. */
    public static Optional<RocketPad> live(ServerLevel level) {
        return level.players().stream().findFirst().flatMap(player -> ElevatorSite.elevatorsNear(level, player.blockPosition(), 200).stream().findFirst()).map(SpaceElevatorBlockEntity::pad);
    }

    static List<Shot> pictures(ServerLevel level, ServerPlayer player, BlockPos base) {
        place(level, player, base);
        Timing g = Grade.GOAL.at(LEVEL);
        List<Shot> shots = new ArrayList<>();
        shots.add(shot(base, "rocket_01_idle_full", -0.001, NOON, 38, 9, 62, 0, 36, 0));
        shots.add(shot(base, "rocket_02_load_full", -25, NOON, 26, 14, 40, 0, 26, 4));
        shots.add(shot(base, "rocket_03_ignition_full", g.liftoff - 0.3, NOON, 34, 4, 58, 0, 28, 0));
        shots.add(shot(base, "rocket_04_liftoff_full", g.liftoff + 2.5, NOON, -46, 6, 70, 0, 42, 0));
        shots.add(shot(base, "rocket_05_separation_full", g.separation + 1.8, NOON, -70, 60, 130, 0, 185, 0));
        shots.add(shot(base, "rocket_06_booster_braking_full", g.boostersCaught - 3, NOON, 30, 30, 62, 0, 52, 0));
        shots.add(shot(base, "rocket_07_booster_catch_full", g.boostersCaught + 1, NOON, 22, 54, 38, 0, 50, 0));
        shots.add(shot(base, "rocket_08_ship_braking_full", g.shipCaught - 2.5, NOON, 26, 50, 52, 0, 70, 0));
        shots.add(shot(base, "rocket_09_ship_catch_full", g.shipCaught + 1.5, NOON, 24, 66, 34, 0, 60, 0));
        shots.add(shot(base, "rocket_10_lowering_full", (g.lowering() + g.seated()) / 2, NOON, -38, 10, 62, 0, 40, 0));
        shots.add(shot(base, "rocket_11_refuel_full", RocketMotion.mix(g.refuel(), g.end, 0.5), NOON, 38, 9, 62, 0, 36, 0));
        shots.add(shot(base, "rocket_12_night_idle_full", -0.001, NIGHT, 38, 9, 62, 0, 36, 0));
        shots.add(shot(base, "rocket_13_night_liftoff_full", g.liftoff + 1.2, NIGHT, 34, 4, 62, 0, 32, 0));
        shots.add(shot(base, "rocket_14_liftoff_small", g.liftoff + 2.5, NOON, -46, 6, 70, 0, 42, 0));
        shots.add(shot(base, "rocket_15_liftoff_medium", g.liftoff + 2.5, NOON, -46, 6, 70, 0, 42, 0));
        shots.add(shot(base, "rocket_16_quay_close_full", -25, NOON, 6, 3.6, 21, -6, 3, 8));
        shots.add(shot(base, "rocket_17_far_full", g.liftoff + 5, NOON, 20, 12, 190, 0, 60, 0));
        return shots;
    }

    /**
     * Each size of the site, by day and by night, from where players stand: what to look at after a new export of the model.
     * The team's goods are on the quay from the first picture, so the crane carries them and the hold shows them.
     */
    static List<Shot> levels(ServerLevel level, ServerPlayer player, BlockPos base) {
        ElevatorScene.place(level, player, controller(base), Direction.SOUTH, ElevatorPhases.LAST);
        List<Shot> shots = new ArrayList<>();
        shots.add(play(base, "goods_brought_full", 0, 4, 27, 0, 2, 10, server -> {
            elevator(server, base).resize(0);
            goal(server, base, "levels", "iron_ingot 4", "copper_block 4", "redstone 4", "oak_planks 4");
            hopper(server, base, 0, new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.COPPER_BLOCK, 4));
            hopper(server, base, 3, new ItemStack(Items.REDSTONE, 4), new ItemStack(Items.OAK_PLANKS, 4));
        }, pad -> elevator(server(level), base).wants().stream().allMatch(want -> want.missing() == 0)));
        for (RocketSite.Level size : RocketSite.LEVELS) {
            Timing g = Grade.GOAL.at(size.index());
            double tip = (RocketMotion.PAD + size.tip()) / 16, hold = (RocketMotion.HOLD_Y + size.top()) / 16 + 3;
            for (int time : new int[] {NOON, NIGHT}) {
                String name = "rocket_level_" + size.index() + (time == NOON ? "_day_" : "_night_");
                shots.add(shot(base, size.index(), name + "1_quay_full", -0.001, time, -5, 1.7, 27, 0, tip * 0.45, 0));
                shots.add(shot(base, size.index(), name + "2_foot_full", -0.001, time, 2.5, 1.7, 19, 0, tip * 0.6, 0));
                shots.add(shot(base, size.index(), name + "3_whole_full", -0.001, time, tip * 0.55, 9, tip * 0.95, 0, tip * 0.52, 0));
                shots.add(shot(base, size.index(), name + "4_crane_full", -23.5, time, 17, hold + 4, 20, 0, hold - 2, 3));
                shots.add(shot(base, size.index(), name + "4b_unload_full", -19.6, time, 7, hold + 2, 15, 0, hold - 2, 3));
                shots.add(shot(base, size.index(), name + "5_door_full", -0.6, time, 4, hold + 1.5, 13, 0, hold, 0));
                shots.add(shot(base, size.index(), name + "6_above_full", -0.001, time, 10, tip + 9, 14, 0, tip - 5, 0));
                shots.add(shot(base, size.index(), name + "7_liftoff_full", g.liftoff + 2.5, time, -tip * 0.6, 5, tip, 0, tip * 0.7, 0));
                if (size.boosters()) {
                    shots.add(shot(base, size.index(), name + "8_booster_return_full", g.boostersCaught - 3, time, 30, 30, 62, 0, 52, 0));
                    shots.add(shot(base, size.index(), name + "9_booster_catch_full", g.boostersCaught + 1, time, 26, 40, 46, 0, 46, 0));
                }
                shots.add(shot(base, size.index(), name + "a_ship_catch_full", g.shipCaught + 1.5, time, 26, 48, 50, 0, 56, 0));
            }
        }
        return shots;
    }

    /** Two teams side by side in their colours, at each size, by day and by night, from close and from 60 blocks; then a flight. */
    static List<Shot> teams(ServerLevel level, ServerPlayer player, BlockPos base) {
        BlockPos other = base.offset(NEXT_SITE, 0, 0);
        ElevatorScene.place(level, player, controller(base), Direction.SOUTH, ElevatorPhases.LAST);
        ElevatorScene.place(level, player, controller(other), Direction.SOUTH, ElevatorPhases.LAST);
        double middle = NEXT_SITE / 2.0;
        TeamColour[][] pairs = {{TeamColour.RED, TeamColour.BLUE}, {TeamColour.GREEN, TeamColour.YELLOW}, {TeamColour.ORANGE, TeamColour.PURPLE}, {TeamColour.WHITE, TeamColour.BLACK}};
        List<Shot> shots = new ArrayList<>();
        for (RocketSite.Level size : RocketSite.LEVELS) {
            double tip = (RocketMotion.PAD + size.tip()) / 16;
            for (int time : new int[] {NOON, NIGHT}) {
                String name = "rocket_teams_" + size.index() + (time == NOON ? "_day_" : "_night_");
                shots.add(painted(shot(base, size.index(), name + "1_pair_full", -0.001, time, middle, 9, 50, middle, tip * 0.55, 0), other, size.index(), pairs[size.index()]));
                shots.add(painted(shot(base, size.index(), name + "2_white_black_far_full", -0.001, time, middle, 2, 55, middle, tip * 0.55, 0), other, size.index(), pairs[3]));
            }
        }
        shots.add(painted(shot(base, LEVEL, "rocket_teams_flight_full", Grade.GOAL.at(LEVEL).liftoff + 2.5, NOON, -40, 6, 60, 0, 48, 0), other, LEVEL, pairs[0]));
        return shots;
    }

    /** {@code shot} with both sites of one size, wearing {@code colours}. */
    private static Shot painted(Shot shot, BlockPos other, int size, TeamColour[] colours) {
        return new Shot(shot.name(), shot.eye(), shot.target(), shot.openMenu(), shot.ready(), server -> {
            shot.setup().accept(server);
            BlockPos base = other.offset(-NEXT_SITE, 0, 0);
            if (elevator(server, other).level() != size) {
                elevator(server, other).resize(size);
            }
            elevator(server, other).pad().setShow(elevator(server, base).pad().show());
            elevator(server, other).flightChanged();
            elevator(server, base).paint(colours[0]);
            elevator(server, other).paint(colours[1]);
        }, shot.gui());
    }

    /**
     * The site at night against the same views by day: from afar, from the quay, at lift-off and on the way back, at the
     * best and the lowest quality; the flash of a lift-off against the clouds; then what a night view costs.
     */
    static List<Shot> night(ServerLevel level, ServerPlayer player, BlockPos base) {
        ElevatorScene.place(level, player, controller(base), Direction.SOUTH, ElevatorPhases.LAST);
        List<Shot> shots = new ArrayList<>();
        for (int size : new int[] {0, RocketSite.LAST_LEVEL}) {
            Timing g = Grade.GOAL.at(size);
            double tip = (RocketMotion.PAD + RocketSite.level(size).tip()) / 16;
            for (int time : new int[] {NOON, NIGHT}) {
                String name = "rocket_night_" + size + (time == NOON ? "_day_" : "_night_");
                shots.add(shot(base, size, name + "1_far_full", -0.001, time, 105, 4, 150, 0, tip * 0.6, 0));
                shots.add(shot(base, size, name + "2_whole_full", -0.001, time, tip * 0.55, 9, tip * 0.95, 0, tip * 0.52, 0));
                shots.add(shot(base, size, name + "3_quay_full", -0.001, time, -5, 1.7, 27, 0, tip * 0.45, 0));
                shots.add(shot(base, size, name + "4_back_full", -0.001, time, -34, 12, -52, 0, tip * 0.5, 0));
                shots.add(shot(base, size, name + "5_deck_full", -0.001, time, 15, 30, 17, 0, 24, 0));
                shots.add(shot(base, size, name + "6_liftoff_full", g.liftoff + 2.5, time, -tip * 0.6, 5, tip, 0, tip * 0.7, 0));
                shots.add(shot(base, size, name + "7_blast_full", g.liftoff - 0.2, time, 26, 3, 44, 0, 24, 0));
                shots.add(shot(base, size, name + "8_return_full", (size == 0 ? g.shipCaught : g.boostersCaught) - 2, time, 30, 30, 62, 0, 52, 0));
                shots.add(shot(base, size, name + "9_ship_catch_full", g.shipCaught + 1.5, time, 26, 48, 50, 0, 56, 0));
            }
            shots.add(shot(base, size, "rocket_night_" + size + "_night_2_whole_small", -0.001, NIGHT, tip * 0.55, 9, tip * 0.95, 0, tip * 0.52, 0));
            shots.add(shot(base, size, "rocket_night_" + size + "_night_6_liftoff_small", g.liftoff + 2.5, NIGHT, -tip * 0.6, 5, tip, 0, tip * 0.7, 0));
        }
        Timing g = Grade.GOAL.at(LEVEL);
        for (int side : new int[] {-1, 1}) {
            shots.add(shot(base, "rocket_night_clouds_" + (side < 0 ? "left" : "right") + "_full", g.liftoff + 0.7, NOON, side * 24, 1.7, 9, side * 13, 22, 0));
        }
        shots.add(shot(base, "rocket_warm_full" + Shot.FPS_SUFFIX, g.liftoff + 1.2, NIGHT, 18, 3, 30, 0, 24, 0));
        for (String quality : List.of("off", "small", "full")) {
            shots.add(shot(base, RocketSite.LAST_LEVEL, "rocket_night_idle_" + quality + Shot.FPS_SUFFIX, -0.001, NIGHT, 30, 6, 40, 0, 34, 0));
            shots.add(shot(base, RocketSite.LAST_LEVEL, "rocket_night_launch_" + quality + Shot.FPS_SUFFIX, g.liftoff + 1.2, NIGHT, 18, 3, 30, 0, 24, 0));
            shots.add(shot(base, RocketSite.LAST_LEVEL, "rocket_day_launch_" + quality + Shot.FPS_SUFFIX, g.liftoff + 1.2, NOON, 18, 3, 30, 0, 24, 0));
        }
        return shots;
    }

    /** What each part hangs on, seen close: the lamps and their halos, the quay, and the goods of a goal that asks one item. */
    static List<Shot> details(ServerLevel level, ServerPlayer player, BlockPos base) {
        ElevatorScene.place(level, player, controller(base), Direction.SOUTH, ElevatorPhases.LAST);
        List<Shot> shots = new ArrayList<>();
        for (int size : new int[] {0, RocketSite.LAST_LEVEL}) {
            String name = "rocket_details_" + size + "_";
            // The tower grows with the rocket.
            int up = size * 8;
            shots.add(shot(base, size, name + "1_left_full", -0.001, NOON, -20, 6, 26, -10, 3, 15));
            shots.add(shot(base, size, name + "2_right_full", -0.001, NOON, 20, 6, 26, 10, 3, 15));
            shots.add(shot(base, size, name + "3_top_day_full", -0.001, NOON, 16, 70 + up, 14, 0, 60 + up, -8));
            shots.add(shot(base, size, name + "4_top_night_full", -0.001, NIGHT, 16, 70 + up, 14, 0, 60 + up, -8));
            shots.add(shot(base, size, name + "5_back_night_full", -0.001, NIGHT, -20, 60 + up, -34, 0, 52 + up, -6));
            for (int seconds : new int[] {-30, -24, -18, -12, -6}) {
                shots.add(shot(base, size, name + "6_crane_night_" + -seconds + "_full", seconds, NIGHT, 34, 40 + up, 44, 0, 42 + up, 0));
            }
        }
        for (int phase = ElevatorPhases.FOUNDATION; phase < ElevatorPhases.LAST; phase++) {
            int built = phase;
            AtomicLong builtAt = new AtomicLong();
            shots.add(play(base, "details_step_" + phase + "_full", 30, 22, 44, 0, 18, 0, server -> {
                elevator(server, base).resize(0);
                elevator(server, base).pad().setShow(null);
                elevator(server, base).assumeBuilt(built);
                server.overworld().setDayTime(NOON);
                builtAt.set(server.overworld().getGameTime());
            }, pad -> server(level).overworld().getGameTime() - builtAt.get() > RISE_TICKS));
        }
        AtomicLong finishedAt = new AtomicLong();
        shots.add(play(base, "details_one_item_1_asked_full", 0, 4, 27, 0, 2, 10, server -> {
            elevator(server, base).assumeBuilt(ElevatorPhases.LAST);
            goal(server, base, "one", "copper_ingot 16");
            finishedAt.set(server.overworld().getGameTime());
        }, pad -> server(level).overworld().getGameTime() - finishedAt.get() > RISE_TICKS));
        shots.add(play(base, "details_one_item_2_line_full", -13, 3, 21, -9.5, 1, 14.5, server -> hopper(server, base, 0, new ItemStack(Items.COPPER_INGOT, 16)), RocketPad::isLoading));
        for (int seconds : new int[] {-29, -26, -23, -20, -17, -14, -11}) {
            shots.add(play(base, "details_one_item_3_crane_" + -seconds + "_full", 9, 14, 34, 0, 16, 4, server -> { }, pad -> seconds(server(level), base) > seconds));
        }
        shots.add(play(base, "details_one_item_4_ready_full", 0, 4, 27, 0, 2, 10, server -> { }, pad -> seconds(server(level), base) > -0.01));
        // Items whose picture does not reach the bottom, and blocks that are not whole: all must rest on the pallet.
        shots.add(play(base, "details_goods_rest_full", 0, 3, 23, 0, 1, 14, server -> {
            goal(server, base, "shapes", "stick 4", "oak_slab 4", "redstone 4", "furnace 4", "chest 4", "string 4");
            hopper(server, base, 0, new ItemStack(Items.STICK, 2), new ItemStack(Items.OAK_SLAB, 2), new ItemStack(Items.REDSTONE, 2));
            hopper(server, base, 3, new ItemStack(Items.FURNACE, 2), new ItemStack(Items.CHEST, 2), new ItemStack(Items.STRING, 2));
        }, pad -> elevator(server(level), base).wants().stream().allMatch(want -> want.given() >= 2)));
        return shots;
    }

    static List<Shot> timings(ServerLevel level, ServerPlayer player, BlockPos base) {
        place(level, player, base);
        Timing g = Grade.GOAL.at(LEVEL);
        List<Shot> shots = new ArrayList<>();
        // Compiles the code and loads the terrain before anything is compared.
        shots.add(shot(base, "rocket_warm_full" + Shot.FPS_SUFFIX, g.liftoff + 1.2, NOON, 18, 3, 30, 0, 24, 0));
        for (String quality : List.of("off", "small", "medium", "full")) {
            shots.add(shot(base, "rocket_idle_" + quality + Shot.FPS_SUFFIX, -0.001, NOON, 30, 6, 40, 0, 34, 0));
            if (!quality.equals("off")) {
                shots.add(shot(base, "rocket_launch_" + quality + Shot.FPS_SUFFIX, g.liftoff + 1.2, NOON, 18, 3, 30, 0, 24, 0));
                shots.add(shot(base, "rocket_catch_" + quality + Shot.FPS_SUFFIX, g.boostersCaught - 3, NOON, 13, 54, 40, 0, 52, 0));
            }
        }
        // The tallest site has the most faces.
        double tip = RocketSite.level(RocketSite.LAST_LEVEL).tip() / 16;
        for (String quality : List.of("small", "full")) {
            shots.add(shot(base, RocketSite.LAST_LEVEL, "rocket_tallest_idle_" + quality + Shot.FPS_SUFFIX, -0.001, NOON, 30, 6, 40, 0, tip * 0.6, 0));
            shots.add(shot(base, RocketSite.LAST_LEVEL, "rocket_tallest_quay_" + quality + Shot.FPS_SUFFIX, -0.001, NOON, -5, 1.7, 27, 0, tip * 0.45, 0));
        }
        shots.add(shot(base, "rocket_idle_full_x4" + Shot.FPS_SUFFIX, -0.001, NOON, 30, 6, 40, 0, 34, 0));
        // Standing in the smoke, where every pixel is covered by cubes several times over.
        shots.add(shot(base, "rocket_smoke_full" + Shot.FPS_SUFFIX, g.liftoff + 1.8, NOON, 28, 2, 3, 0, 14, 0));
        shots.add(shot(base, "rocket_night_full" + Shot.FPS_SUFFIX, g.liftoff + 1.2, NIGHT, 18, 3, 30, 0, 24, 0));
        return shots;
    }

    /** The guided view of a whole flight from each site that grew, filmed by {@code RocketFilmRun}; a shot is the site after its film. */
    static List<Shot> film(ServerLevel level, ServerPlayer player, BlockPos base) {
        place(level, player, base);
        return IntStream.rangeClosed(1, RocketSite.LAST_LEVEL)
                .mapToObj(size -> shot(base, size, FILM + "_" + size, -0.001, NOON, 38, 9, 62, 0, 36, 0)).toList();
    }

    /** The player's benchmark, whole or quick, then its result screen. */
    static List<Shot> bench(ServerLevel level, ServerPlayer player, BlockPos base, boolean quick) {
        place(level, player, base);
        return List.of(shot(base, quick ? "rocket_bench_quick" : "rocket_bench", -0.001, NOON, 30, 6, 40, 0, 34, 0));
    }

    /**
     * The game as a team plays it, on the first site: a goal brought by hand and by hopper, the crane, the launch, the
     * whole ordinary flight in real time; then a bigger goal by hoppers alone, the stage it opens, and the site grown.
     * The client uses its own hand (see {@code RocketSceneHooks}); the last shot saves the world in the middle of a flight.
     */
    static List<Shot> play(ServerLevel level, ServerPlayer player, BlockPos base) {
        ElevatorScene.place(level, player, controller(base), Direction.SOUTH, ElevatorPhases.LAST);
        // The team's own, as after placing the kit: a stage that opens has to find it.
        GlobalPos post = GlobalPos.of(level.dimension(), controller(base));
        PlacedElevators.get(level.getServer()).add(elevator(level.getServer(), base).getLinkedProgressionId(), post);
        PlacedElevators.get(level.getServer()).setPhase(post, ElevatorPhases.LAST);
        List<Shot> shots = new ArrayList<>();
        shots.add(play(base, "01_goal_asked", -6, 3.2, 22, 0, 3, 8, server -> goal(server, base, "first", "iron_ingot 32", "copper_ingot 16"), pad -> true));
        shots.add(play(base, "02_hand", -9.5, 1.7, 17.4, -9.5, 0.6, 14.5, server -> hold(server, new ItemStack(Items.IRON_INGOT, 20)), pad -> true));
        shots.add(play(base, "03_half_there", -6, 3.2, 22, 0, 3, 8, server -> hold(server, ItemStack.EMPTY), pad -> true));
        shots.add(play(base, "04_hoppers", 14, 3.4, 21, 8.5, 1.5, 14.5, server -> {
            hopper(server, base, 3, new ItemStack(Items.COPPER_INGOT, 20));
            hopper(server, base, 0, new ItemStack(Items.IRON_INGOT, 20));
        }, RocketPad::isLoading));
        shots.add(play(base, "05_crane", 16, 9, 30, 0, 14, 4, server -> { }, pad -> seconds(server(level), base) > -27));
        shots.add(play(base, "06_crane_late", -20, 12, 26, 0, 22, 2, server -> { }, pad -> seconds(server(level), base) > -9));
        shots.add(play(base, "07_ready", -2, 2.6, 16.5, 0, 2, 9, server -> { }, pad -> seconds(server(level), base) > -0.01));
        shots.add(play(base, "08_launch", 0.4, 2.4, 12.6, 0.5, 1.5, 9.5, server -> elevator(server, base).launch(player), pad -> pad.show() != null));
        for (Object[] at : new Object[][] {{"09_countdown", 1.0, 5.0, 1.7, 24.0, 0.0, 26.0, 0.0}, {"10_liftoff", 4.6, 14.0, 1.7, 34.0, 0.0, 34.0, 0.0},
                {"11_away", 12.0, 14.0, 1.7, 34.0, 0.0, 50.0, 0.0}, {"12_back", 42.5, 22.0, 6.0, 48.0, 0.0, 60.0, 0.0},
                {"13_caught", 47.5, 24.0, 20.0, 40.0, 0.0, 50.0, 0.0}, {"14_lowered", 58.0, 30.0, 8.0, 46.0, 0.0, 34.0, 0.0}, {"15_refuel", 69.0, 30.0, 8.0, 46.0, 0.0, 28.0, 0.0}}) {
            double when = (double) at[1];
            shots.add(play(base, (String) at[0], (double) at[2], (double) at[3], (double) at[4], (double) at[5], (double) at[6], (double) at[7], server -> { },
                    pad -> seconds(server(level), base) >= when));
        }
        shots.add(play(base, "16_second_goal", -6, 3.2, 22, 0, 3, 8, server -> {
            goal(server, base, "second", "iron_ingot 8", "gold_ingot 8", "redstone 8");
            hopper(server, base, 3, new ItemStack(Items.GOLD_INGOT, 8));
            hopper(server, base, 0, new ItemStack(Items.IRON_INGOT, 8), new ItemStack(Items.REDSTONE, 8));
        }, RocketPad::isLoading));
        shots.add(play(base, "17_launch_early", 0.4, 2.4, 12.6, 0.5, 1.5, 9.5, server -> elevator(server, base).launch(player), pad -> pad.show() != null && pad.show().size() == Size.GOAL));
        shots.add(play(base, "18_big_liftoff", -20, 1.7, 40, 0, 34, 0, server -> command(server, "arffornia rocket jump ignition"), pad -> seconds(server(level), base) >= 8));
        shots.add(play(base, "19_stage_opens", 34, 16, 44, 0, 14, 0, server -> {
            command(server, "arffornia rocket jump end");
            SpaceElevatorBlockEntity elevator = elevator(server, base);
            ProgressionSnapshot now = Progressions.find(server, elevator.getLinkedProgressionId()).orElseThrow();
            Progressions.store(server, new ProgressionSnapshot(now.id(), now.completedMilestones(), null, false, now.completedKeys(), 3, null));
        }, pad -> pad.show() != null && pad.show().size() == Size.STAGE));
        shots.add(play(base, "19a_site_grown", 34, 16, 44, 0, 14, 0, server -> command(server, "arffornia rocket jump end"), pad -> pad.level() == 2));
        shots.add(play(base, "19b_new_stands", 0, 5, 27, 0, 3, 8, server -> goal(server, base, "third", "iron_ingot 8", "gold_ingot 8", "redstone 8", "quartz 8"), pad -> true));
        shots.add(play(base, "20_save_in_flight", 20, 4, 44, 0, 34, 0, server -> {
            command(server, "arffornia rocket launch stage");
            command(server, "arffornia rocket jump liftoff");
            server.saveEverything(false, true, true);
        }, pad -> true));
        return shots;
    }

    private static MinecraftServer server(ServerLevel level) {
        return level.getServer();
    }

    private static SpaceElevatorBlockEntity elevator(MinecraftServer server, BlockPos base) {
        return (SpaceElevatorBlockEntity) server.overworld().getBlockEntity(controller(base));
    }

    private static double seconds(MinecraftServer server, BlockPos base) {
        return elevator(server, base).pad().moment(server.overworld().getGameTime()).seconds();
    }

    private static Shot play(BlockPos base, String name, double x, double y, double z, double tx, double ty, double tz, Consumer<MinecraftServer> before, Predicate<RocketPad> ready) {
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(PREFIX + "play_" + name, foot.add(x, y, z), foot.add(tx, ty, tz), Optional.empty(), server -> ready.test(elevator(server, base).pad()), before, true);
    }

    private static void hold(MinecraftServer server, ItemStack stack) {
        server.getPlayerList().getPlayers().getFirst().getInventory().setItem(0, stack);
        server.getPlayerList().getPlayers().getFirst().getInventory().selected = 0;
    }

    /** Targets a goal made for the scene, each requirement written {@code item count}. */
    private static void goal(MinecraftServer server, BlockPos base, String name, String... asked) {
        goal(server, elevator(server, base), "scene/" + name, 1, List.of(asked));
    }

    static Item item(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(name));
    }

    static void goal(MinecraftServer server, SpaceElevatorBlockEntity elevator, String key, int stage, List<String> asked) {
        ProgressionBackends.fake().putModelMilestone(key, stage);
        ProgressionModels.apply(server, ProgressionModel.of(ProgressionBackends.fake().model(), key));
        ProgressionSnapshot now = Progressions.find(server, elevator.getLinkedProgressionId()).orElseThrow();
        Progressions.store(server, new ProgressionSnapshot(now.id(), now.completedMilestones(), key.hashCode(), false, now.completedKeys(), stage, key));
        elevator.setCachedMilestoneDetails(new ArfforniaApiDtos.MilestoneDetails(key.hashCode(), key, "Scene goal", "", 1, 1, 0, List.of(), asked.stream()
                .map(line -> line.split(" ")).map(line -> new ArfforniaApiDtos.MilestoneRequirement("minecraft:" + line[0], line[0], Integer.parseInt(line[1]))).toList()));
    }

    /** A hopper against the port of a stand, where a player would end a line. */
    private static void hopper(MinecraftServer server, BlockPos base, int stand, ItemStack... content) {
        BlockPos port = base.offset(stand == 0 ? -10 : 9, 0, 14);
        Direction side = elevator(server, base).portFront(port).orElseThrow();
        BlockPos at = port.relative(side);
        server.overworld().setBlockAndUpdate(at, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, side.getOpposite()));
        for (int i = 0; i < content.length; i++) {
            ((HopperBlockEntity) server.overworld().getBlockEntity(at)).setItem(i, content[i]);
        }
    }

    /**
     * A running flight started by the commands: the guided view joined, left and joined again with its key, then a
     * player who comes back from another dimension in the middle of it.
     */
    static List<Shot> live(ServerLevel level, ServerPlayer player, BlockPos base) {
        place(level, player, base);
        return List.of(
                live(base, "1_invited", server -> {
                    server.overworld().setDayTime(NOON);
                    command(server, "arffornia rocket launch goal");
                    command(server, "arffornia rocket jump liftoff");
                }),
                live(base, "2_key_join", server -> { }),
                live(base, "3_key_leave", server -> { }),
                live(base, "4_key_rejoin", server -> { }),
                live(base, "5_key_leave_again", server -> { }),
                live(base, "6_elsewhere", server -> { }),
                live(base, "7_back_late", server -> { }),
                live(base, "8_typed_hold", server -> { }));
    }

    /** What the HUD of a hungry player in survival shows from the ground, then in the guided view, while the team only has its module left to deliver. */
    static List<Shot> view(ServerLevel level, ServerPlayer player, BlockPos base) {
        place(level, player, base);
        level.setDayTime(NOON);
        MinecraftServer server = level.getServer();
        long team = elevator(server, base).getLinkedProgressionId();
        PlacedElevators.get(server).add(team, GlobalPos.of(level.dimension(), controller(base)));
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1, null,
                new StageModule(1, 7, 7, 0.8, List.of(new StageModule.Part("arffornia:seed_core", 32, 12)))));
        return List.of(watched(base, "1_ground_ship", "ship"), watched(base, "2_guided_ascent", "ascent"), watched(base, "3_guided_ship", "ship"),
                watched(base, "4_guided_refuel", "refuel"));
    }

    private static Shot watched(BlockPos base, String name, String step) {
        double from = RocketTimeline.of(Grade.ORDINARY.at(LEVEL)).steps().stream().filter(at -> at.name().equals(step)).findFirst().orElseThrow().from();
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(PREFIX + "view_" + name, foot.add(17, 1.7, 45), foot.add(0, 25, 0), Optional.empty(), server -> seconds(server, base) >= from + 4, server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SURVIVAL);
            player.getFoodData().setFoodLevel(14);
            player.getFoodData().setExhaustion(3.5F);
            elevator(server, base).pad().setShow(RocketShow.at(Size.ORDINARY, LEVEL, server.overworld().getGameTime() - (long) (from * 20)));
            elevator(server, base).flightChanged();
        }, true);
    }

    /** A whole flight of the biggest size heard from the foot of the tower, then from far away, then its start in the guided view. */
    static List<Shot> sound(ServerLevel level, ServerPlayer player, BlockPos base) {
        place(level, player, base);
        List<Shot> shots = new ArrayList<>();
        for (double when : new double[] {0, 9.5, 12, 16.5, 31.5, 43.5, 90, 146, 156, 200, 225, 265, 311, 319}) {
            shots.add(heard(base, "near", when, 20));
        }
        for (double when : new double[] {0, 9.5, 13, 43.5, 90, 146, 158}) {
            shots.add(heard(base, "far", when, 150));
        }
        for (double when : new double[] {0, 12, 20}) {
            shots.add(heard(base, "guided", when, 20));
        }
        return shots;
    }

    /** The picture is taken {@code when} seconds after the lever, which the first one pulls. */
    private static Shot heard(BlockPos base, String from, double when, double away) {
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(SOUND + from + String.format(Locale.ROOT, "_%05.1f", when), foot.add(0, 3, away), foot.add(0, 30, 0), Optional.empty(),
                server -> seconds(server, base) >= when, server -> {
            if (when == 0) {
                server.overworld().setDayTime(NOON);
                elevator(server, base).pad().setShow(RocketShow.at(Size.STAGE, LEVEL, server.overworld().getGameTime() + 100));
                elevator(server, base).flightChanged();
            }
        }, true);
    }

    private static Shot live(BlockPos base, String name, Consumer<MinecraftServer> before) {
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(PREFIX + "live_" + name, foot.add(-46, 6, 70), foot.add(0, 60, 0), Optional.empty(), server -> true, before, true);
    }

    private static void command(MinecraftServer server, String line) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(server.overworld()), line);
    }

    private static Shot shot(BlockPos base, String name, double seconds, int time, double x, double y, double z, double tx, double ty, double tz) {
        return shot(base, LEVEL, name, seconds, time, x, y, z, tx, ty, tz);
    }

    private static Shot shot(BlockPos base, int size, String name, double seconds, int time, double x, double y, double z, double tx, double ty, double tz) {
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(name, foot.add(x, y, z), foot.add(tx, ty, tz), Optional.empty(), server -> true, server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(time);
            SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) level.getBlockEntity(controller(base));
            if (elevator.level() != size) {
                elevator.resize(size);
            }
            elevator.pad().setShow(RocketShow.held(Size.GOAL, size, seconds));
            elevator.flightChanged();
        }, false);
    }
}
