package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Whoever stands where a phase is about to rise is moved to the nearest spot outside the footprint where it can stand,
 * so nobody is walled in or suffocates. When one of them has nowhere to go the phase waits.
 */
public final class ElevatorClearance {
    /** How far outside the footprint a spot is looked for, and how far above or below the controller. */
    private static final int REACH = 3;

    public record Move(Entity entity, Vec3 to) {
    }

    /** The moves to make before raising; {@code stuck} is someone in the way with nowhere to go, then nothing moves. */
    public record Plan(List<Move> moves, @Nullable Entity stuck) {
        public boolean possible() {
            return stuck == null;
        }
    }

    private ElevatorClearance() {
    }

    public static Plan plan(ServerLevel level, BlockPos controller, Direction facing, List<ElevatorLayout.Cell> cells) {
        List<Move> moves = new ArrayList<>();
        for (Entity entity : inTheWay(level, controller, facing, cells)) {
            Vec3 spot = nearestSpot(level, controller, facing, entity);
            if (spot == null) {
                return new Plan(List.of(), entity);
            }
            moves.add(new Move(entity, spot));
        }
        return new Plan(moves, null);
    }

    public static void apply(Plan plan) {
        for (Move move : plan.moves()) {
            Entity entity = move.entity();
            entity.teleportTo(move.to().x, move.to().y, move.to().z);
            entity.resetFallDistance();
            if (entity instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("chat.arffornia.space_elevator.moved_aside"), true);
            }
        }
    }

    private static Set<Entity> inTheWay(ServerLevel level, BlockPos controller, Direction facing, List<ElevatorLayout.Cell> cells) {
        if (cells.isEmpty()) {
            return Set.of();
        }
        List<VoxelShape> shapes = new ArrayList<>(cells.size());
        AABB around = null;
        for (ElevatorLayout.Cell cell : cells) {
            BlockPos pos = ElevatorLayout.toWorld(controller, facing, cell.local());
            shapes.add(SpaceElevatorPartBlock.of(cell.look()).getCollisionShape(level, pos).move(pos.getX(), pos.getY(), pos.getZ()));
            around = around == null ? new AABB(pos) : around.minmax(new AABB(pos));
        }
        Set<Entity> found = new LinkedHashSet<>();
        for (Entity entity : level.getEntities((Entity) null, around, entity -> !entity.isSpectator() && !(entity instanceof HangingEntity))) {
            VoxelShape body = Shapes.create(entity.getBoundingBox());
            if (shapes.stream().anyMatch(shape -> Shapes.joinIsNotEmpty(shape, body, BooleanOp.AND))) {
                found.add(entity.getRootVehicle());
            }
        }
        return found;
    }

    @Nullable
    private static Vec3 nearestSpot(ServerLevel level, BlockPos controller, Direction facing, Entity entity) {
        List<BlockPos> spots = new ArrayList<>();
        for (int x = -ElevatorLayout.HALF_WIDTH - REACH; x <= ElevatorLayout.HALF_WIDTH + REACH; x++) {
            for (int z = -REACH; z < ElevatorLayout.DEPTH + REACH; z++) {
                if (ElevatorLayout.inFootprint(new BlockPos(x, 0, z))) {
                    continue;
                }
                for (int y = -REACH; y <= REACH; y++) {
                    spots.add(ElevatorLayout.toWorld(controller, facing, new BlockPos(x, y, z)));
                }
            }
        }
        Vec3 from = entity.position();
        spots.sort(Comparator.comparingDouble(spot -> Vec3.atBottomCenterOf(spot).distanceToSqr(from)));
        for (BlockPos spot : spots) {
            Vec3 feet = Vec3.atBottomCenterOf(spot);
            AABB body = entity.getDimensions(entity.getPose()).makeBoundingBox(feet);
            BlockPos below = spot.below();
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                    && level.noCollision(entity, body) && !level.containsAnyLiquid(body)) {
                return feet;
            }
        }
        return null;
    }
}
