package fr.thegostsniperfr.arffornia.client.report;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.network.ClientboundProblemReportResultPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundProblemReportPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundProblemScreenshotPacket;
import fr.thegostsniperfr.arffornia.report.ProblemReports;
import fr.thegostsniperfr.arffornia.report.ReportClientHooks;
import fr.thegostsniperfr.arffornia.report.ReportDesk;
import fr.thegostsniperfr.arffornia.report.ReportText;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Collects and sends a problem report, and puts its button in the pause menu. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class ProblemReportClient implements ReportClientHooks.Sink {
    public static final ProblemReportClient INSTANCE = new ProblemReportClient();
    /** Set by the Arffornia launcher on the game's command line. */
    private static final String LAUNCHER_VERSION_PROPERTY = "arffornia.launcher.version";
    private static final int BUTTON_MARGIN = 6;

    private ProblemReportClient() {
    }

    @Override
    public void open(String message) {
        Minecraft.getInstance().setScreen(new ProblemReportScreen(message));
    }

    @Override
    public void result(ClientboundProblemReportResultPacket packet) {
        boolean isShown = Minecraft.getInstance().screen instanceof ProblemReportScreen screen && screen.result(packet);
        if (!isShown && packet.status() != ReportDesk.Status.SENT && Minecraft.getInstance().player != null) {
            // The screen was closed while sending; the server itself writes the number of a sent report in the chat.
            Minecraft.getInstance().player.displayClientMessage(Component.translatable("chat.arffornia.report.not_sent"), false);
        }
    }

    /** Takes over {@code picture}. Reading the log and packing the picture happen off the render thread. */
    static void send(UUID id, String message, @Nullable NativeImage picture) {
        Minecraft mc = Minecraft.getInstance();
        Path log = mc.gameDirectory.toPath().resolve("logs/latest.log");
        ServerboundProblemReportPacket.ClientFacts facts = facts(mc);
        CompletableFuture<List<String>> errors = CompletableFuture.supplyAsync(() -> ErrorLines.read(log), Util.ioPool()).exceptionally(error -> {
            Arffornia.LOGGER.warn("Problem report: the log could not be read, sent without it", error);
            return List.of();
        });
        CompletableFuture<byte[]> jpeg = picture == null ? CompletableFuture.completedFuture(new byte[0])
                : CompletableFuture.supplyAsync(() -> ScreenshotJpeg.encode(picture), Util.backgroundExecutor()).handle((bytes, error) -> {
                    if (bytes == null) {
                        Arffornia.LOGGER.warn("Problem report: the picture could not be packed, sent without it", error);
                    }
                    return bytes == null ? new byte[0] : bytes;
                });
        errors.thenAcceptBothAsync(jpeg, (lines, bytes) -> {
            if (mc.getConnection() == null) {
                return;
            }
            String clean = LogRedactor.redact(message);
            PacketDistributor.sendToServer(new ServerboundProblemReportPacket(id, clean.substring(0, Math.min(clean.length(), ReportText.MAX_MESSAGE)), facts, lines, bytes.length));
            for (int from = 0; from < bytes.length; from += ProblemReports.PART_BYTES) {
                PacketDistributor.sendToServer(new ServerboundProblemScreenshotPacket(id,
                        Arrays.copyOfRange(bytes, from, Math.min(bytes.length, from + ProblemReports.PART_BYTES))));
            }
        }, mc);
    }

    private static ServerboundProblemReportPacket.ClientFacts facts(Minecraft mc) {
        Runtime runtime = Runtime.getRuntime();
        String mod = ModList.get().getModContainerById(Arffornia.MODID).map(container -> container.getModInfo().getVersion().toString()).orElse("");
        return new ServerboundProblemReportPacket.ClientFacts(shortVersion(mod), shortVersion(System.getProperty(LAUNCHER_VERSION_PROPERTY, "")), mc.getFps(),
                (int) ((runtime.totalMemory() - runtime.freeMemory()) >> 20), (int) (runtime.maxMemory() >> 20));
    }

    private static String shortVersion(String version) {
        return version.length() > ReportText.MAX_VERSION ? "" : version;
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(event.getScreen() instanceof PauseScreen pause) || !pause.showsPauseMenu() || mc.getConnection() == null
                || !mc.getConnection().hasChannel(ServerboundProblemReportPacket.TYPE)) {
            return;
        }
        Component label = Component.translatable("gui.arffornia.report.button");
        int w = mc.font.width(label) + 16;
        // While a tutorial is followed its own buttons take this corner, up to the vanilla column on a small window.
        int y = TutorialClient.INSTANCE.step() == null ? pause.height - 26 : BUTTON_MARGIN;
        event.addListener(Button.builder(label, button -> mc.setScreen(new ProblemReportScreen("")))
                .bounds(pause.width - BUTTON_MARGIN - w, y, w, 20).build());
    }
}
