package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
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
import java.util.function.Predicate;

/**
 * The Space Elevator's placeholder at each build phase, side by side, built through the Elevator's own build path,
 * then two placement previews: one that fits, one with a pillar in the way. Shots whose name starts with
 * {@link #PREVIEW} have the client pin the preview on their target.
 */
final class ElevatorScene {
    static final String PREVIEW = "elevator_preview";
    private static final int SPACING = 24;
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
        return shots;
    }

    /** Where a preview shot's kit is aimed: its camera looks at the middle of the tower, not at the controller. */
    static BlockPos previewSite(Shot shot) {
        return BlockPos.containing(shot.target().subtract(PREVIEW_AIM));
    }

    /** The kit as a player places it, facing north, then each phase paid into its storage and built. */
    private static void place(ServerLevel level, ServerPlayer player, BlockPos controller, int phase) {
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
