package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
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
 * The Space Elevator at each build phase, then at each level, built through its own build path, then two placement
 * previews: one that fits, one with a pillar in the way. Shots whose name starts with {@link #PREVIEW} have the client
 * pin the preview on their target.
 */
final class ElevatorScene {
    static final String PREVIEW = "elevator_preview";
    /** Sites side by side, out of each other's reach. */
    private static final int SPACING = 100;
    private static final int LONE_APART = 1200;
    private static final Vec3 PREVIEW_AIM = new Vec3(0, 27, 9);

    private ElevatorScene() {
    }

    static List<Shot> build(MinecraftServer server, ServerLevel level, ServerPlayer player, BlockPos origin) {
        List<Shot> shots = new ArrayList<>();
        int site = 0;
        for (int phase = ElevatorPhases.KIT; phase <= ElevatorPhases.LAST; phase++) {
            BlockPos controller = origin.offset(SPACING * site++, 0, 0);
            place(level, player, controller, Direction.NORTH, phase);
            shots.add(whole("elevator_phase" + phase, controller, phase));
        }
        for (int size = 1; size <= RocketSite.LAST_LEVEL; size++) {
            BlockPos controller = origin.offset(SPACING * site++, 0, 0);
            place(level, player, controller, Direction.NORTH, ElevatorPhases.LAST);
            ((SpaceElevatorBlockEntity) level.getBlockEntity(controller)).resize(size);
            shots.add(whole("elevator_level" + size, controller, ElevatorPhases.LAST));
        }
        BlockPos free = origin.offset(SPACING * site++, 0, 0);
        BlockPos blocked = origin.offset(SPACING * site, 0, 0);
        for (int y = 0; y < 30; y++) {
            level.setBlock(blocked.offset(2, y, 6), Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (BlockPos at : List.of(free, blocked)) {
            Vec3 centre = Vec3.atCenterOf(at).add(PREVIEW_AIM);
            shots.add(new Shot(PREVIEW + (at == free ? "_fits" : "_blocked"), centre.add(-36, 12, -56), centre, Optional.empty(), server1 -> true));
        }
        BlockPos alone = origin.offset(LONE_APART, 0, 0);
        place(level, player, alone, Direction.NORTH, ElevatorPhases.LAST);
        Predicate<MinecraftServer> ready = built(alone, ElevatorPhases.LAST);
        Vec3 post = Vec3.atCenterOf(alone);
        shots.add(new Shot("elevator_quay", post.add(-7, 3, -17), post.add(2, 1, 0), Optional.empty(), ready));
        shots.add(new Shot("elevator_post", post.add(-1.5, 1.6, -4.5), post.add(0, 1.6, 0), Optional.empty(), ready));
        return shots;
    }

    private static Shot whole(String name, BlockPos controller, int phase) {
        Vec3 centre = Vec3.atCenterOf(controller).add(0, 30, 9);
        return new Shot(name, centre.add(-48, 10, -72), centre, Optional.empty(), built(controller, phase));
    }

    /** Where a preview shot's kit is aimed: its camera looks at the middle of the tower, not at the controller. */
    static BlockPos previewSite(Shot shot) {
        return BlockPos.containing(shot.target().subtract(PREVIEW_AIM));
    }

    /** The kit as a player places it, then each phase paid into its storage and built. */
    static void place(ServerLevel level, ServerPlayer player, BlockPos controller, Direction facing, int phase) {
        level.setBlock(controller, ModBlocks.SPACE_ELEVATOR.get().defaultBlockState().setValue(SpaceElevator.FACING, facing), Block.UPDATE_ALL);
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
