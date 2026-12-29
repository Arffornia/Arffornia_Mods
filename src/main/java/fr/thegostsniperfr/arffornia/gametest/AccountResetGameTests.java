package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackend.ResetScope;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.command.admin.AccountResetCommand;
import fr.thegostsniperfr.arffornia.config.ServerSecretsConfig;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.tutorial.TutorialProgress;
import fr.thegostsniperfr.arffornia.tutorial.TutorialState;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** {@code /arffornia admin reset}: a player back to a first join, only where the server config allows it. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class AccountResetGameTests {
    private static final String ALLOWED = "account_reset_allowed";
    private static final String REFUSED = "account_reset_refused";
    private static final ResourceLocation ADVANCEMENT = ResourceLocation.withDefaultNamespace("story/root");

    private AccountResetGameTests() {
    }

    @BeforeBatch(batch = ALLOWED)
    public static void allow(ServerLevel level) {
        ServerSecretsConfig.setAllowAccountReset(true);
    }

    @AfterBatch(batch = ALLOWED)
    public static void restoreAfterAllowed(ServerLevel level) {
        ServerSecretsConfig.setAllowAccountReset(false);
    }

    @BeforeBatch(batch = REFUSED)
    public static void refuse(ServerLevel level) {
        ServerSecretsConfig.setAllowAccountReset(false);
    }

    private static InMemoryProgressionBackend backend() {
        return ProgressionBackends.fake();
    }

    /** A player with a played account: tutorials, tips, welcome answered, a milestone, a target, stage 2, items and an advancement. */
    private record Played(ServerPlayer player, long progressionId, String milestoneKey) {
    }

    static ServerPlayer joined(GameTestHelper helper, String name) {
        return joined(helper, new GameProfile(UUID.randomUUID(), name));
    }

    static ServerPlayer joined(GameTestHelper helper, GameProfile profile) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static Played played(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        int id = GameTestIds.next();
        ServerPlayer player = joined(helper, "reset" + id);

        String key = "gametest/reset_" + id;
        backend().linkPlayer(player.getUUID(), id).completeMilestone(id, id).completeMilestoneKey(id, key).setOpenStage(id, 2);
        backend().setTargetMilestoneKey(player.getUUID(), key);
        Progressions.store(server, new ProgressionSnapshot(id, Set.of(id), id, false, Set.of(key), 2));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        ProgressionEventOutbox.get(server).add(id, "reset-event-" + id, key + "_pending", 0, null);

        TutorialProgress done = new TutorialProgress(TutorialStatus.COMPLETED, "end", 1, 1, 2, 1, true, true);
        player.setData(ModAttachments.TUTORIALS, new TutorialState(Map.of("arffornia:new_player", done), Optional.empty(), List.of("arffornia:field_guide/one"),
                List.of("arffornia:field_guide/one"), Map.of("factory", false), "tour", 0, 5));
        player.getInventory().add(new ItemStack(Items.DIAMOND, 7));
        AdvancementHolder advancement = server.getAdvancements().get(ADVANCEMENT);
        advancement.value().criteria().keySet().forEach(criterion -> player.getAdvancements().award(advancement, criterion));
        return new Played(player, id, key);
    }

    private static int run(CommandSourceStack source, String command) {
        try {
            return source.getServer().getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            return -1;
        }
    }

    private static boolean hasAdvancement(ServerPlayer player) {
        return player.getAdvancements().getOrStartProgress(player.server.getAdvancements().get(ADVANCEMENT)).isDone();
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void resetClearsTutorialsAndProgressionButKeepsInventoryAndAdvancements(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        CommandSourceStack admin = player.server.createCommandSourceStack();
        String name = player.getGameProfile().getName();

        helper.assertTrue(run(admin, "arffornia admin reset " + name) == 1, "the first run asks for a confirmation");
        helper.assertTrue("tour".equals(player.getData(ModAttachments.TUTORIALS).welcomeChoice()), "nothing is reset before the confirmation");
        helper.assertTrue(run(admin, "arffornia admin reset " + name + " confirm") == 1, "the confirmation runs the reset");

        helper.succeedWhen(() -> {
            TutorialState state = player.getData(ModAttachments.TUTORIALS);
            helper.assertTrue(state.tutorials().isEmpty() && state.tipsSeen().isEmpty() && state.tipsLog().isEmpty() && state.tipCategories().isEmpty(),
                    "tutorials, tips and tip switches are cleared");
            helper.assertTrue(state.welcomeChoice().isEmpty() && state.chipUntil() == 0, "the welcome card shows again on the next join");
            helper.assertTrue(!backend().isCompleted(played.progressionId(), played.milestoneKey()), "the website forgot the milestone");
            helper.assertTrue(backend().targetKeyOf(player.getUUID()) == null, "the website forgot the target");
            helper.assertTrue(ProgressionEventOutbox.get(player.server).pendingKeys(played.progressionId()).isEmpty(), "no pending event completes a milestone again");
            ProgressionSnapshot snapshot = Progressions.find(player.server, played.progressionId()).orElseThrow();
            helper.assertTrue(snapshot.completedKeys().isEmpty() && snapshot.completedMilestones().isEmpty() && snapshot.currentMilestoneId() == null,
                    "the game sees no milestone and no target, got " + snapshot);
            helper.assertTrue(snapshot.openStage() == 1, "back to stage 1, got " + snapshot.openStage());
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 7, "the inventory is kept");
            helper.assertTrue(hasAdvancement(player), "vanilla advancements are kept");
            helper.assertTrue(backend().resetScopesOf(player.getUUID()).equals(List.of(ResetScope.ALL)), "the website resets progression and paths");
            player.server.getPlayerList().remove(player);
        });
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void theAllScopeIsTheSameFullReset(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        CommandSourceStack admin = player.server.createCommandSourceStack();
        String name = player.getGameProfile().getName();

        run(admin, "arffornia admin reset " + name + " all");
        int confirmed = run(admin, "arffornia admin reset " + name + " all confirm");

        helper.succeedWhen(() -> {
            helper.assertTrue(confirmed == 1, "the confirmation runs the reset");
            helper.assertTrue(backend().resetScopesOf(player.getUUID()).equals(List.of(ResetScope.ALL)), "the website was asked for everything");
            helper.assertTrue(player.getData(ModAttachments.TUTORIALS).welcomeChoice().isEmpty(), "the tutorials are reset");
            player.server.getPlayerList().remove(player);
        });
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void thePathsScopeResetsOnlyThePathsAndKeepsTutorialsAndProgression(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        CommandSourceStack admin = player.server.createCommandSourceStack();
        String name = player.getGameProfile().getName();

        helper.assertTrue(run(admin, "arffornia admin reset " + name + " paths") == 1, "the first run asks for a confirmation");
        int confirmed = run(admin, "arffornia admin reset " + name + " paths confirm");

        helper.succeedWhen(() -> {
            helper.assertTrue(confirmed == 1, "the confirmation runs the reset");
            helper.assertTrue(backend().resetScopesOf(player.getUUID()).equals(List.of(ResetScope.PATHS)), "the website was asked for the paths only");
            helper.assertTrue("tour".equals(player.getData(ModAttachments.TUTORIALS).welcomeChoice()), "the tutorials are kept");
            helper.assertTrue(backend().isCompleted(played.progressionId(), played.milestoneKey()), "the team progression is kept");
            helper.assertTrue(ProgressionEventOutbox.get(player.server).pendingKeys(played.progressionId()).contains(played.milestoneKey() + "_pending"),
                    "pending progression events are kept");
            player.server.getPlayerList().remove(player);
        });
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void aConfirmationForAnotherScopeIsRefused(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        CommandSourceStack admin = player.server.createCommandSourceStack();
        String name = player.getGameProfile().getName();

        run(admin, "arffornia admin reset " + name + " paths");
        int confirmed = run(admin, "arffornia admin reset " + name + " confirm");
        boolean untouched = backend().resetScopesOf(player.getUUID()).isEmpty() && "tour".equals(player.getData(ModAttachments.TUTORIALS).welcomeChoice());
        int pathsConfirmed = run(admin, "arffornia admin reset " + name + " paths confirm");

        helper.succeedWhen(() -> {
            helper.assertTrue(confirmed == 0, "a paths request is not a confirmation of the full reset");
            helper.assertTrue(untouched, "the wrong confirmation reset nothing");
            helper.assertTrue(pathsConfirmed == 1, "the paths request still waits for its own confirmation");
            helper.assertTrue(backend().resetScopesOf(player.getUUID()).equals(List.of(ResetScope.PATHS)), "only the paths were reset");
            player.server.getPlayerList().remove(player);
        });
    }

    @GameTest(template = "platform", batch = REFUSED)
    public static void thePathsScopeIsRefusedWhenTheServerConfigIsOff(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        CommandSourceStack admin = player.server.createCommandSourceStack();
        String name = player.getGameProfile().getName();

        int asked = run(admin, "arffornia admin reset " + name + " paths");
        int confirmed = run(admin, "arffornia admin reset " + name + " paths confirm");

        helper.assertTrue(asked == 0 && confirmed == 0, "both runs are refused, got " + asked + " and " + confirmed);
        helper.assertTrue(backend().resetScopesOf(player.getUUID()).isEmpty(), "the website was not asked");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void aFailedPathsResetReportsFailure(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        backend().setUnreachable(player.getUUID(), true);

        var outcome = AccountResetCommand.resetPaths(player);

        helper.succeedWhen(() -> {
            helper.assertTrue(outcome.isDone() && !outcome.join(), "the website did not reset the paths");
            helper.assertTrue(backend().resetScopesOf(player.getUUID()).isEmpty(), "no reset was recorded");
            backend().setUnreachable(player.getUUID(), false);
            player.server.getPlayerList().remove(player);
        });
    }

    @GameTest(template = "platform", batch = ALLOWED, timeoutTicks = 400)
    public static void aPlayerResetDuringTheTourGoesHomeWithTheirItemsAndNoTutorialRunning(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        Tutorials.begin(player, TutorialUi.NEW_PLAYER, "test");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.plot() != null).orElse(false), "in the tour's plot"))
                .thenExecute(() -> AccountResetCommand.reset(player))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty(), "no tutorial runs after the reset, got "
                            + Tutorials.sessionOf(player.getUUID()).map(s -> s.def().id().toString()).orElse("-"));
                    helper.assertTrue(player.getData(ModAttachments.TUTORIALS).tutorials().isEmpty(), "no tutorial progress");
                    helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 7, "the plot gave the inventory back");
                    player.server.getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void aFailedWebsiteResetKeepsThePendingEvents(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        backend().setUnreachable(player.getUUID(), true).setUnreachable(played.progressionId(), true);

        var outcome = AccountResetCommand.reset(player);

        helper.succeedWhen(() -> {
            helper.assertTrue(outcome.isDone() && !outcome.join(), "the website did not reset");
            helper.assertTrue(ProgressionEventOutbox.get(player.server).pendingKeys(played.progressionId()).contains(played.milestoneKey() + "_pending"),
                    "the pending event is still waiting for the website");
            backend().setUnreachable(player.getUUID(), false).setUnreachable(played.progressionId(), false);
            player.server.getPlayerList().remove(player);
        });
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void aConfirmationWithoutARequestIsRefused(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();

        int result = run(player.server.createCommandSourceStack(), "arffornia admin reset " + player.getGameProfile().getName() + " confirm");

        helper.assertTrue(result == 0, "a confirmation needs a request first");
        helper.assertTrue(backend().isCompleted(played.progressionId(), played.milestoneKey()), "nothing was reset");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = REFUSED)
    public static void theCommandIsRefusedWhenTheServerConfigIsOff(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        CommandSourceStack admin = player.server.createCommandSourceStack();
        String name = player.getGameProfile().getName();

        int asked = run(admin, "arffornia admin reset " + name);
        int confirmed = run(admin, "arffornia admin reset " + name + " confirm");

        helper.assertTrue(asked == 0 && confirmed == 0, "both runs are refused, got " + asked + " and " + confirmed);
        helper.assertTrue("tour".equals(player.getData(ModAttachments.TUTORIALS).welcomeChoice()), "the tutorials are untouched");
        helper.assertTrue(backend().isCompleted(played.progressionId(), played.milestoneKey()), "the progression is untouched");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void aPlayerWithoutThePermissionCannotRunIt(GameTestHelper helper) {
        Played played = played(helper);
        ServerPlayer player = played.player();
        String command = "arffornia admin reset " + player.getGameProfile().getName();

        int asOp = run(player.server.createCommandSourceStack(), command);
        int asPlayer = run(player.createCommandSourceStack(), command);

        helper.assertTrue(asOp == 1, "the command exists for an op");
        helper.assertTrue(asPlayer < 0, "a player who is not op 3 does not see it");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform", batch = ALLOWED)
    public static void aConfirmationNamingAnotherPlayerIsRefused(GameTestHelper helper) {
        Played first = played(helper);
        Played second = played(helper);
        CommandSourceStack admin = first.player().server.createCommandSourceStack();

        run(admin, "arffornia admin reset " + first.player().getGameProfile().getName());
        int confirmed = run(admin, "arffornia admin reset " + second.player().getGameProfile().getName() + " confirm");

        helper.assertTrue(confirmed == 0, "the confirmation must name the requested player");
        helper.assertTrue(backend().isCompleted(second.progressionId(), second.milestoneKey()), "the other player is untouched");
        first.player().server.getPlayerList().remove(first.player());
        second.player().server.getPlayerList().remove(second.player());
        helper.succeed();
    }
}
