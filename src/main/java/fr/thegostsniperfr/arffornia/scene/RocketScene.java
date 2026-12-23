package fr.thegostsniperfr.arffornia.scene;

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
import fr.thegostsniperfr.arffornia.rocket.RocketShow.Size;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The rocket show held at its main moments ({@code rocket}), and the same moments timed at each quality level
 * ({@code rocket_fps}). The client reads the level, or {@code off}, from the shot's name.
 */
public final class RocketScene {
    /** Shot names that start with this set the client's rocket quality. */
    public static final String PREFIX = "rocket_";
    private static final int NOON = 5000, NIGHT = 17000;

    /** The first site with boosters: every part of the show is in it. */
    private static final int LEVEL = 2;
    private static final int POST_AHEAD = 9;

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
        return ElevatorSite.elevatorsNear(level, level.players().getFirst().blockPosition(), 200).stream().findFirst().map(SpaceElevatorBlockEntity::pad);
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
        shots.add(shot(base, "rocket_idle_full_x4" + Shot.FPS_SUFFIX, -0.001, NOON, 30, 6, 40, 0, 34, 0));
        // Standing in the smoke, where every pixel is covered by cubes several times over.
        shots.add(shot(base, "rocket_smoke_full" + Shot.FPS_SUFFIX, g.liftoff + 1.8, NOON, 28, 2, 3, 0, 14, 0));
        shots.add(shot(base, "rocket_night_full" + Shot.FPS_SUFFIX, g.liftoff + 1.2, NIGHT, 18, 3, 30, 0, 24, 0));
        return shots;
    }

    /** The player's benchmark, whole or quick, then its result screen. */
    static List<Shot> bench(ServerLevel level, ServerPlayer player, BlockPos base, boolean quick) {
        place(level, player, base);
        return List.of(shot(base, quick ? "rocket_bench_quick" : "rocket_bench", -0.001, NOON, 30, 6, 40, 0, 34, 0));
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

    private static Shot live(BlockPos base, String name, Consumer<MinecraftServer> before) {
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(PREFIX + "live_" + name, foot.add(-46, 6, 70), foot.add(0, 60, 0), Optional.empty(), server -> true, before, true);
    }

    private static void command(MinecraftServer server, String line) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(server.overworld()), line);
    }

    private static Shot shot(BlockPos base, String name, double seconds, int time, double x, double y, double z, double tx, double ty, double tz) {
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(name, foot.add(x, y, z), foot.add(tx, ty, tz), Optional.empty(), server -> true, server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(time);
            SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) level.getBlockEntity(controller(base));
            elevator.pad().setShow(RocketShow.held(Size.GOAL, LEVEL, seconds));
            elevator.flightChanged();
        }, false);
    }
}
