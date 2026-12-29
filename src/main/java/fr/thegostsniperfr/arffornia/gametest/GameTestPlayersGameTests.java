package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.progression.PlayerRefreshRetries;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.leaveServer;
import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** Nothing on the server holds a player who left: their entity weighs over 2 MB with the pack mods' advancements. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class GameTestPlayersGameTests {
    private GameTestPlayersGameTests() {
    }

    @GameTest(template = "platform", timeoutTicks = 300)
    public static void aPlayerWhoDiedAndLeftDuringAnOutageIsNotRetried(GameTestHelper helper) {
        ServerPlayer beforeDeath = playerOn(helper);
        ProgressionBackends.fake().setUnreachable(beforeDeath.getUUID(), true);
        Progressions.refreshPlayer(beforeDeath);
        helper.assertTrue(PlayerRefreshRetries.isScheduled(beforeDeath.getUUID()), "the failed refresh schedules a retry");

        ServerPlayer respawned = beforeDeath.server.getPlayerList().respawn(beforeDeath, false, Entity.RemovalReason.KILLED);
        leaveServer(respawned);

        helper.runAfterDelay(200, () -> {
            helper.assertFalse(PlayerRefreshRetries.isScheduled(beforeDeath.getUUID()), "a retry still holds the entity from before the death");
            helper.succeed();
        });
    }

    @GameTest(template = "platform", batch = "left_during_tour", timeoutTicks = 200)
    public static void aPlayerWhoLeftTheTourGetsNoLessonAfterwards(GameTestHelper helper) {
        ServerPlayer player = playerOn(helper);
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        leaveServer(player);

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty(), "a tutorial runs for a player who left");
            helper.succeed();
        });
    }

    @GameTest(template = "platform")
    public static void noWelcomeBookWaitsForATestPlayer(GameTestHelper helper) {
        helper.assertTrue(BuiltInRegistries.ITEM.containsKey(GameTestPlayers.WELCOME_BOOK), "the pack mod that gives the book is loaded");
        ServerPlayer player = playerOn(helper);

        boolean isWaiting = !player.server.overworld().getEntities(EntityType.ITEM,
                item -> BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).equals(GameTestPlayers.WELCOME_BOOK)).isEmpty();

        leaveServer(player);
        helper.assertFalse(isWaiting, "a book holds the player who joined");
        helper.succeed();
    }
}
