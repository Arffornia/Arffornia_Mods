package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import fr.thegostsniperfr.arffornia.tutorial.PlotMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** The guided view joined where land is in its way: the tour's plot, a hillside, a wall, a pit, a base underground and far away. */
final class LaunchLandScene {
    static final String SCENE = "rocket_land";
    private static final int APART = 220, REACH = 60, POST_AHEAD = 9, TOUR_HEIGHT = 120, ROOM_DEPTH = 6;
    /** The tour's tower from the plot's corner, as its template places it. */
    private static final BlockPos TOUR_TOWER = new BlockPos(17, 1, -12);
    /** Seconds after the lever: the wide shot, the one from the ground, the climb. */
    private static final double[] MOMENTS = {0.8, 3.5, 7};

    private LaunchLandScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos origin) {
        Map<String, BlockPos> sites = new LinkedHashMap<>();
        BlockPos plot = new BlockPos(origin.getX(), TOUR_HEIGHT, origin.getZ() - APART);
        StructureTemplate template = level.getServer().getStructureManager().get(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "tutorial/factory_v1")).orElseThrow();
        template.placeInWorld(level, plot, plot, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
        PlotMarkers.apply(level, plot, template, (spawn, yaw) -> {
        }, groups -> {
        });
        sites.put("tour", plot.offset(TOUR_TOWER));
        sites.put("hillside", site(level, player, origin, (x, z) -> Math.clamp(z - 10, 0, 45)));
        sites.put("wall", site(level, player, origin.offset(APART, 0, 0), (x, z) -> z == 20 || z == 21 ? 30 : 0));
        sites.put("pit", site(level, player, origin.offset(0, 0, APART), (x, z) -> 24));
        BlockPos flat = site(level, player, origin.offset(APART, 0, APART), (x, z) -> 0);
        sites.put("underground", flat);
        sites.put("afar", flat);
        BlockPos room = flat.offset(26, -ROOM_DEPTH, 12);
        BlockPos.betweenClosed(room.offset(-2, 0, -2), room.offset(2, 2, 2)).forEach(at -> level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));

        List<Shot> shots = new ArrayList<>();
        sites.forEach((name, post) -> {
            Vec3 foot = Vec3.atBottomCenterOf(post);
            Vec3 eye = switch (name) {
                case "tour" -> Vec3.atLowerCornerOf(plot).add(17.5, 6.6, 24.5);
                case "underground" -> Vec3.atBottomCenterOf(room).add(0, 1.6, 0);
                case "afar" -> foot.add(30, 1.6, 115);
                default -> foot.add(3, 1.6, 6);
            };
            for (double moment : MOMENTS) {
                shots.add(new Shot("rocket_land_" + name + "_guided_" + Math.round(moment * 10), eye, foot.add(0, 25, -POST_AHEAD), Optional.empty(), server -> true, server -> {
                    for (BlockPos other : sites.values()) {
                        SpaceElevatorBlockEntity elevator = (SpaceElevatorBlockEntity) level.getBlockEntity(other);
                        elevator.pad().setShow(other.equals(post) ? RocketShow.held(RocketShow.Size.ORDINARY, 0, moment) : null);
                        elevator.flightChanged();
                    }
                }, true));
            }
        });
        return shots;
    }

    /** A finished site on {@code base}, then the land raised around it; the game would refuse to build in it. */
    private static BlockPos site(ServerLevel level, ServerPlayer player, BlockPos base, IntBinaryOperator height) {
        BlockPos post = base.offset(0, 0, POST_AHEAD);
        ElevatorScene.place(level, player, post, Direction.SOUTH, ElevatorPhases.LAST);
        for (int x = -REACH; x <= REACH; x++) {
            for (int z = -REACH; z <= REACH; z++) {
                int top = Math.abs(x) <= 12 && Math.abs(z) <= 13 ? 0 : height.applyAsInt(x, z);
                for (int y = 0; y < top; y++) {
                    level.setBlock(base.offset(x, y, z), (y == top - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        return post;
    }
}
