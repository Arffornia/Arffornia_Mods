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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The simplest Create line that feeds a quay: a chest, a funnel, a belt flush with the ground, a funnel on the port, and
 * a creative motor in the ground. For the demo and its GameTest; only called with Create loaded.
 *
 * @param port the quay port
 * @param out  from the port towards the chest
 */
public record QuayLine(BlockPos port, Direction out) {
    public static final int LENGTH = 4, HEIGHT = 2;
    private static final int SPEED = 64;

    /** Where the player puts what the line carries. */
    public BlockPos chest() {
        return port.relative(out, LENGTH + 1);
    }

    private BlockPos belt(int from) {
        return port.relative(out, from).below();
    }

    private BlockPos motor() {
        return belt(LENGTH).relative(out.getClockWise());
    }

    public void build(ServerLevel level) {
        BlockState shaft = block("shaft").setValue(ShaftBlock.AXIS, out.getClockWise().getAxis());
        for (int d = 1; d <= LENGTH + 1; d++) {
            for (int up = 0; up < HEIGHT; up++) {
                level.setBlockAndUpdate(port.relative(out, d).above(up), Blocks.AIR.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(belt(1), shaft);
        level.setBlockAndUpdate(belt(LENGTH), shaft);
        BeltConnectorItem.createBelts(level, belt(LENGTH), belt(1));
        level.setBlockAndUpdate(motor(), block("creative_motor").setValue(CreativeMotorBlock.FACING, out.getCounterClockWise()));
        level.setBlockAndUpdate(chest(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, out));
        funnel(level, port.relative(out), out, false);
        funnel(level, port.relative(out, LENGTH), out.getOpposite(), true);
        turn(level, SPEED);
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", name)).defaultBlockState();
    }

    private static void funnel(ServerLevel level, BlockPos at, Direction facing, boolean pushes) {
        level.setBlockAndUpdate(at, block("andesite_belt_funnel").setValue(BeltFunnelBlock.HORIZONTAL_FACING, facing)
                .setValue(BeltFunnelBlock.SHAPE, BeltFunnelBlock.getShapeForPosition(level, at, facing, pushes)));
    }

    /** A belt's way depends on which side its motor is: turned round when it runs away from the port. */
    public void keepTurning(ServerLevel level) {
        if (level.getBlockEntity(belt(1)) instanceof BeltBlockEntity belt && belt.getSpeed() != 0 && belt.getMovementFacing() == out) {
            turn(level, belt.getSpeed() > 0 ? -SPEED : SPEED);
        }
    }

    private void turn(ServerLevel level, int rpm) {
        if (level.getBlockEntity(motor()) instanceof CreativeMotorBlockEntity motor) {
            motor.getBehaviour(ScrollValueBehaviour.TYPE).setValue(rpm);
        }
    }
}
