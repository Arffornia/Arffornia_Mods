package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.heliostat.HeliostatLinks;
import fr.thegostsniperfr.arffornia.machine.heliostat.MirrorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.heliostat.ReceiverBlockEntity;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The Heliostat Field scene of {@code make scene SCENE=heliostat}: a receiver on a casing tower, a turbine at its foot
 * and two arcs of mirrors linked with the Wrench, shot at noon, in the morning and late afternoon, the
 * receiver's status line with the HUD on, then in the rain (run it with {@code SCENE_LANG=fr_fr} for French).
 */
final class HeliostatScene {
    private static final int TOWER = 5;
    private static final int[][] MIRRORS = {
            {-6, -4}, {-3, -6}, {0, -7}, {3, -6}, {6, -4}, {-8, -1}, {8, -1},
            {-6, 4}, {-3, 6}, {0, 7}, {3, 6}, {6, 4}, {-9, 3}, {9, 3}, {-4, -9}, {4, -9},
    };

    private HeliostatScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos ground) {
        for (int y = 1; y <= TOWER; y++) {
            level.setBlock(ground.above(y), ModBlocks.MACHINE_CASING.get().defaultBlockState(), Block.UPDATE_ALL);
        }
        BlockPos receiverPos = ground.above(TOWER + 1);
        level.setBlock(receiverPos, ModBlocks.HELIOSTAT_RECEIVER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(ground.above().east(), ModBlocks.STEAM_TURBINE.get().defaultBlockState(), Block.UPDATE_ALL);
        ReceiverBlockEntity receiver = (ReceiverBlockEntity) level.getBlockEntity(receiverPos);
        long team = Progressions.activeProgressionOf(player);
        receiver.claim(team);
        ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
        for (int[] offset : MIRRORS) {
            BlockPos mirror = ground.offset(offset[0], 1, offset[1]);
            level.setBlock(mirror, ModBlocks.HELIOSTAT_MIRROR.get().defaultBlockState(), Block.UPDATE_ALL);
            ((MirrorBlockEntity) level.getBlockEntity(mirror)).claim(team);
            HeliostatLinks.selectMirror(wrench, player, mirror);
            HeliostatLinks.linkTo(wrench, player, receiver);
        }
        receiver.ports().fill(new FluidStack(Fluids.WATER, ReceiverBlockEntity.WATER_CAPACITY), IFluidHandler.FluidAction.EXECUTE);

        Vec3 centre = Vec3.atCenterOf(ground.above(3));
        Vec3 wide = centre.add(14, 9, 16);
        Predicate<MinecraftServer> hot = server -> receiver.validMirrors() == MIRRORS.length && receiver.heat() > 0;
        Predicate<MinecraftServer> wet = server -> hot.test(server) && server.overworld().getRainLevel(1.0F) >= 1.0F;
        Vec3 receiverCentre = Vec3.atCenterOf(receiverPos);
        return List.of(
                shot("heliostat_noon", wide, centre, hot, sky(6000, false), false),
                shot("heliostat_morning", wide, centre, hot, sky(1500, false), false),
                shot("heliostat_afternoon", wide, centre, hot, sky(10500, false), false),
                shot("heliostat_afternoon_close", centre.add(2, 1, 12), Vec3.atCenterOf(ground.offset(0, 1, 6)), hot, sky(10500, false), false),
                shot("heliostat_status", receiverCentre.add(3, 0.5, 3.5), receiverCentre, hot, sky(6000, false)
                        .andThen(server -> player.displayClientMessage(receiver.statusLine(), true)), true),
                shot("heliostat_rain", wide, centre, wet, sky(6000, true), false));
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, Predicate<MinecraftServer> ready, Consumer<MinecraftServer> setup, boolean gui) {
        return new Shot(name, eye, target, Optional.empty(), ready, setup, gui);
    }

    private static Consumer<MinecraftServer> sky(long dayTime, boolean rain) {
        return server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(dayTime);
            level.setWeatherParameters(rain ? 0 : 1_000_000, rain ? 1_000_000 : 0, rain, false);
        };
    }
}
