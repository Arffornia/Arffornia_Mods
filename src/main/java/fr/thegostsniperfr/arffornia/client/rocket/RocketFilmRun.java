package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Films the guided view inside the game ({@code make scene-gpu SCENE=rocket_film}): every drawn frame is one thirtieth
 * of a second of the flight, however long it took to draw. Written with the ffmpeg of the machine; a development tool.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
final class RocketFilmRun {
    private static final int FRAME_RATE = 30;

    @Nullable
    private static Process encoder;
    private static String name = "";
    private static RocketView view;
    private static RocketShow.Size size;
    private static int level;
    private static double[][] cuts;
    private static int cut;
    private static int frame;
    private static int filmed;

    private RocketFilmRun() {
    }

    static boolean running() {
        return encoder != null;
    }

    /** One film a shot: the scene goes on to its picture afterwards. */
    static boolean isDone(String shot) {
        return shot.equals(name) && encoder == null;
    }

    /** What is worth seeing of a flight, from and to in seconds; the long quiet stretches are cut. */
    private static double[][] cuts(RocketMotion.Timing g) {
        return new double[][] {{-34, -27}, {-4, g.boosters ? g.boostersCaught + 8 : g.liftoff + 17}, {g.shipCaught - 14, g.boosters ? g.lowering() + 10 : g.shipCaught + 6},
                {g.seated() - 7, g.seated() + 3}, {g.refuel() + 4, g.refuel() + 8}, {g.end - 4, g.end}};
    }

    static void start(String shot, BlockPos controller, Direction facing, RocketShow.Size flight, int siteLevel) throws IOException {
        Minecraft mc = Minecraft.getInstance();
        Path dir = Path.of(System.getProperty("arffornia.scene.out"));
        Files.createDirectories(dir);
        name = shot;
        size = flight;
        level = siteLevel;
        cuts = cuts(flight.grade().at(siteLevel));
        cut = frame = filmed = 0;
        view = new RocketView(controller, facing);
        encoder = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba",
                "-s", mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height, "-r", String.valueOf(FRAME_RATE), "-i", "-",
                "-c:v", "libx264", "-crf", "18", "-pix_fmt", "yuv420p", "-movflags", "+faststart", dir.resolve(name + ".mp4").toString())
                .redirectError(dir.resolve("ffmpeg.log").toFile()).start();
        frame();
        RocketClient.playLocally(view);
        RocketCamera.join();
    }

    /** Before a frame is drawn: puts the flight at the moment of this picture. */
    static void frame() {
        if (encoder == null) {
            return;
        }
        double clock = filmed / (double) FRAME_RATE;
        RocketClient.filmClock = clock;
        view.moment(RocketShow.held(size, level, cuts[cut][0] + frame / (double) FRAME_RATE), clock);
    }

    @SubscribeEvent
    static void onFrameEnd(RenderFrameEvent.Post event) throws IOException {
        if (encoder == null || !RocketCamera.active()) {
            return;
        }
        try (NativeImage image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            int[] pixels = image.getPixelsRGBA();
            ByteBuffer bytes = ByteBuffer.allocate(pixels.length * 4).order(ByteOrder.LITTLE_ENDIAN);
            bytes.asIntBuffer().put(pixels);
            OutputStream film = encoder.getOutputStream();
            film.write(bytes.array());
        }
        filmed++;
        if (cuts[cut][0] + ++frame / (double) FRAME_RATE < cuts[cut][1]) {
            return;
        }
        Arffornia.LOGGER.info("Rocket film: cut {} of {} done, {} frames", cut + 1, cuts.length, filmed);
        frame = 0;
        if (++cut == cuts.length) {
            finish();
        }
    }

    private static void finish() throws IOException {
        encoder.getOutputStream().close();
        try {
            if (encoder.waitFor() != 0) {
                throw new IOException("ffmpeg failed, see ffmpeg.log beside the film");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        encoder = null;
        RocketClient.filmClock = Double.NaN;
        RocketCamera.leave();
        RocketClient.playLocally(null);
    }
}
