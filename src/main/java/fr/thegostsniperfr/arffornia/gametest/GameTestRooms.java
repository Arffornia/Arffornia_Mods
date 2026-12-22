package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.tutorial.PlotAllocator;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Tests share the server's tutorial rooms. A test ends by disconnecting its players, which holds their room for two
 * minutes, and a player who finds every room busy gets an offer that no test answers: which tests got a room was luck.
 * Here a room is free as soon as its players are gone, and a player who waited takes the room offered to them.
 * Tests of the hold and of the offer install their own allocator, which this leaves alone.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
final class GameTestRooms {
    private GameTestRooms() {
    }

    // After TutorialEvents, which starts the allocator on the same event.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onServerStarted(ServerStartedEvent event) {
        if (!(event.getServer() instanceof GameTestServer)) {
            return;
        }
        PlotAllocator.current().orElseThrow().offlineHoldTicks(0);
        Tutorials.addHooks(new TutorialHooks() {
            @Override
            public void roomReady(ServerPlayer player, TutorialDef def, int seconds) {
                PlotAllocator.current().ifPresent(rooms -> rooms.accept(player));
            }
        });
    }
}
