package fr.thegostsniperfr.arffornia.paths;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The quests' lifecycle; what players do reaches them through the {@link fr.thegostsniperfr.arffornia.trigger.TriggerBus}. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class QuestEvents {
    private QuestEvents() {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        Quests.start(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Quests.tick(event.getServer());
        PathMeeting.tick(event.getServer());
    }
}
