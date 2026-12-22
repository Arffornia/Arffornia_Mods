package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * GameTest access to Create blocks; only called by tests that run with Create loaded. Every GameTest class is loaded
 * without Create too, by {@code make perf}: none may name a Create type.
 */
public final class CreateTestSupport {
    private CreateTestSupport() {
    }

    /** Sets the speed of the creative motor at {@code pos} (absolute), as a player scrolling its value would. */
    public static void setMotorSpeed(ServerLevel level, BlockPos pos, int rpm) {
        if (!(level.getBlockEntity(pos) instanceof CreativeMotorBlockEntity motor)) {
            throw new IllegalStateException("no creative motor at " + pos);
        }
        motor.getBehaviour(ScrollValueBehaviour.TYPE).setValue(rpm);
    }

    public static Block kineticPort() {
        return CreateCompat.KINETIC_INPUT_PORT.get();
    }

    public static Direction kineticFront(BlockState state) {
        return KineticInputPortBlock.front(state);
    }

    public static BlockState kineticPort(Direction front) {
        return KineticInputPortBlock.withFront(kineticPort().defaultBlockState(), front);
    }

    public static Direction.Axis shaftAxis(BlockState state) {
        return ((KineticInputPortBlock) state.getBlock()).getRotationAxis(state);
    }

    public static BlockState wrenched(BlockState state, Direction face) {
        return ((KineticInputPortBlock) state.getBlock()).getRotatedBlockState(state, face);
    }
}
