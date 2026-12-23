package fr.thegostsniperfr.arffornia.client.star;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Spike: a client on a real server ({@code -Darffornia.star.remote=<dir>}) shoots what it sees every three seconds. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StarRemoteRun {
    private static final String OUT = System.getProperty("arffornia.star.remote");
    private static final long EVERY_MS = 3000;
    private static long last;
    private static int count;

    private StarRemoteRun() {
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) throws IOException {
        Minecraft mc = Minecraft.getInstance();
        if (OUT == null || mc.level == null || mc.player == null || System.currentTimeMillis() - last < EVERY_MS) {
            return;
        }
        last = System.currentTimeMillis();
        Files.createDirectories(Path.of(OUT));
        String name = String.format("%03d_%s_%d.png", count++, mc.level.dimension().location().getPath().replaceAll("[^a-z0-9_]", "_"), StarRenderer.pieces());
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(Path.of(OUT, name));
        }
    }
}
