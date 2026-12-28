package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.tutorial.gate.TutorialGateBlockEntity;
import fr.thegostsniperfr.arffornia.util.Permissions;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.server.permission.PermissionAPI;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Spec 023 commands, permission defaults and the tutorial gate, run as a real player would. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialCommandGameTests {
    private static final AtomicInteger IDS = new AtomicInteger();

    private TutorialCommandGameTests() {
    }

    static ServerPlayer player(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "cmd" + IDS.getAndIncrement()), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static int run(ServerPlayer player, String command) {
        return runAs(player.server, player.createCommandSourceStack(), command);
    }

    private static int runAs(MinecraftServer server, net.minecraft.commands.CommandSourceStack source, String command) {
        try {
            return server.getCommands().getDispatcher().execute(command, source);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return -1;
        }
    }

    private static TutorialDef world(String id) {
        return TutorialEngineGameTests.register(id, """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Command"}, "minutes": 1, "space": {"type": "world"},
                 "steps": [
                   {"id": "one", "objective": {"en": "One"}, "complete_when": {"trigger": "confirm"}, "solution": [{"type": "client_report", "trigger": "confirm"}]},
                   {"id": "two", "objective": {"en": "Two"}, "complete_when": {"trigger": "confirm"}, "solution": [{"type": "client_report", "trigger": "confirm"}]}
                 ]}
                """);
    }

    @GameTest(template = "platform")
    public static void playersMayPlayAndInviteButNotAdministerByDefault(GameTestHelper helper) {
        ServerPlayer player = player(helper);

        helper.assertTrue(PermissionAPI.getPermission(player, Permissions.TUTORIAL_PLAY), "play is for everyone");
        helper.assertTrue(PermissionAPI.getPermission(player, Permissions.TUTORIAL_INVITE), "invite is for everyone");
        helper.assertTrue(!PermissionAPI.getPermission(player, Permissions.TUTORIAL_ADMIN), "admin needs op 2");
        helper.assertTrue(!PermissionAPI.getPermission(player, Permissions.TUTORIAL_AUTHOR), "author needs op 2");
        helper.assertTrue(run(player, "tutorial admin status " + player.getGameProfile().getName()) < 0, "a player cannot run admin commands");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void beginSkipAndLeaveDriveTheSession(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        TutorialDef def = world("arffornia:cmd_" + IDS.getAndIncrement());

        helper.assertTrue(run(player, "tutorial " + def.id().getPath()) == 1, "/tutorial <id> without the namespace starts it");
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.step().id().equals("one")).orElse(false), "at step one");
        run(player, "tutorial skip");
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id().equals("two"), "skip moves on");
        run(player, "tutorial leave");
        helper.assertTrue(Tutorials.progress(player, def.id()).status() == TutorialStatus.PAUSED, "leave pauses");
        helper.assertTrue(run(player, "tutorial begin " + def.id()) == 1, "begin resumes");
        helper.assertTrue(Tutorials.sessionOf(player.getUUID()).orElseThrow().step().id().equals("two"), "at the checkpoint");
        Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void tipsCategoriesAreSwitchedByCommandAndResetByAnAdmin(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        TutorialDef def = world("arffornia_test:cmd_reset_" + IDS.getAndIncrement());
        run(player, "tutorial tips factory off");
        Tutorials.begin(player, def.id(), "command");
        Tutorials.skipTutorial(player, def.id());

        helper.assertTrue(!player.getData(ModAttachments.TUTORIALS).categoryOn("factory"), "factory tips off");
        int reset = runAs(player.server, player.server.createCommandSourceStack(), "tutorial admin reset " + player.getGameProfile().getName() + " " + def.id());
        helper.assertTrue(reset == 1, "an op can reset");
        helper.assertTrue(Tutorials.progress(player, def.id()).status() == TutorialStatus.NOT_STARTED, "back to not started");
        player.server.getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 300, batch = "tutorial_invite")
    public static void anInvitedFriendJoinsThePlot(GameTestHelper helper) {
        ServerPlayer owner = player(helper);
        ServerPlayer friend = player(helper);
        TutorialDef def = TutorialEngineGameTests.register("arffornia_test:cmd_plot_" + IDS.getAndIncrement(), """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Plot"}, "minutes": 1,
                 "space": {"type": "instanced", "template": "arffornia:platform", "party_max": 2},
                 "steps": [{"id": "stay", "objective": {"en": "Stay"}, "complete_when": {"trigger": "confirm"},
                            "solution": [{"type": "client_report", "trigger": "confirm"}]}]}
                """);
        run(owner, "tutorial begin " + def.id());

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(owner), "owner in the plot"))
                .thenExecute(() -> {
                    helper.assertTrue(run(friend, "tutorial join " + owner.getGameProfile().getName()) != 1, "no join without an invite");
                    helper.assertTrue(run(owner, "tutorial invite " + friend.getGameProfile().getName()) == 1, "invite sent");
                    helper.assertTrue(run(friend, "tutorial join " + owner.getGameProfile().getName()) == 1, "joined");
                    helper.assertTrue(TutorialDimension.isIn(friend), "friend in the plot");
                    helper.assertTrue(Tutorials.sessionOf(friend.getUUID()).equals(Tutorials.sessionOf(owner.getUUID())), "same session");
                    run(friend, "tutorial leave");
                    run(owner, "tutorial leave");
                    helper.assertTrue(!TutorialDimension.isIn(owner) && !TutorialDimension.isIn(friend), "both home");
                    owner.server.getPlayerList().remove(owner);
                    friend.server.getPlayerList().remove(friend);
                })
                .thenSucceed();
    }

    private static void standOn(GameTestHelper helper, ServerPlayer player, BlockPos gate, boolean[] onPad) {
        BlockPos absolute = helper.absolutePos(gate);
        helper.onEachTick(() -> {
            if (onPad[0]) {
                BlockState state = helper.getLevel().getBlockState(absolute);
                state.entityInside(helper.getLevel(), absolute, player);
            }
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void threeSecondsOnTheGateStartItsTutorial(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        TutorialDef def = world("arffornia_test:cmd_gate_" + IDS.getAndIncrement());
        BlockPos gate = new BlockPos(1, 1, 1);
        helper.setBlock(gate, ModBlocks.TUTORIAL_GATE.get());
        ((TutorialGateBlockEntity) helper.getBlockEntity(gate)).bind(def.id());
        boolean[] onPad = {true};
        standOn(helper, player, gate, onPad);

        helper.startSequence()
                .thenIdle(50)
                .thenExecute(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty(), "not before 3 s"))
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.def().id().equals(def.id())).orElse(false), "started"))
                .thenExecute(() -> {
                    onPad[0] = false;
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    player.server.getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** Every new guest runs "First steps" when they reach the station's gate. */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theGateTakesOverFromARunningWorldTutorial(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        TutorialDef running = world("arffornia_test:cmd_gate_running_" + IDS.getAndIncrement());
        TutorialDef def = world("arffornia_test:cmd_gate_over_" + IDS.getAndIncrement());
        Tutorials.begin(player, running.id(), "test");
        BlockPos gate = new BlockPos(1, 1, 1);
        helper.setBlock(gate, ModBlocks.TUTORIAL_GATE.get());
        ((TutorialGateBlockEntity) helper.getBlockEntity(gate)).bind(def.id());
        boolean[] onPad = {true};
        standOn(helper, player, gate, onPad);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Tutorials.sessionOf(player.getUUID()).map(s -> s.def().id().equals(def.id())).orElse(false), "the gate's tutorial took over"))
                .thenExecute(() -> {
                    onPad[0] = false;
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    player.server.getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    /** The tour gives a player back where they were, on the gate: it must not take them again while they read. */
    @GameTest(template = "platform", timeoutTicks = 600, batch = "tutorial_gate_home")
    public static void theGateDoesNotTakeBackAPlayerItsTutorialSentHome(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        TutorialDef def = TutorialEngineGameTests.register("arffornia_test:cmd_gate_home_" + IDS.getAndIncrement(), """
                {"format": "arffornia.tutorial/1", "id": "$ID", "version": 1, "title": {"en": "Plot"}, "minutes": 1,
                 "space": {"type": "instanced", "template": "arffornia:platform", "party_max": 1},
                 "steps": [{"id": "stay", "objective": {"en": "Stay"}, "complete_when": {"trigger": "confirm"},
                            "solution": [{"type": "client_report", "trigger": "confirm"}]}]}
                """);
        BlockPos gate = new BlockPos(1, 1, 1);
        helper.setBlock(gate, ModBlocks.TUTORIAL_GATE.get());
        ((TutorialGateBlockEntity) helper.getBlockEntity(gate)).bind(def.id());
        BlockPos absolute = helper.absolutePos(gate);
        // On the edge: the feet are over the next block, the body still touches the pad.
        player.moveTo(absolute.getX() - 0.1, absolute.getY(), absolute.getZ() + 0.5);
        boolean[] onPad = {true};
        helper.onEachTick(() -> {
            if (onPad[0] && !TutorialDimension.isIn(player)) {
                helper.getLevel().getBlockState(absolute).entityInside(helper.getLevel(), absolute, player);
            }
        });

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "the gate started the tour"))
                // Long enough for the gate to forget them, as in any real tour.
                .thenIdle(10)
                .thenExecute(() -> {
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    helper.assertTrue(!TutorialDimension.isIn(player), "back on the gate");
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty() && !TutorialDimension.isIn(player), "the gate left them alone");
                    // A jump in place.
                    onPad[0] = false;
                    player.setPos(player.getX(), player.getY() + 1.2, player.getZ());
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    player.setPos(player.getX(), player.getY() - 1.2, player.getZ());
                    onPad[0] = true;
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertTrue(!TutorialDimension.isIn(player), "a jump is not stepping off");
                    onPad[0] = false;
                    player.setPos(player.getX() - 3, player.getY(), player.getZ());
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    player.setPos(player.getX() + 3, player.getY(), player.getZ());
                    onPad[0] = true;
                })
                .thenWaitUntil(() -> helper.assertTrue(TutorialDimension.isIn(player), "stepping off and on again starts it"))
                .thenExecute(() -> {
                    onPad[0] = false;
                    Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
                    player.server.getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void steppingOffTheGateCancelsTheCountdown(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        TutorialDef def = world("arffornia_test:cmd_gate_off_" + IDS.getAndIncrement());
        BlockPos gate = new BlockPos(1, 1, 1);
        helper.setBlock(gate, ModBlocks.TUTORIAL_GATE.get());
        ((TutorialGateBlockEntity) helper.getBlockEntity(gate)).bind(def.id());
        boolean[] onPad = {true};
        standOn(helper, player, gate, onPad);

        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> onPad[0] = false)
                .thenIdle(10)
                .thenExecute(() -> onPad[0] = true)
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(Tutorials.sessionOf(player.getUUID()).isEmpty(), "the countdown restarted when they came back");
                    onPad[0] = false;
                    player.server.getPlayerList().remove(player);
                })
                .thenSucceed();
    }
}
