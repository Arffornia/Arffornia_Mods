package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The earth that levels the ground under a new launch site. */
final class SiteGround {
    private SiteGround() {
    }

    /** Whoever stands in a hollow goes up with the ground: the cells over the fill are free, the site check saw them. */
    static void fill(ServerLevel level, ElevatorSite.Spot spot) {
        List<BlockPos> hollows = spot.check().fill();
        if (hollows.isEmpty()) {
            return;
        }
        Set<BlockPos> cells = new HashSet<>(hollows);
        AABB around = hollows.stream().map(AABB::new).reduce(AABB::minmax).orElseThrow();
        List<Entity> standing = level.getEntities((Entity) null, around, entity -> (entity instanceof LivingEntity || entity instanceof VehicleEntity)
                && !entity.isSpectator() && !entity.isPassenger() && BlockPos.betweenClosedStream(entity.getBoundingBox()).anyMatch(cells::contains));
        standing.forEach(entity -> entity.teleportTo(entity.getX(), spot.controller().getY(), entity.getZ()));
        hollows.forEach(hollow -> level.setBlockAndUpdate(hollow, Blocks.DIRT.defaultBlockState()));
    }
}
