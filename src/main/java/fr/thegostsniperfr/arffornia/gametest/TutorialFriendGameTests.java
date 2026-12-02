package fr.thegostsniperfr.arffornia.gametest;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsJoin;
import fr.thegostsniperfr.arffornia.tutorial.TutorialFriends;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;

/** Spec 023 work item 9 with the real FTB Teams: request, accept, then one teleport to the friend. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialFriendGameTests {
    private TutorialFriendGameTests() {
    }

    /** FTB Teams knows players from their login; fake players never log in. */
    private static FakePlayer known(GameTestHelper helper, String name, BlockPos at) {
        FakePlayer player = TutorialEngineGameTests.player(helper, name);
        BlockPos pos = helper.absolutePos(at);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedIn(player, player.getUUID(), name);
        return player;
    }

    private static void forget(GameTestHelper helper, FakePlayer... players) {
        for (FakePlayer player : players) {
            TutorialFriends.forget(player.getUUID());
        }
    }

    @GameTest(template = "platform")
    public static void anAcceptedRequestPutsBothInOneTeamAndOffersOneTeleport(GameTestHelper helper) {
        FakePlayer asker = known(helper, "asker", new BlockPos(1, 2, 1));
        FakePlayer friend = known(helper, "friend", new BlockPos(3, 2, 3));

        TutorialFriends.Asked asked = TutorialFriends.ask(asker, Optional.of(friend));
        boolean joined = TutorialFriends.answer(friend, Optional.of(asker), true);
        boolean first = TutorialFriends.teleport(asker, Optional.of(friend));
        asker.moveTo(helper.absolutePos(new BlockPos(1, 2, 1)).getCenter());
        boolean second = TutorialFriends.teleport(asker, Optional.of(friend));

        forget(helper, asker, friend);
        helper.assertTrue(asked == TutorialFriends.Asked.SENT, "request sent, got " + asked);
        helper.assertTrue(joined && FTBTeamsJoin.together(asker, friend), "same party team");
        helper.assertTrue(first, "the first teleport is allowed");
        helper.assertTrue(!second, "only one teleport");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aDeclinedRequestJoinsNothingAndOffersNoTeleport(GameTestHelper helper) {
        FakePlayer asker = known(helper, "hopeful", new BlockPos(1, 2, 1));
        FakePlayer friend = known(helper, "busy", new BlockPos(3, 2, 3));

        TutorialFriends.ask(asker, Optional.of(friend));
        boolean joined = TutorialFriends.answer(friend, Optional.of(asker), false);
        boolean teleported = TutorialFriends.teleport(asker, Optional.of(friend));

        forget(helper, asker, friend);
        helper.assertTrue(!joined && !FTBTeamsJoin.together(asker, friend), "not in one team");
        helper.assertTrue(!teleported, "no teleport");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void anAnswerWithoutARequestIsIgnored(GameTestHelper helper) {
        FakePlayer asker = known(helper, "nobody_asked", new BlockPos(1, 2, 1));
        FakePlayer friend = known(helper, "forger2", new BlockPos(3, 2, 3));

        boolean joined = TutorialFriends.answer(friend, Optional.of(asker), true);

        forget(helper, asker, friend);
        helper.assertTrue(!joined && !FTBTeamsJoin.together(asker, friend), "no team without a request");
        helper.succeed();
    }
}
