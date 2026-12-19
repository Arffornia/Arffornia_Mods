package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ConsoleLever;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/**
 * The Space Elevator at each build phase, side by side, built through the Elevator's own build path,
 * then two placement previews: one that fits, one with a pillar in the way. Shots whose name starts with
 * {@link #PREVIEW} have the client pin the preview on their target.
 */
final class ElevatorScene {
    static final String PREVIEW = "elevator_preview";
    private static final int SPACING = 24;
    private static final int LONE_APART = 320;
    /** Ten seconds of the launch, two ticks apart: the portal flare, the capsule lift and the climb. */
    private static final int LAUNCH_FRAMES = 100;
    /** Timed views alternate, so a slow moment of the machine does not land on one side only. */
    private static final int FPS_ROUNDS = 3;
    /** The four seconds of a field ring coming in. */
    private static final int STAGE_UP_FRAMES = 40;
    /** The console lever's whole throw and return ({@link ConsoleLever#DURATION_TICKS}), and a little rest after it. */
    private static final int LEVER_FRAMES = ConsoleLever.DURATION_TICKS / SceneBuilder.Shot.FRAME_TICKS + 6;
    private static final Vec3 PREVIEW_AIM = new Vec3(0, 27, ElevatorLayout.CENTRE_Z);

    private ElevatorScene() {
    }

