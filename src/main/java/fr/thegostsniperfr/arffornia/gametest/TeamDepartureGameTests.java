package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend.TeamSync;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsEventHandler;
import fr.thegostsniperfr.arffornia.compat.ftbteams.TeamDepartures;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.ProgressionStore;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** What the website learns when players leave a team while it does not answer, with the real FTB Teams. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TeamDepartureGameTests {
    private TeamDepartureGameTests() {
    }

    private static InMemoryProgressionBackend fake() {
        return ProgressionBackends.fake();
    }

    private static PartyTeam partyOf(ServerPlayer player) {
        return (PartyTeam) FTBTeamsAPI.api().getManager().getTeamForPlayer(player).orElseThrow();
    }

    private static List<TeamSync> departures(UUID player) {
        return fake().teamSyncs(player).stream().filter(sync -> sync.team() == null).toList();
    }

    @GameTest(template = "platform", timeoutTicks = 400)
    public static void aPlayerRemovedWhileOfflineDuringAnOutageIsAnnouncedLaterWithTheTimeTheyWereRemoved(GameTestHelper helper) throws CommandSyntaxException {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        ServerPlayer friend = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        UUID friendId = friend.getUUID();
        StageKeyGameTests.party(owner, friend);
        StageKeyGameTests.leave(friend);
        fake().setUnreachable(friendId, true);

        long before = System.currentTimeMillis();
        partyOf(owner).kick(owner.createCommandSourceStack(), List.of(friend.getGameProfile()));
        long after = System.currentTimeMillis();
        StageKeyGameTests.leave(owner);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(departures(friendId).isEmpty(), "the website does not answer yet");
            fake().setUnreachable(friendId, false);
        });
        helper.succeedWhen(() -> {
            List<TeamSync> sent = departures(friendId);
            helper.assertFalse(sent.isEmpty(), "the departure is sent once the website answers");
            helper.assertTrue(sent.getFirst().observedAt() >= before && sent.getFirst().observedAt() <= after, "first sent with the time of the removal, got " + sent + " for " + before);
            helper.assertTrue(TeamDepartures.get(server).oldestOf(friendId).isEmpty(), "a confirmed departure is not kept");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 400)
    public static void aFailedDepartureIsSentBeforeThePlayersCurrentTeam(GameTestHelper helper) throws CommandSyntaxException {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        ServerPlayer friend = StageKeyGameTests.newPlayer(helper, GameTestIds.next());
        UUID friendId = friend.getUUID();
        StageKeyGameTests.party(owner, friend);
        int already = fake().teamSyncs(friendId).size();
        fake().setUnreachable(friendId, true);
        partyOf(owner).kick(owner.createCommandSourceStack(), List.of(friend.getGameProfile()));
        long left = System.currentTimeMillis();

        helper.runAfterDelay(20, () -> {
            fake().setUnreachable(friendId, false);
            FTBTeamsEventHandler.syncCurrentTeam(server, friendId);
        });
        helper.runAfterDelay(30, () -> {
            List<TeamSync> sent = fake().teamSyncs(friendId).subList(already, fake().teamSyncs(friendId).size());
            StageKeyGameTests.leave(owner);
            StageKeyGameTests.leave(friend);
            helper.assertTrue(sent.size() >= 2 && sent.get(0).observedAt() <= left && sent.get(1).observedAt() > left,
                    "the departure with its own time, then the current state, got " + sent + " for " + left);
            helper.succeed();
        });
    }

    @GameTest(template = "platform")
    public static void pendingDeparturesSurviveARestart(GameTestHelper helper) {
        UUID player = UUID.randomUUID();
        TeamDepartures departures = new TeamDepartures();
        departures.add(new TeamDepartures.Departure(player, 42));
        departures.add(new TeamDepartures.Departure(player, 43));

        TeamDepartures loaded = TeamDepartures.load(departures.save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());

        helper.assertTrue(loaded.oldestOf(player).map(TeamDepartures.Departure::at).orElse(0L) == 42, "the oldest comes first after a restart");
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void elevatorsOfAProgressionJoinedToAnotherOneAreListedUnderTheOneThatIsKept(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long alone = GameTestIds.next();
        long team = GameTestIds.next();
        fake().createProgression(alone).createProgression(team);
        Progressions.store(server, new ProgressionSnapshot(alone, Set.of(), null, false));
        GlobalPos site = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(BlockPos.ZERO));
        PlacedElevators.get(server).add(alone, site);

        fake().mergeProgressions(alone, team);
        Progressions.refreshProgression(server, alone);

        helper.succeedWhen(() -> {
            helper.assertTrue(ProgressionStore.get(server).keptFor(alone) == team, "the server knows which progression is kept");
            helper.assertTrue(PlacedElevators.get(server).has(team) && !PlacedElevators.get(server).has(alone), "the site moved with it");
            helper.assertTrue(Progressions.isServing(server, team), "the kept progression is known");
            PlacedElevators.get(server).remove(site);
        });
    }
}
