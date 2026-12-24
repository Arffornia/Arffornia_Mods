package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A Create line that feeds a quay: a chest whose funnel fills a belt, which drops its items on a second belt sunk in the
 * ground, whose funnel pushes them into the port. Two belts because a funnel only empties the belt under it, and the
 * port stands on the ground. For the demo and its GameTest; only called with Create loaded.
 *
 * @param port  the quay port
 * @param out   from the port towards the chest
 * @param drive the side of the upper belt its creative motor is on
 */
public record QuayLine(BlockPos port, Direction out, Direction drive) {
    private static final int CHEST_AT = 5, SPEED = 64;

    /** Where the player puts what the line carries. */
    public BlockPos chest() {
        return at(CHEST_AT).above();
    }

    /** Every place the line needs above the ground. */
    public List<BlockPos> cells() {
        return List.of(at(1), at(2), at(3), at(4), at(4).above(), at(CHEST_AT), chest(), at(4).relative(drive));
    }

    private BlockPos at(int distance) {
        return port.relative(out, distance);
    }

    public void build(ServerLevel level) {
        cells().forEach(cell -> level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState()));
        belt(level, at(1).below(), at(2).below());
        belt(level, at(3), at(4));
        level.setBlockAndUpdate(at(CHEST_AT), block("andesite_casing"));
        level.setBlockAndUpdate(chest(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, out));
        funnel(level, at(4).above(), out.getOpposite(), true);
        funnel(level, at(1), out, false);
    }

    /** Takes the line away with what it carries, for a site that was moved. */
    public void remove(ServerLevel level) {
        empty(level);
        BlockState ground = level.getBlockState(at(CHEST_AT).below());
        cells().stream().filter(cell -> isOfTheLine(level, cell)).forEach(cell -> level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState()));
        Stream.of(at(1).below(), at(2).below(), at(2).below().relative(drive)).filter(sunk -> isOfTheLine(level, sunk)).forEach(sunk -> level.setBlockAndUpdate(sunk, ground));
        level.getEntitiesOfClass(ItemEntity.class, AABB.encapsulatingFullBlocks(at(1).below(), at(CHEST_AT).above()).inflate(1)).forEach(ItemEntity::discard);
    }

    /** The site may stand by now where the line was. */
    private static boolean isOfTheLine(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.CHEST) || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("create");
    }

    private void belt(ServerLevel level, BlockPos end, BlockPos start) {
        BlockState shaft = block("shaft").setValue(ShaftBlock.AXIS, drive.getAxis());
        level.setBlockAndUpdate(end, shaft);
        level.setBlockAndUpdate(start, shaft);
        BeltConnectorItem.createBelts(level, start, end);
        level.setBlockAndUpdate(start.relative(drive), block("creative_motor").setValue(CreativeMotorBlock.FACING, drive.getOpposite()));
        motor(level, start).ifPresent(rpm -> rpm.setValue(SPEED));
    }

    private static void funnel(ServerLevel level, BlockPos at, Direction facing, boolean pushes) {
        level.setBlockAndUpdate(at, block("andesite_belt_funnel").setValue(BeltFunnelBlock.HORIZONTAL_FACING, facing)
                .setValue(BeltFunnelBlock.SHAPE, BeltFunnelBlock.getShapeForPosition(level, at, facing, pushes)));
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", name)).defaultBlockState();
    }

    /** A belt's way depends on which side its motor is: turned round when it runs away from the port. */
    public void keepTurning(ServerLevel level) {
        for (BlockPos start : List.of(at(2).below(), at(4))) {
            if (level.getBlockEntity(start) instanceof BeltBlockEntity belt && belt.getSpeed() != 0 && belt.getMovementFacing() == out) {
                motor(level, start).ifPresent(rpm -> rpm.setValue(-rpm.getValue()));
            }
        }
    }

    /**
     * Takes away what the line carries: the quay refuses what no goal asks for, and it would block the rest. Once the lower
     * belt is full the upper one drops its items, which wait on the ground for room.
     */
    public void empty(ServerLevel level) {
        if (level.getBlockEntity(chest()) instanceof ChestBlockEntity chest) {
            chest.clearContent();
        }
        for (BlockPos start : List.of(at(2).below(), at(4))) {
            if (level.getBlockEntity(start) instanceof BeltBlockEntity belt && belt.getControllerBE() != null && belt.getInventory() != null) {
                // What a funnel has just put on the belt only joins its items on the next tick.
                belt.getInventory().tick();
                belt.getInventory().getTransportedItems().clear();
                belt.getControllerBE().notifyUpdate();
            }
        }
        level.getEntitiesOfClass(ItemEntity.class, AABB.encapsulatingFullBlocks(at(1).below(), at(4).above()).inflate(1)).forEach(ItemEntity::discard);
    }

    private Optional<ScrollValueBehaviour> motor(ServerLevel level, BlockPos start) {
        return level.getBlockEntity(start.relative(drive)) instanceof CreativeMotorBlockEntity motor ? Optional.of(motor.getBehaviour(ScrollValueBehaviour.TYPE)) : Optional.empty();
    }

    /** What the line is doing, for a test that fails. */
    public String describe(ServerLevel level) {
        StringBuilder text = new StringBuilder("line " + out + " drive " + drive);
        for (BlockPos start : List.of(at(2).below(), at(4))) {
            text.append(level.getBlockEntity(start) instanceof BeltBlockEntity belt ? " belt " + belt.getSpeed() + " to " + belt.getMovementFacing()
                    + (belt.getInventory() == null ? "" : " with " + belt.getInventory().getTransportedItems().stream().map(item -> item.stack).toList()) : " no belt");
        }
        text.append(", ").append(level.getBlockState(at(1))).append(", ").append(level.getBlockState(at(4).above()));
        return text + ", dropped " + level.getEntitiesOfClass(ItemEntity.class, new AABB(port).inflate(8)).stream().map(ItemEntity::getItem).toList();
    }
}
