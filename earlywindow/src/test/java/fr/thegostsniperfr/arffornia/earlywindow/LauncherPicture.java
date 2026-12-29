package fr.thegostsniperfr.arffornia.earlywindow;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;

/**
 * The early window's first picture of a place without its texts, at twice the window's size, for the launcher's splash.
 * usage: LauncherPicture <file> <place> <panorama speed>: at speed 0 the window shows another part of the place
 */
public final class LauncherPicture {
    public static void main(String[] args) throws Exception {
        Path file = Path.of(args[0]);
        Files.createDirectories(file.getParent());
        Path game = Files.createTempDirectory("arffornia-early-");
        Files.writeString(Files.createDirectories(game.resolve("config")).resolve("arffornia-client.toml"), "[title]\n\tplace = \"" + args[1] + "\"\n");
        Files.writeString(game.resolve("options.txt"), "panoramaScrollSpeed:" + args[2] + "\n");
        FMLPaths.loadAbsolutePaths(game);
        FMLConfig.load();
        System.setProperty(EarlyClock.TEST_CLOCK, "0");
        EarlyScene.bare = true;
        Runnable tick = new ArfforniaEarlyWindow().initialize(new String[] {
                "--fml.mcVersion", "1.21.1", "--fml.neoForgeVersion", "21.1.172", "--width", "1708", "--height", "960" });
        var done = EarlyScene.requestShot(file);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!done.isDone() && System.nanoTime() < deadline) {
            tick.run();
            Thread.sleep(20);
        }
        System.exit(done.isDone() && !done.isCompletedExceptionally() ? 0 : 1);
    }
}
