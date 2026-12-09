package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Creative players break blocks without mining them, so a part of a standing Elevator is refused here, where the
 * break event fires for every game mode.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class ElevatorPartGuard {
    private ElevatorPartGuard() {
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof Level level) || !SpaceElevatorPartBlock.isHeld(level, event.getPos(), event.getState())) {
            return;
        }
        event.setCanceled(true);
        SpaceElevatorPartBlock.controllerOf(level, event.getPos()).ifPresent(controller -> {
            BlockPos at = controller.getBlockPos();
            event.getPlayer().displayClientMessage(Component.translatable("chat.arffornia.space_elevator.part_held",
                    at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.YELLOW), true);
        });
    }
}
