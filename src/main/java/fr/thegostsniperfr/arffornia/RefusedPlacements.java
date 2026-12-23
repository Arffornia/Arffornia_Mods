package fr.thegostsniperfr.arffornia;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * The client places a block and takes it off the stack before the server answers. When a protection refuses, the game
 * puts the world right but never resends the stack, so the item looks lost until something else updates that slot.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class RefusedPlacements {
    private RefusedPlacements() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
            player.inventoryMenu.sendAllDataToRemote();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onUseOnBlock(PlayerInteractEvent.RightClickBlock event) {
        boolean isRefused = event.isCanceled() || event.getUseItem() == TriState.FALSE;
        if (isRefused && event.getEntity() instanceof ServerPlayer player && event.getItemStack().getItem() instanceof BlockItem) {
            player.inventoryMenu.sendAllDataToRemote();
        }
    }
}
