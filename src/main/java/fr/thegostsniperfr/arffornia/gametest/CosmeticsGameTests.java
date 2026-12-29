package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.CosmeticsConfig;
import fr.thegostsniperfr.arffornia.cosmetic.Cosmetics;
import fr.thegostsniperfr.arffornia.cosmetic.Outfit;
import fr.thegostsniperfr.arffornia.network.ClientboundOutfitPacket;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static fr.thegostsniperfr.arffornia.gametest.TutorialContentGameTests.playerOn;

/** What the website says a player wears reaches the clients of who sees them, and nothing else does. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class CosmeticsGameTests {
    private static final String ON = "cosmetics", OFF = "cosmetics_off";
    private static final Outfit HAT = Outfit.NONE.with(Outfit.HARD_HAT), BOTH = HAT.with(Outfit.ROBOT_FOX);
    private static final Map<UUID, CompletableFuture<Optional<Outfit>>> WEBSITE = new ConcurrentHashMap<>();

    private CosmeticsGameTests() {
    }

    @BeforeBatch(batch = ON)
    public static void switchOn(ServerLevel level) {
        CosmeticsConfig.ENABLED.set(true);
        Cosmetics.useSource(player -> WEBSITE.getOrDefault(player, CompletableFuture.completedFuture(Optional.empty())));
    }

    @AfterBatch(batch = ON)
    public static void switchOff(ServerLevel level) {
        CosmeticsConfig.ENABLED.set(false);
        Cosmetics.useSource(null);
        WEBSITE.clear();
    }

    @BeforeBatch(batch = OFF)
    public static void answerWhileOff(ServerLevel level) {
        Cosmetics.useSource(player -> {
            throw new IllegalStateException("asked while the cosmetics are off");
        });
    }

    @AfterBatch(batch = OFF)
    public static void forgetSource(ServerLevel level) {
        Cosmetics.useSource(null);
    }

    private static void websiteSays(ServerPlayer player, Outfit outfit) {
        WEBSITE.put(player.getUUID(), CompletableFuture.completedFuture(Optional.of(outfit)));
        Cosmetics.refresh(player);
    }

    private static Optional<Outfit> lastTold(ServerPlayer viewer, ServerPlayer wearer) {
        return ClientPackets.sentTo(viewer, ClientboundOutfitPacket.class).filter(packet -> packet.player().equals(wearer.getUUID()))
                .map(ClientboundOutfitPacket::outfit).reduce((earlier, later) -> later);
    }

    /** A test player has no client to say that it got its first chunks, without which it is sent neither the others nor who stands there. */
    private static void receiveChunks(ServerPlayer viewer) {
        ClientPackets.dropChunks(viewer);
        viewer.connection.chunkSender.onChunkBatchReceivedByClient(64);
    }

    private static void leave(ServerPlayer player) {
        TutorialContentGameTests.leaveServer(player);
        ClientPackets.dropChunks(player);
    }

    /** The game looks at who sees a player when they change section. */
    private static void changeSection(ServerPlayer player) {
        player.teleportTo(player.serverLevel(), player.getX(), player.getY() + 17, player.getZ(), 0, 0);
    }

    private static void assertTold(GameTestHelper helper, ServerPlayer viewer, ServerPlayer wearer, Outfit outfit, String what) {
        helper.assertTrue(lastTold(viewer, wearer).equals(Optional.of(outfit)), what + ", was " + lastTold(viewer, wearer));
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void theWearerAndWhoSeesThemAreToldTheOutfitThenItsChange(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper), viewer = playerOn(helper);
        websiteSays(wearer, BOTH);

        helper.startSequence()
                .thenExecuteFor(20, () -> receiveChunks(viewer))
                .thenExecute(() -> changeSection(wearer))
                .thenWaitUntil(() -> {
                    assertTold(helper, wearer, wearer, BOTH, "the wearer is told");
                    assertTold(helper, viewer, wearer, BOTH, "the other player is told");
                })
                .thenExecute(() -> websiteSays(wearer, HAT))
                .thenWaitUntil(() -> assertTold(helper, viewer, wearer, HAT, "the pet left at home is told too"))
                .thenExecute(() -> {
                    leave(wearer);
                    leave(viewer);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void whoArrivesLaterIsToldTheOutfit(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper);
        websiteSays(wearer, HAT);

        ServerPlayer[] late = new ServerPlayer[1];
        helper.startSequence()
                .thenWaitUntil(() -> assertTold(helper, wearer, wearer, HAT, "dressed"))
                .thenExecute(() -> late[0] = playerOn(helper))
                .thenExecuteFor(20, () -> receiveChunks(late[0]))
                .thenExecute(() -> changeSection(wearer))
                .thenWaitUntil(() -> assertTold(helper, late[0], wearer, HAT, "the newcomer is told"))
                .thenExecute(() -> {
                    leave(wearer);
                    leave(late[0]);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void aSilentWebsiteUndressesNobodyAndHoldsNothingUp(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper);
        websiteSays(wearer, HAT);

        helper.startSequence()
                .thenWaitUntil(() -> assertTold(helper, wearer, wearer, HAT, "dressed"))
                .thenExecute(() -> {
                    WEBSITE.put(wearer.getUUID(), new CompletableFuture<>());
                    Cosmetics.refresh(wearer);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    assertTold(helper, wearer, wearer, HAT, "still dressed");
                    leave(wearer);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 400)
    public static void theServerAsksByItself(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper);
        WEBSITE.put(wearer.getUUID(), CompletableFuture.completedFuture(Optional.of(HAT)));

        helper.startSequence()
                .thenWaitUntil(() -> assertTold(helper, wearer, wearer, HAT, "dressed without a call"))
                .thenExecute(() -> leave(wearer))
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void anAnswerFromAnotherThreadIsAppliedLaterOnTheServerThread(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper);
        CompletableFuture<Optional<Outfit>> answer = new CompletableFuture<>();
        WEBSITE.put(wearer.getUUID(), answer);
        Cosmetics.refresh(wearer);

        CompletableFuture.runAsync(() -> answer.complete(Optional.of(HAT))).join();

        helper.assertTrue(Cosmetics.shown(wearer).equals(Outfit.NONE), "the answering thread changes nothing itself");
        helper.startSequence()
                .thenWaitUntil(() -> assertTold(helper, wearer, wearer, HAT, "dressed by the server thread"))
                .thenExecute(() -> leave(wearer))
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void endingATryOnGivesBackTheOutfitWhileTheWebsiteIsSilent(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper);
        websiteSays(wearer, HAT);

        helper.startSequence()
                .thenWaitUntil(() -> assertTold(helper, wearer, wearer, HAT, "dressed"))
                .thenExecute(() -> {
                    WEBSITE.put(wearer.getUUID(), new CompletableFuture<>());
                    Cosmetics.tryOn(wearer, BOTH);
                    assertTold(helper, wearer, wearer, BOTH, "tried on");
                    Cosmetics.endTryOn(wearer);
                    assertTold(helper, wearer, wearer, HAT, "given back");
                    leave(wearer);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void anAnswerThatComesAfterThePlayerLeftDressesNobody(GameTestHelper helper) {
        ServerPlayer gone = playerOn(helper);
        CompletableFuture<Optional<Outfit>> tooLate = new CompletableFuture<>();
        WEBSITE.put(gone.getUUID(), tooLate);
        Cosmetics.refresh(gone);
        leave(gone);
        tooLate.complete(Optional.of(HAT));

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(Cosmetics.shown(gone).equals(Outfit.NONE), "who left is not dressed"))
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void whoLeavesDuringATryOnIsSavedInTheirOwnOutfit(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper);
        websiteSays(wearer, HAT);

        helper.startSequence()
                .thenWaitUntil(() -> assertTold(helper, wearer, wearer, HAT, "dressed"))
                .thenExecute(() -> {
                    Cosmetics.tryOn(wearer, BOTH);
                    leave(wearer);
                    helper.assertTrue(Cosmetics.shown(wearer).equals(HAT), "their own outfit, was " + Cosmetics.shown(wearer));
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = ON, timeoutTicks = 100)
    public static void whatAnAdminPutsOnStaysUntilTheyEndIt(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper);
        Cosmetics.tryOn(wearer, BOTH);
        websiteSays(wearer, HAT);

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    assertTold(helper, wearer, wearer, BOTH, "the website does not undo it");
                    Cosmetics.endTryOn(wearer);
                })
                .thenWaitUntil(() -> assertTold(helper, wearer, wearer, HAT, "back to the website's"))
                .thenExecute(() -> leave(wearer))
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = OFF, timeoutTicks = 100)
    public static void nothingIsAskedNorToldWhileTheServerHasThemOff(GameTestHelper helper) {
        ServerPlayer wearer = playerOn(helper), viewer = playerOn(helper);
        Cosmetics.refresh(wearer);

        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    helper.assertTrue(lastTold(viewer, wearer).isEmpty() && lastTold(wearer, wearer).isEmpty(), "no packet");
                    leave(wearer);
                    leave(viewer);
                })
                .thenSucceed();
    }
}