    static List<Shot> build(MinecraftServer server, ServerLevel level, ServerPlayer player, BlockPos origin) {
        List<Shot> shots = new ArrayList<>();
        for (int phase = ElevatorPhases.KIT; phase <= ElevatorPhases.LAST; phase++) {
            BlockPos controller = origin.offset(SPACING * phase, 0, 0);
            place(level, player, controller, phase);
            double height = phase <= ElevatorPhases.FOUNDATION ? 6 : 27;
            double distance = phase <= ElevatorPhases.FOUNDATION ? 0.7 : 1.4;
            Vec3 centre = Vec3.atCenterOf(controller).add(0, height, ElevatorLayout.CENTRE_Z);
            Vec3 eye = centre.add(-24 * distance, 6 + 4 * distance, -30 * distance);
            shots.add(new Shot("elevator_phase" + phase, eye, centre, Optional.empty(), built(controller, phase)));
            Vec3 middle = Vec3.atCenterOf(controller).add(0, 20, ElevatorLayout.CENTRE_Z);
            shots.add(new Shot("elevator_phase" + phase + "_far", middle.add(-30, 14, -66), middle, Optional.empty(), built(controller, phase)));
        }
        BlockPos last = origin.offset(SPACING * ElevatorPhases.LAST, 0, 0);
        Vec3 tower = Vec3.atCenterOf(last).add(0, 27, ElevatorLayout.CENTRE_Z);
        shots.add(new Shot("elevator_front", tower.add(0, 0, -58), tower, Optional.empty(), built(last, ElevatorPhases.LAST)));
        shots.add(new Shot("elevator_corner", tower.add(-40, 8, -40), tower, Optional.empty(), built(last, ElevatorPhases.LAST)));
        Vec3 mastTop = Vec3.atCenterOf(last).add(0, 50, ElevatorLayout.CENTRE_Z);
        shots.add(new Shot("elevator_mast_top", mastTop.add(-11, 4, -13), mastTop, Optional.empty(), built(last, ElevatorPhases.LAST)));
        shots.add(new Shot("elevator_far_64", tower.add(-40, 6, -50), tower, Optional.empty(), built(last, ElevatorPhases.LAST)));
        shots.add(new Shot("elevator_all_phases", Vec3.atCenterOf(origin).add(SPACING * 1.5, 40, -95),
                Vec3.atCenterOf(origin).add(SPACING * 1.5, 20, ElevatorLayout.CENTRE_Z), Optional.empty(), built(last, ElevatorPhases.LAST)));

        BlockPos free = origin.offset(SPACING * 5, 0, 0);
        BlockPos blocked = origin.offset(SPACING * 6 + 4, 0, 0);
        for (int y = 0; y < 30; y++) {
            level.setBlock(blocked.offset(2, y, 6), Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (BlockPos site : List.of(free, blocked)) {
            Vec3 centre = Vec3.atCenterOf(site).add(PREVIEW_AIM);
            String name = PREVIEW + (site == free ? "_fits" : "_blocked");
            shots.add(new Shot(name, centre.add(-36, 12, -46), centre, Optional.empty(), server1 -> true));
        }
        shots.addAll(lone(level, player, origin.offset(LONE_APART, 0, 0)));
        return shots;
    }

    /**
     * A finished Elevator alone, out of render distance of the others: its four sides, its bay, the far view, a launch,
     * and two timed views from the same spot (looking away, then at the tower), whose difference is the tower's frame cost.
     */
    private static List<Shot> lone(ServerLevel level, ServerPlayer player, BlockPos controller) {
        place(level, player, controller, ElevatorPhases.LAST);
        PlacedElevators.get(level.getServer()).remove(GlobalPos.of(level.dimension(), controller));
        Predicate<MinecraftServer> ready = built(controller, ElevatorPhases.LAST);
        Vec3 tower = Vec3.atCenterOf(controller).add(0, 27, ElevatorLayout.CENTRE_Z);
        Vec3 base = Vec3.atCenterOf(controller).add(0, 4, ElevatorLayout.CENTRE_Z);
        List<Shot> shots = new ArrayList<>();
        shots.add(new Shot("elevator_north", tower.add(0, 6, -60), tower, Optional.empty(), ready));
        shots.add(new Shot("elevator_east", tower.add(60, 6, 0), tower, Optional.empty(), ready));
        shots.add(new Shot("elevator_south", tower.add(0, 6, 60), tower, Optional.empty(), ready));
        shots.add(new Shot("elevator_west", tower.add(-60, 6, 0), tower, Optional.empty(), ready));
        shots.add(new Shot("elevator_bay", Vec3.atCenterOf(controller).add(-3, 2.5, -9), base.add(0, -2, -6), Optional.empty(), ready));
        Vec3 console = Vec3.atCenterOf(controller).add(0, 0.1, 0);
        shots.add(new Shot("elevator_console_left", console.add(-2.2, 1.5, -2.4), console, Optional.empty(), ready));
        shots.add(new Shot("elevator_console_right", console.add(2.4, 1.3, -2.2), console, Optional.empty(), ready));
        shots.add(new Shot("elevator_console_back", console.add(1.8, 1.4, 2.6), console, Optional.empty(), ready));
        shots.add(new Shot("elevator_console_side", console.add(3, 0.8, 0), console, Optional.empty(), ready));
        shots.add(new Shot("elevator_console_base", console.add(-2.5, 2.2, -6.5), console.add(0, 1.5, 4), Optional.empty(), ready));
        // the kit item in hand and on the hotbar: its inventory and held look come from the same block model
        shots.add(new Shot("elevator_console_item", console.add(-2.5, 1.6, -3), console, Optional.empty(), ready, server -> {
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        }, true));
        shots.add(new Shot("elevator_base_up", Vec3.atCenterOf(controller).add(-4, 1, -4), tower.add(0, 6, 0), Optional.empty(), ready));
        shots.add(new Shot("elevator_far_85", tower.add(-45, 10, -72), tower, Optional.empty(), ready));
        Vec3 eye = tower.add(-20, 0, -45);
        for (int round = 1; round <= FPS_ROUNDS; round++) {
            shots.add(new Shot("elevator_empty" + round + Shot.FPS_SUFFIX, eye, eye.add(20, 0, -45), Optional.empty(), ready));
            shots.add(new Shot("elevator_tower" + round + Shot.FPS_SUFFIX, eye, tower, Optional.empty(), ready));
        }
        shots.add(new Shot("elevator_launch", base.add(-14, 6, -30), base.add(0, 4, 0), Optional.empty(), ready,
                server -> server.overworld().blockEvent(controller, ModBlocks.SPACE_ELEVATOR.get(), SpaceElevatorBlockEntity.LAUNCH_EVENT, 0),
                false, LAUNCH_FRAMES));
        shots.add(new Shot("elevator_stage_up", tower.add(-24, 4, -40), tower, Optional.empty(), ready,
                server -> server.overworld().blockEvent(controller, ModBlocks.SPACE_ELEVATOR.get(), SpaceElevatorBlockEntity.STAGE_EVENT, 3),
                false, STAGE_UP_FRAMES));
        // the console lever thrown and let back. The launch fires when the shot is ready, just before its first frame:
        // fired in the setup, it would be over by then (a shot waits for the chunks first).
        AtomicBoolean leverThrown = new AtomicBoolean();
        Predicate<MinecraftServer> throwWhenReady = server -> {
            if (!ready.test(server)) {
                return false;
            }
            if (!leverThrown.getAndSet(true)) {
                server.overworld().blockEvent(controller, ModBlocks.SPACE_ELEVATOR.get(), SpaceElevatorBlockEntity.LAUNCH_EVENT, 0);
            }
            return true;
        };
        // an empty hand: the kit held by the item shot would draw its placement preview over the console
        shots.add(new Shot("elevator_console_launch", console.add(2.1, 0.75, -1.1), console.add(0, 0.4, 0), Optional.empty(), throwWhenReady,
                server -> player.getInventory().setItem(0, ItemStack.EMPTY), false, LEVER_FRAMES));
        return shots;
    }

    /** Where a preview shot's kit is aimed: its camera looks at the middle of the tower, not at the controller. */
    static BlockPos previewSite(Shot shot) {
        return BlockPos.containing(shot.target().subtract(PREVIEW_AIM));
    }

    /** The kit as a player places it, facing north, then each phase paid into its storage and built. */
    static void place(ServerLevel level, ServerPlayer player, BlockPos controller, int phase) {
        level.setBlock(controller, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState().setValue(SpaceElevator.FACING, Direction.NORTH), Block.UPDATE_ALL);
        ModBlocks.SPACE_ELEVATOR.get().setPlacedBy(level, controller, level.getBlockState(controller), player, new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        if (!(level.getBlockEntity(controller) instanceof SpaceElevatorBlockEntity elevator)) {
            throw new IllegalStateException("no Space Elevator at " + controller);
        }
        for (int next = ElevatorPhases.FOUNDATION; next <= phase; next++) {
            for (ElevatorPhases.Cost cost : ElevatorPhases.cost(next)) {
                ItemHandlerHelper.insertItemStacked(elevator.itemHandler, new ItemStack(cost.item(), cost.count()), false);
            }
            if (elevator.buildNextPhase(player) != SpaceElevatorBlockEntity.BuildStatus.BUILT) {
                throw new IllegalStateException("phase " + next + " did not build at " + controller);
            }
        }
        // The scene places one Elevator per phase for one progression; the one-per-team rule is the kit's, not this.
        PlacedElevators.get(level.getServer()).remove(GlobalPos.of(level.dimension(), controller));
    }

    private static Predicate<MinecraftServer> built(BlockPos controller, int phase) {
        return server -> server.overworld().getBlockEntity(controller) instanceof SpaceElevatorBlockEntity elevator && elevator.phase() == phase;
    }
}
