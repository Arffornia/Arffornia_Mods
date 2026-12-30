package fr.thegostsniperfr.arffornia.client.rocket;

import java.io.IOException;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import fr.thegostsniperfr.arffornia.client.screen.SpaceElevatorScreen;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import fr.thegostsniperfr.arffornia.scene.RocketScene;
import fr.thegostsniperfr.arffornia.scene.StageOpeningScene;

import java.util.Locale;

/** What the scene harness needs of the rocket: the quality a shot names, and the timings of its frames. */
public final class RocketSceneHooks {
    /** The shot had its guided view: one that closes by itself is not opened again, so the picture shows it. */
    private static boolean hadGuidedView;

    private RocketSceneHooks() {
    }

    public static void prepare(String shot) {
        hadGuidedView = false;
        if (!shot.startsWith(RocketScene.PREFIX)) {
            return;
        }
        if (shot.contains("bench")) {
            RocketQuality.forced = null;
            type(shot.contains("quick") ? "arffornia bench rocket quick" : "arffornia bench rocket");
            return;
        }
        if (shot.startsWith(RocketScene.SOUND)) {
            Minecraft.getInstance().options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
        }
        RocketRenderer.copies = shot.contains("_x4") ? 4 : 1;
        RocketClient.hidden = shot.contains("_off");
        for (RocketQuality quality : RocketQuality.values()) {
            if (shot.contains("_" + quality.name().toLowerCase(Locale.ROOT))) {
                RocketQuality.forced = quality;
            }
        }
    }

    /** In the live scene: joins or leaves the camera, or changes dimension, early in a shot that says so, then logs both clocks. */
    public static void tick(Minecraft mc, MinecraftServer server, String shot, int ticks) throws IOException {
        if (ticks == 20 && shot.startsWith(RocketScene.PREFIX + "play") && shot.endsWith("_hand")) {
            BlockHitResult aimed = (BlockHitResult) mc.player.pick(4.5, 1, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, aimed);
            Arffornia.LOGGER.info("Rocket play {}: used {} at {}", shot, mc.level.getBlockState(aimed.getBlockPos()), aimed.getBlockPos());
        }
        if (ticks == 20 && shot.startsWith(RocketScene.FILM) && !RocketFilmRun.isDone(shot)) {
            RocketView site = RocketClient.nearest(false);
            RocketFilmRun.start(shot, BlockPos.containing(site.toWorld(0.5, 0.5, 9.5)), Direction.fromYRot(site.yaw), RocketShow.Size.GOAL, site.level().index());
        }
        if (ticks == 6 && shot.startsWith(StageOpeningScene.SCENE) && mc.screen instanceof SpaceElevatorScreen screen) {
            screen.showBuildTab(false);
        }
        // A rocket far from the last shot's is only known once its chunk is here, up to 13 ticks later.
        if (ticks >= 6 && shot.startsWith(RocketScene.PREFIX) && shot.contains("_guided_") && !hadGuidedView) {
            if (!RocketCamera.active()) {
                RocketCamera.toggle();
            }
            hadGuidedView = RocketCamera.active();
        }
        if (!shot.startsWith(RocketScene.PREFIX + "live")) {
            return;
        }
        if (ticks == 6 && shot.contains("_key")) {
            RocketCamera.toggle();
        }
        if (ticks == 6 && shot.contains("_elsewhere")) {
            server.execute(() -> server.getPlayerList().getPlayers().getFirst().teleportTo(server.getLevel(Level.NETHER), 0, 100, 0, 0, 0));
        }
        if (ticks == 6 && shot.contains("_typed_hold")) {
            type("arffornia rocket hold");
        }
        if (ticks == 29) {
            RocketView known = RocketClient.nearest(false);
            ServerLevel overworld = server.overworld();
            double there = RocketScene.live(overworld).map(pad -> pad.moment(overworld.getGameTime()).seconds()).orElse(Double.NaN);
            Arffornia.LOGGER.info(String.format(Locale.ROOT, "Rocket live %s: client %.2f s, server %.2f s, guided view %s, show known %s, dimension %s", shot,
                    known == null ? Double.NaN : known.seconds, there, RocketCamera.active(), known != null, mc.level.dimension().location()));
        }
    }

    /** Seconds since the lever of the nearest rocket, or not a number. */
    public static double seconds() {
        RocketView known = RocketClient.nearest(false);
        return known == null ? Double.NaN : known.seconds;
    }

    private static void type(String command) {
        Minecraft.getInstance().player.connection.sendCommand(command);
    }

    /** A benchmark is playing: the shot is its result screen. */
    public static boolean busy() {
        return RocketBench.running() || RocketFilmRun.running();
    }

    public static void startTiming() {
        RocketTimers.start();
    }

    public static String timings(String shot) {
        if (!shot.startsWith(RocketScene.PREFIX)) {
            return "";
        }
        String line = RocketTimers.report() + String.format(Locale.ROOT, " draws=%d quads=%d puffs=%d", RocketRenderer.drawCalls, RocketRenderer.quads, RocketRenderer.puffsDrawn);
        RocketTimers.stop();
        return line;
    }
}
