package fr.thegostsniperfr.arffornia.contract;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The contract's lifecycle; what players do reaches it through the {@link fr.thegostsniperfr.arffornia.trigger.TriggerBus}. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class ContractEvents {
    private ContractEvents() {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        Contracts.start(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Contracts.tick(event.getServer());
    }
}
