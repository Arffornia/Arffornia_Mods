package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the players of finished tests out of memory. Each one carries the progress of every advancement of the pack
 * mods, over 2 MB, and a run makes about a thousand of them: together they filled the 3 GB heap.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
final class GameTestPlayers {
    static final ResourceLocation WELCOME_BOOK = ResourceLocation.fromNamespaceAndPath("integrateddynamics", "on_the_dynamics_of_integration");

    private static final List<FakePlayer> NEW_FAKES = new ArrayList<>();

    private GameTestPlayers() {
    }

    /** Disconnects a player as the game does: marked as gone first, so nothing planned for them runs afterwards. */
    static void leave(ServerPlayer player) {
        player.disconnect();
        player.server.getPlayerList().remove(player);
    }

    @SubscribeEvent
    static void onServerStarted(ServerStartedEvent event) {
        if (event.getServer() instanceof GameTestServer) {
            NeoForge.EVENT_BUS.addListener(GameTestPlayers::onConstructing);
            NeoForge.EVENT_BUS.addListener(GameTestPlayers::onServerTick);
            NeoForge.EVENT_BUS.addListener(GameTestPlayers::onJoinLevel);
        }
    }

    private static void onConstructing(EntityEvent.EntityConstructing event) {
        if (event.getEntity() instanceof FakePlayer fake) {
            NEW_FAKES.add(fake);
        }
    }

    /** The game never forgets a fake player's advancements, and NeoForge never grants them one. */
    private static void onServerTick(ServerTickEvent.Post event) {
        if (NEW_FAKES.isEmpty()) {
            return;
        }
        ServerAdvancementManager none = new ServerAdvancementManager(event.getServer().registryAccess());
        NEW_FAKES.forEach(fake -> fake.getAdvancements().reload(none));
        NEW_FAKES.clear();
    }

    /** Integrated Dynamics' book flies to each new player, never despawns and holds them until they pick it up: no test does. */
    private static void onJoinLevel(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof ItemEntity item && BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).equals(WELCOME_BOOK)) {
            event.setCanceled(true);
        }
    }
}
