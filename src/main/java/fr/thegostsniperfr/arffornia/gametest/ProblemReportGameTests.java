package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundOpenProblemReportPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundProblemReportResultPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundProblemReportPacket;
import fr.thegostsniperfr.arffornia.report.ProblemReports;
import fr.thegostsniperfr.arffornia.report.ReportDesk;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Reply;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Status;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** {@code /bug}: what the client is asked, what the server accepts from it, and what it adds itself. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ProblemReportGameTests {
    private static final String LIMITED = "I report far too often";
    /** Reports by player: the tests of a batch run at the same time and share the desk. */
    private static final Map<String, JsonObject> RECEIVED = new ConcurrentHashMap<>();
    private static final ReportDesk DESK = report -> {
        RECEIVED.put(report.get("player_uuid").getAsString(), report);
        return CompletableFuture.completedFuture(report.get("message").getAsString().equals(LIMITED) ? Reply.limit(600) : Reply.sent(42));
    };

    private ProblemReportGameTests() {
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ProblemReports.useDesk(DESK);
        return TutorialCommandGameTests.player(helper);
    }

    private static JsonObject received(ServerPlayer player) {
        return RECEIVED.get(player.getUUID().toString().replace("-", ""));
    }

    private static ServerboundProblemReportPacket packet(String message, int screenshotBytes) {
        return new ServerboundProblemReportPacket(UUID.randomUUID(), message,
                new ServerboundProblemReportPacket.ClientFacts("1.0.34", "<b>5.2</b>", 60, 3000, 6000), List.of("boom"), screenshotBytes);
    }

    private static List<ClientboundProblemReportResultPacket> answers(ServerPlayer player) {
        return ClientPackets.sentTo(player, ClientboundProblemReportResultPacket.class).toList();
    }

    private static void leave(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    @GameTest(template = "platform")
    public static void bugOpensTheScreenWithTheTypedSentence(GameTestHelper helper) throws CommandSyntaxException {
        ServerPlayer player = player(helper);

        player.server.getCommands().getDispatcher().execute("bug my door is broken", player.createCommandSourceStack());

        List<String> opened = ClientPackets.sentTo(player, ClientboundOpenProblemReportPacket.class).map(ClientboundOpenProblemReportPacket::message).toList();
        helper.assertTrue(opened.equals(List.of("my door is broken")), "the screen opens once with the sentence, got " + opened);
        helper.assertTrue(received(player) == null, "nothing is sent before the player confirms");
        leave(player);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void theServerSaysWhoWhereAndWhatIsLookedAt(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.setBlock(new BlockPos(2, 2, 4), Blocks.FURNACE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));

        ProblemReports.receive(player, packet("The furnace is stuck", 0));

        helper.succeedWhen(() -> {
            JsonObject report = received(player);
            helper.assertTrue(report != null, "the report reaches the desk");
            JsonObject context = report.getAsJsonObject("context");
            helper.assertTrue(context.get("held_item").getAsString().equals("minecraft:stick"), "held item: " + context);
            helper.assertTrue(context.get("target_block").getAsString().equals("minecraft:furnace"), "block looked at: " + context);
            helper.assertTrue(context.get("machine_state").getAsString().contains("lit=false"), "block state: " + context);
            helper.assertTrue(context.get("x").getAsInt() == player.blockPosition().getX(), "position: " + context);
            helper.assertTrue(!context.has("launcher_version") && context.get("client_mod_version").getAsString().equals("1.0.34"), "a malformed version is dropped: " + context);
            List<ClientboundProblemReportResultPacket> answers = answers(player);
            helper.assertTrue(answers.size() == 1 && answers.getFirst().status() == Status.SENT && answers.getFirst().value() == 42, "the player gets the number: " + answers);
            leave(player);
        });
    }

    @GameTest(template = "platform")
    public static void aScreenshotIsJoinedFromItsParts(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        byte[] picture = new byte[ProblemReports.PART_BYTES + 10];
        Arrays.fill(picture, (byte) 7);
        ServerboundProblemReportPacket packet = packet("Look at this", picture.length);

        ProblemReports.receive(player, packet);
        ProblemReports.receiveScreenshotPart(player, UUID.randomUUID(), new byte[10]);
        ProblemReports.receiveScreenshotPart(player, packet.id(), Arrays.copyOf(picture, ProblemReports.PART_BYTES));
        ProblemReports.receiveScreenshotPart(player, packet.id(), new byte[] {7, 7, 7, 7, 7, 7, 7, 7, 7, 7});

        helper.succeedWhen(() -> {
            JsonObject report = received(player);
            helper.assertTrue(report != null, "the report leaves once the picture is complete");
            helper.assertTrue(Arrays.equals(Base64.getDecoder().decode(report.get("screenshot").getAsString()), picture), "the picture is whole");
            leave(player);
        });
    }

    @GameTest(template = "platform")
    public static void aPictureBiggerThanAnnouncedIsRefused(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ServerboundProblemReportPacket packet = packet("Look at this", 10);

        ProblemReports.receive(player, packet);
        ProblemReports.receiveScreenshotPart(player, packet.id(), new byte[11]);
        ProblemReports.receiveScreenshotPart(player, packet.id(), new byte[10]);

        refusedWithoutSending(helper, player, Status.FAILED);
    }

    @GameTest(template = "platform")
    public static void aPictureOverTheLimitIsRefused(GameTestHelper helper) {
        ServerPlayer player = player(helper);

        ProblemReports.receive(player, packet("Look at this", ProblemReports.MAX_SCREENSHOT_BYTES + 1));

        refusedWithoutSending(helper, player, Status.FAILED);
    }

    @GameTest(template = "platform")
    public static void aSentenceThatSaysNothingIsRefused(GameTestHelper helper) {
        ServerPlayer player = player(helper);

        ProblemReports.receive(player, packet(" ... ", 0));

        refusedWithoutSending(helper, player, Status.FAILED);
    }

    private static void refusedWithoutSending(GameTestHelper helper, ServerPlayer player, Status status) {
        helper.runAfterDelay(10, () -> {
            List<ClientboundProblemReportResultPacket> answers = answers(player);
            helper.assertTrue(answers.size() == 1 && answers.getFirst().status() == status, "one refusal: " + answers);
            helper.assertTrue(received(player) == null, "nothing reaches the desk");
            leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = "platform")
    public static void aSecondReportRightAfterTheFirstMustWait(GameTestHelper helper) {
        ServerPlayer player = player(helper);

        ProblemReports.receive(player, packet("The first one", 0));
        ProblemReports.receive(player, packet("The second one", 0));

        helper.succeedWhen(() -> {
            // The desk answers at once, so the first can be sent before or after the second is refused.
            List<Status> statuses = answers(player).stream().map(ClientboundProblemReportResultPacket::status).toList();
            helper.assertTrue(statuses.size() == 2 && statuses.containsAll(List.of(Status.WAIT, Status.SENT)), "one is sent, one waits: " + statuses);
            helper.assertTrue(received(player).get("message").getAsString().equals("The first one"), "only the first is sent");
            leave(player);
        });
    }

    @GameTest(template = "platform")
    public static void thePlayerLearnsHowLongToWaitAtTheLimit(GameTestHelper helper) {
        ServerPlayer player = player(helper);

        ProblemReports.receive(player, packet(LIMITED, 0));

        helper.succeedWhen(() -> {
            List<ClientboundProblemReportResultPacket> answers = answers(player);
            helper.assertTrue(answers.size() == 1 && answers.getFirst().status() == Status.LIMIT && answers.getFirst().value() == 10, "ten minutes: " + answers);
            leave(player);
        });
    }

    @GameTest(template = "platform")
    public static void aPlayerAtTheLimitIsRefusedWithoutAskingTheWebsiteAgain(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ProblemReports.receive(player, packet(LIMITED, 0));

        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(answers(player).size() == 1, "the website refuses the first"))
                .thenExecute(() -> {
                    RECEIVED.remove(player.getUUID().toString().replace("-", ""));
                    ProblemReports.receive(player, packet("One more", 0));
                })
                .thenExecuteAfter(10, () -> {
                    ClientboundProblemReportResultPacket last = answers(player).getLast();
                    helper.assertTrue(answers(player).size() == 2 && last.status() == Status.LIMIT && last.value() == 10, "told to wait again: " + answers(player));
                    helper.assertTrue(received(player) == null, "the second never reaches the desk");
                    leave(player);
                }).thenSucceed();
    }
}
