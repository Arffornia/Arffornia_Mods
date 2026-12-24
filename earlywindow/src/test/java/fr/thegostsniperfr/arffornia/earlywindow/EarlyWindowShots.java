package fr.thegostsniperfr.arffornia.earlywindow;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.progress.ProgressMeter;
import net.neoforged.fml.loading.progress.StartupNotificationManager;

/**
 * Layer 1 of the spec 007 screen tests: the real provider, outside Minecraft, with a frozen clock and
 * a scripted progress feed. Writes {@code loading.<locale>.<t>.png} for each scripted moment.
 * usage: EarlyWindowShots <outDir> <locale> <width>x<height> <place> [motdDir], where motdDir holds {@code motd.<en|fr>.txt}
 * as the title screen caches them.
 */
public final class EarlyWindowShots {
    private static final float[] TIMES = { 0.5f, 6f, 13.5f };

    public static void main(String[] args) throws Exception {
        Path out = Files.createDirectories(Path.of(args[0]));
        String locale = args[1];
        Path game = Files.createTempDirectory("arffornia-early-");
        Files.writeString(game.resolve("options.txt"), "lang:" + locale + "\n");
        String[] size = args[2].split("x");
        Files.writeString(Files.createDirectories(game.resolve("config")).resolve("arffornia-client.toml"), "[title]\n\tplace = \"" + args[3] + "\"\n");
        if (args.length > 4) {
            Path cache = Files.createDirectories(game.resolve(MotdCache.DIRECTORY));
            for (String language : new String[] { "en", "fr" }) {
                Path line = Path.of(args[4]).resolve("motd." + language + ".txt");
                if (Files.exists(line)) Files.copy(line, cache.resolve(line.getFileName()));
            }
        }
        FMLPaths.loadAbsolutePaths(game);
        FMLConfig.load();
        System.setProperty(EarlyClock.TEST_CLOCK, "0");

        Runnable tick = new ArfforniaEarlyWindow().initialize(new String[] {
                "--fml.mcVersion", "1.21.1", "--fml.neoForgeVersion", "21.1.172", "--width", size[0], "--height", size[1] });
        ProgressMeter early = StartupNotificationManager.addProgressBar("EARLY", 0);
        ProgressMeter construction = null, minecraft = null;
        int failures = 0;
        for (float t : TIMES) {
            if (t == 6f) {
                construction = StartupNotificationManager.addProgressBar("Mod Construction", 331);
                construction.setAbsolute(200);
            }
            if (t == 13.5f) {
                StartupNotificationManager.popBar(construction);
                StartupNotificationManager.popBar(early);
                minecraft = StartupNotificationManager.prependProgressBar("Minecraft Progress", 1000);
                minecraft.setAbsolute(1000);
            }
            System.setProperty(EarlyClock.TEST_CLOCK, Float.toString(t));
            Path file = out.resolve("loading.%s.%s.png".formatted(locale, Float.toString(t)));
            var done = EarlyScene.requestShot(file);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (!done.isDone() && System.nanoTime() < deadline) {
                tick.run();
                Thread.sleep(20);
            }
            if (done.isDone() && !done.isCompletedExceptionally()) {
                System.out.println("wrote " + file);
            } else {
                System.err.println("no frame for t=" + t);
                failures++;
            }
        }
        System.exit(failures == 0 ? 0 : 1);
    }
}
