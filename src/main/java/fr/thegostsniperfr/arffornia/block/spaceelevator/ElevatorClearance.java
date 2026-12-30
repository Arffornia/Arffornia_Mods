package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
 * Whoever stands where a phase is about to rise is moved, with its riders, to the nearest safe spot outside the
 * footprint, so nobody is walled in or suffocates. When one of them has nowhere to go the phase waits. Living entities
 * and vehicles count; items and orbs are pushed out of blocks by vanilla. A water animal (fish, squid, dolphin) goes
 * to the nearest water instead; a wild one with no water to go to is removed rather than blocking the build, a named,
 * bucketed or persistent one blocks it. Everything else goes to dry land only.
 */
public final class ElevatorClearance {
    /** How far outside the footprint a spot is looked for, and how far above or below the controller. */
    private static final int REACH = 3;

    /** {@code to} is null for a water animal with no water to go to: it is removed. */
    public record Move(Entity entity, @Nullable Vec3 to) {
    }

    /** The moves to make before raising; {@code stuck} is someone in the way with nowhere to go, then a phase waits. */
    public record Plan(List<Move> moves, @Nullable Entity stuck) {
        public boolean possible() {
            return stuck == null;
        }
    }

    private ElevatorClearance() {
    }

    public static Plan plan(ServerLevel level, BlockPos controller, Direction facing, int siteLevel, List<ElevatorLayout.Cell> cells) {
        BoundingBox site = ElevatorLayout.footprint(controller, facing, siteLevel);
        AABB footprint = AABB.of(site);
        List<Move> moves = new ArrayList<>();
        Entity stuck = null;
        for (Entity entity : inTheWay(level, controller, facing, cells)) {
            Vec3 spot = nearestSpot(level, site, footprint, entity);
            if (spot == null && !(entity instanceof WaterAnimal fish && !kept(fish))) {
                stuck = stuck == null ? entity : stuck;
                continue;
            }
            moves.add(new Move(entity, spot));
        }
        return new Plan(moves, stuck);
    }

    /** Moves them; returns the players among them, who are to be told. */
    public static Set<ServerPlayer> apply(Plan plan) {
        Set<ServerPlayer> players = new LinkedHashSet<>();
        for (Move move : plan.moves()) {
            Entity entity = move.entity();
            if (move.to() == null) {
                entity.discard();
                continue;
            }
            entity.teleportTo(move.to().x, move.to().y, move.to().z);
            for (Entity moved : entity.getSelfAndPassengers().toList()) {
                moved.resetFallDistance();
                if (moved instanceof ServerPlayer player) {
                    players.add(player);
                }
            }
        }
        return players;
    }

    private static Set<Entity> inTheWay(ServerLevel level, BlockPos controller, Direction facing, List<ElevatorLayout.Cell> cells) {
        if (cells.isEmpty()) {
            return Set.of();
        }
        List<VoxelShape> shapes = new ArrayList<>(cells.size());
        AABB around = null;
        for (ElevatorLayout.Cell cell : cells) {
            BlockPos pos = ElevatorLayout.toWorld(controller, facing, cell.local());
            if (!cell.isPart()) {
                continue;
            }
            shapes.add(SpaceElevatorPartBlock.of(cell, facing).getCollisionShape(level, pos).move(pos.getX(), pos.getY(), pos.getZ()));
            around = around == null ? new AABB(pos) : around.minmax(new AABB(pos));
        }
        Set<Entity> found = new LinkedHashSet<>();
        for (Entity entity : level.getEntities((Entity) null, around, entity -> (entity instanceof LivingEntity || entity instanceof VehicleEntity) && !entity.isSpectator())) {
            VoxelShape body = Shapes.create(entity.getBoundingBox());
            if (shapes.stream().anyMatch(shape -> Shapes.joinIsNotEmpty(shape, body, BooleanOp.AND))) {
                found.add(entity.getRootVehicle());
            }
        }
        return found;
    }

    @Nullable
    private static Vec3 nearestSpot(ServerLevel level, BoundingBox site, AABB footprint, Entity entity) {
        boolean aquatic = entity instanceof WaterAnimal;
        List<BlockPos> spots = new ArrayList<>();
        for (int x = site.minX() - REACH; x <= site.maxX() + REACH; x++) {
            for (int z = site.minZ() - REACH; z <= site.maxZ() + REACH; z++) {
                if (x >= site.minX() && x <= site.maxX() && z >= site.minZ() && z <= site.maxZ()) {
                    continue;
                }
                for (int y = -REACH; y <= REACH; y++) {
                    spots.add(new BlockPos(x, site.minY() + y, z));
                }
            }
        }
        Vec3 from = entity.position();
        spots.sort(Comparator.comparingDouble(spot -> Vec3.atBottomCenterOf(spot).distanceToSqr(from)));
        for (BlockPos spot : spots) {
            Vec3 feet = Vec3.atBottomCenterOf(spot);
            if (aquatic ? inWater(level, entity, feet, footprint) : standsSafely(level, entity, feet, footprint)) {
                return feet;
            }
        }
        return null;
    }

    /** The entity and every rider, moved to {@code feet}, are clear of the footprint, blocks, liquids and hazards. */
    private static boolean standsSafely(ServerLevel level, Entity root, Vec3 feet, AABB footprint) {
        BlockPos below = BlockPos.containing(feet).below();
        BlockState floor = level.getBlockState(below);
        if (floor.getCollisionShape(level, below).isEmpty() || hurts(floor)) {
            return false;
        }
        Vec3 shift = feet.subtract(root.position());
        for (Entity part : root.getSelfAndPassengers().toList()) {
            AABB body = part.getBoundingBox().move(shift);
            if (body.intersects(footprint) || !level.noCollision(part, body) || level.containsAnyLiquid(body)
                    || level.getBlockStates(body).anyMatch(ElevatorClearance::hurts)) {
                return false;
            }
        }
        return true;
    }

    private static boolean inWater(ServerLevel level, Entity root, Vec3 feet, AABB footprint) {
        Vec3 shift = feet.subtract(root.position());
        for (Entity part : root.getSelfAndPassengers().toList()) {
            AABB body = part.getBoundingBox().move(shift);
            if (body.intersects(footprint) || !level.noCollision(part, body)
                    || !level.getBlockStates(body).allMatch(state -> state.getFluidState().is(FluidTags.WATER))) {
                return false;
            }
        }
        return true;
    }

    private static boolean kept(WaterAnimal fish) {
        return fish.hasCustomName() || fish.isPersistenceRequired() || fish instanceof Bucketable bucketable && bucketable.fromBucket();
    }

    private static boolean hurts(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POWDER_SNOW);
    }
}
