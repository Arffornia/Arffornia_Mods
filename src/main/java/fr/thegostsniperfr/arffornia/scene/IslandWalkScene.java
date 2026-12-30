package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.config.TutorialConfig;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import fr.thegostsniperfr.arffornia.tutorial.RocketIsland;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** The rocket's island as a visitor walks it, at eye height, after the same {@code /rocket} a player types. */
final class IslandWalkScene {
    static final String SCENE = "rocket_island";
    private static final double EYES = 1.62;
    /** The client says it drew everything before it has the island. */
    private static final int ISLAND_TICKS = 120;

    private IslandWalkScene() {
    }

    static List<Shot> build(ServerPlayer player) {
        TutorialConfig.ROCKET_ISLAND.set(true);
        player.setOnGround(true);
        RocketIsland.Visit visit = RocketIsland.visit(player);
        if (visit != RocketIsland.Visit.ARRIVED) {
            throw new IllegalStateException("the visit was refused: " + visit);
        }
        long since = player.serverLevel().getGameTime();
        BoundingBox ground = RocketIsland.ground();
        BlockPos middle = ground.getCenter();
        Vec3 rocket = Vec3.atBottomCenterOf(middle).add(0, 22, 0);
        Vec3 arrival = new Vec3(middle.getX() + 0.5, middle.getY() + EYES, ground.maxZ() - 0.5);
        Vec3 corner = new Vec3(ground.maxX() - 3, middle.getY() + EYES, ground.maxZ() - 3);
        Vec3 behind = new Vec3(ground.minX() + 5, middle.getY() + EYES, ground.minZ() + 2);
        Vec3 side = new Vec3(ground.minX() + 1.5, middle.getY() + EYES, middle.getZ() + 0.5);
        return List.of(
                shot("arrival", arrival, rocket.subtract(0, 12, 0), true, since),
                shot("post", Vec3.atBottomCenterOf(RocketIsland.CONTROLLER).add(3, EYES, 3), rocket.subtract(0, 16, 0), false, since),
                shot("corner", corner, rocket.subtract(0, 6, 0), false, since),
                shot("side", side, rocket.subtract(0, 8, 0), false, since),
                shot("behind", behind, rocket.subtract(0, 10, 0), false, since),
                shot("edge", corner, corner.add(4, -3, 10), false, since));
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, boolean gui, long since) {
        return new Shot(SCENE + "_" + name, eye, target, Optional.empty(), server -> server.overworld().getGameTime() - since > ISLAND_TICKS, server -> {
        }, gui);
    }
}
