package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import fr.thegostsniperfr.arffornia.multiblock.FormsInPlace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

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

    /** What {@code block} asks for or gives, in stress units, at {@code rpm}. */
    public static double impact(Block block, int rpm) {
        return BlockStressValues.getImpact(block) * rpm;
    }

    public static double capacity(Block block, int rpm) {
        return BlockStressValues.getCapacity(block) * rpm;
    }

    public static Block kineticPort() {
        return CreateCompat.KINETIC_INPUT_PORT.get();
    }

    public static Direction kineticFront(BlockState state) {
        return KineticInputPortBlock.front(state);
    }

    public static BlockState kineticPort(Direction front) {
        return KineticInputPortBlock.withFront(kineticPort().defaultBlockState(), front).setValue(KineticInputPortBlock.EVERY_SIDE, false);
    }

    public static Direction.Axis shaftAxis(BlockState state) {
        return ((KineticInputPortBlock) state.getBlock()).getRotationAxis(state);
    }

    public static void sneakWithCreatesWrench(Player player, BlockPos pos) {
        ItemStack wrench = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "wrench")));
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        player.setShiftKeyDown(true);
        wrench.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false)));
    }

    /** How many times a kinetic port sends itself to the clients during {@code change}. */
    public static int updatesSent(ServerLevel level, BlockPos pos, Consumer<FormsInPlace> change) {
        AtomicInteger sent = new AtomicInteger();
        KineticInputPortBlockEntity port = new KineticInputPortBlockEntity(pos, kineticPort().defaultBlockState()) {
            @Override
            public void sendData() {
                sent.incrementAndGet();
            }
        };
        port.setLevel(level);
        change.accept(port);
        return sent.get();
    }

    public static BlockState wrenched(BlockState state, Direction face) {
        return ((KineticInputPortBlock) state.getBlock()).getRotatedBlockState(state, face);
    }
}
