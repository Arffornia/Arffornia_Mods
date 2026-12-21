package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.JoinSync;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Which login a join retry belongs to: it goes on after a respawn and ends with the logout. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class JoinSyncGameTests {
    private JoinSyncGameTests() {
    }

    @GameTest(template = "platform")
    public static void joinRetryGoesOnAfterARespawnAndEndsWithTheLogout(GameTestHelper helper) {
        ServerPlayer joined = TutorialPlotGameTests.equipped(helper);
        MinecraftServer server = helper.getLevel().getServer();

        ServerPlayer respawned = server.getPlayerList().respawn(joined, false, Entity.RemovalReason.KILLED);
        helper.assertTrue(JoinSync.isSameLogin(joined), "a respawn is the same login");

        TutorialPlotGameTests.leaveServer(respawned);
        helper.assertTrue(!JoinSync.isSameLogin(joined), "the login ended with the logout");

        ServerPlayer back = TutorialPlotGameTests.join(server, joined.getGameProfile(), helper.getLevel());
        helper.assertTrue(!JoinSync.isSameLogin(joined), "a new login has its own sync");
        helper.assertTrue(JoinSync.isSameLogin(back), "the new login is current");

        TutorialPlotGameTests.leaveServer(back);
        helper.succeed();
    }
}
