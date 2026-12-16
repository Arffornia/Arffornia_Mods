package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** GameTest access to Create blocks; only called by tests that run with Create loaded. */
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
}
