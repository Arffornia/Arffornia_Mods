package fr.thegostsniperfr.arffornia.report;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.network.ClientboundProblemReportResultPacket;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.network.ServerboundProblemReportPacket;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Reply;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Status;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Problem reports of players: the client sends a sentence and, if the player agreed, a screenshot in parts; the server
 * adds what it knows ({@link ReportFacts}) and hands the report to the website. Server thread only.
 */
public final class ProblemReports {
    public static final int MAX_SCREENSHOT_BYTES = 512 * 1024;
    /** Under the 32 KB a client may send in one custom payload. */
    public static final int PART_BYTES = 30_000;
    public static final long COOLDOWN_MS = 3000;
    private static final int MAX_FPS = 10_000;
    private static final int MAX_MEMORY_MB = 1 << 20;

    private static final Map<UUID, Upload> UPLOADS = new HashMap<>();
    private static final Set<UUID> SENDING = new HashSet<>();
    /** Until when the website refuses each player's reports: no need to upload one more to hear it again. */
    private static final Map<UUID, Long> LIMITED_UNTIL = new HashMap<>();
    @Nullable
    private static ReportDesk desk;

    /** A report whose screenshot is still arriving. */
    private record Upload(UUID reportId, JsonObject report, int expectedBytes, ByteArrayOutputStream received) {
    }

    private ProblemReports() {
    }

    private static ReportDesk desk() {
        if (desk == null) {
            desk = new HttpReportDesk(ArfforniaApiService.getInstance().http(), Arffornia.LOGGER);
        }
        return desk;
    }

    /** For GameTests: where reports go instead of the website. */
    public static void useDesk(ReportDesk testDesk) {
        desk = testDesk;
    }

    public static void receive(ServerPlayer player, ServerboundProblemReportPacket packet) {
        UPLOADS.remove(player.getUUID());
        long limitedMs = LIMITED_UNTIL.getOrDefault(player.getUUID(), 0L) - Util.getMillis();
        if (limitedMs > 0) {
            answer(player, packet.id(), Reply.limit((int) Math.ceilDiv(limitedMs, 1000L)));
            return;
        }
        LIMITED_UNTIL.remove(player.getUUID());
        if (SENDING.contains(player.getUUID()) || !ServerPayloadChecks.allowRequest(player, "problem_report", COOLDOWN_MS)) {
            answer(player, packet.id(), Reply.of(Status.WAIT));
            return;
        }
        String message = ReportText.message(packet.message());
        if (message == null || packet.screenshotBytes() < 0 || packet.screenshotBytes() > MAX_SCREENSHOT_BYTES) {
            answer(player, packet.id(), Reply.of(Status.FAILED));
            return;
        }
        JsonObject report = describe(player, packet, message);
        if (packet.screenshotBytes() == 0) {
            send(player, packet.id(), report, null);
        } else {
            UPLOADS.put(player.getUUID(), new Upload(packet.id(), report, packet.screenshotBytes(), new ByteArrayOutputStream()));
        }
    }

    public static void receiveScreenshotPart(ServerPlayer player, UUID reportId, byte[] part) {
        Upload upload = UPLOADS.get(player.getUUID());
        if (upload == null || !upload.reportId().equals(reportId)) {
            return;
        }
        if (upload.received().size() + part.length > upload.expectedBytes()) {
            UPLOADS.remove(player.getUUID());
            answer(player, reportId, Reply.of(Status.FAILED));
            return;
        }
        upload.received().writeBytes(part);
        if (upload.received().size() == upload.expectedBytes()) {
            UPLOADS.remove(player.getUUID());
            send(player, reportId, upload.report(), upload.received().toByteArray());
        }
    }

    public static void forget(UUID player) {
        UPLOADS.remove(player);
    }

    private static JsonObject describe(ServerPlayer player, ServerboundProblemReportPacket packet, String message) {
        JsonObject context = ReportFacts.of(player);
        ServerboundProblemReportPacket.ClientFacts client = packet.client();
        addIfKnown(context, "client_mod_version", ReportText.version(client.modVersion()));
        addIfKnown(context, "launcher_version", ReportText.version(client.launcherVersion()));
        context.addProperty("fps", Mth.clamp(client.fps(), 0, MAX_FPS));
        context.addProperty("memory_used_mb", Mth.clamp(client.memoryUsedMb(), 0, MAX_MEMORY_MB));
        context.addProperty("memory_max_mb", Mth.clamp(client.memoryMaxMb(), 0, MAX_MEMORY_MB));

        JsonObject report = new JsonObject();
        report.addProperty("id", packet.id().toString());
        report.addProperty("player_uuid", player.getUUID().toString().replace("-", ""));
        report.addProperty("message", message);
        report.add("context", context);
        List<String> errors = ReportText.errorLines(packet.errorLines());
        if (!errors.isEmpty()) {
            JsonArray lines = new JsonArray();
            errors.forEach(lines::add);
            report.add("error_lines", lines);
        }
        return report;
    }

    private static void addIfKnown(JsonObject json, String key, @Nullable String value) {
        if (value != null) {
            json.addProperty(key, value);
        }
    }

    private static void send(ServerPlayer player, UUID reportId, JsonObject report, byte @Nullable [] screenshot) {
        UUID playerId = player.getUUID();
        MinecraftServer server = player.server;
        ReportDesk to = desk();
        SENDING.add(playerId);
        // Half a megabyte of base64 and JSON is not work for a tick.
        CompletableFuture.supplyAsync(() -> {
            if (screenshot != null) {
                report.addProperty("screenshot", Base64.getEncoder().encodeToString(screenshot));
            }
            return report;
        }, Util.backgroundExecutor()).thenCompose(to::send).exceptionally(error -> {
            Arffornia.LOGGER.error("Problem report of {} could not be sent", playerId, error);
            return Reply.of(Status.FAILED);
        }).thenAcceptAsync(reply -> {
            SENDING.remove(playerId);
            if (reply.status() == Status.LIMIT) {
                LIMITED_UNTIL.put(playerId, Util.getMillis() + reply.value() * 60_000L);
            }
            ServerPlayer online = server.getPlayerList().getPlayer(playerId);
            if (online == null) {
                return;
            }
            answer(online, reportId, reply);
            if (reply.status() == Status.SENT) {
                // In the chat too: the number stays readable after the screen is closed.
                online.sendSystemMessage(Component.translatable("chat.arffornia.report.sent", reply.value()));
            }
        }, server);
    }

    private static void answer(ServerPlayer player, UUID reportId, Reply reply) {
        PacketDistributor.sendToPlayer(player, new ClientboundProblemReportResultPacket(reportId, reply.status(), reply.value()));
    }
}
