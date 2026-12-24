package fr.thegostsniperfr.arffornia.client.rocket;

import net.minecraft.core.Direction;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.brigadier.context.CommandContext;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.rocket.RocketTimers.Mark;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Timing;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * {@code /arffornia bench rocket}: plays the heavy moments of a flight for a minute at each quality level, on this
 * client only, and says which level suits this computer. The result holds nothing about the player.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class RocketBench {
    private static final Timing FLIGHT = Grade.GOAL.at(RocketSite.LAST_LEVEL);
    /** What a minute shows: from a second of the flight, for so many seconds. */
    private static final double[][] MOMENTS = {
            {-9, 8}, {FLIGHT.liftoff - 4.5, 15}, {FLIGHT.boostersCaught - 12, 15}, {FLIGHT.shipCaught - 11, 14}, {FLIGHT.seated() - 5, 8}};
    private static final double MINUTE = 60;
    /** Before the levels: the game settles (terrain, compiled code) with the show at full, uncounted, then the game alone. */
    private static final int SETTLING = -2, WITHOUT = -1;
    /** The first images of a level load it on the card and are not counted. */
    private static final double WARM_UP = 1.5;
    private static final double SMOOTH_AVERAGE = 60, SMOOTH_LOW = 40;

    /** One line of the result; {@code level} is null for the game without the rocket. */
    record Row(@Nullable RocketQuality level, double average, double low, double cpu, double gpu, double wholeCpu, double wholeGpu) {
    }

    record Result(List<Row> rows, RocketQuality advised, boolean smooth, boolean capped, Component machine, @Nullable Path file) {
        List<Component> lines() {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.arffornia.bench.title"));
            lines.add(Component.translatable("gui.arffornia.bench.advice", name(advised)));
            rows.forEach(row -> lines.add(Component.translatable("gui.arffornia.bench.line", row.level() == null ? Component.translatable("gui.arffornia.bench.without") : name(row.level()),
                    whole(row.average()), whole(row.low()), millis(row.cpu()), millis(row.gpu()), millis(row.wholeCpu()), millis(row.wholeGpu()))));
            if (!smooth) {
                lines.add(Component.translatable("gui.arffornia.bench.not_smooth"));
            }
            if (capped) {
                lines.add(Component.translatable("gui.arffornia.bench.capped"));
            }
            lines.add(machine);
            return lines;
        }

        String text() {
            StringBuilder text = new StringBuilder();
            lines().forEach(line -> text.append(line.getString()).append('\n'));
            return text.toString();
        }
    }

    private static boolean running;
    private static int stage;
    private static double length;
    private static long stageBegan;
    private static long lastImage;
    private static long[] images = new long[1 << 16];
    private static int count;
    private static RocketView site = new RocketView(BlockPos.ZERO, Direction.SOUTH);
    private static final List<Row> rows = new ArrayList<>();
    private static boolean vsync;
    private static int limit;
    private static boolean pauses;

    private RocketBench() {
    }

    @SubscribeEvent
    static void onCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("arffornia").then(Commands.literal("bench").then(Commands.literal("rocket")
                .executes(c -> begin(c, 1))
                .then(Commands.literal("quick").executes(c -> begin(c, 0.25))))));
    }

    private static int begin(CommandContext<CommandSourceStack> context, double share) {
        context.getSource().sendSuccess(() -> Component.translatable("gui.arffornia.bench.starts", RocketCamera.KEY.getTranslatedKeyMessage()), false);
        start(share);
        return 1;
    }

    static boolean running() {
        return running;
    }

    static void start(double share) {
        Minecraft mc = Minecraft.getInstance();
        if (running || mc.player == null) {
            return;
        }
        RocketView here = RocketClient.nearest(false);
        if (here != null) {
            site = here;
        } else {
            Vec3 ahead = Vec3.directionFromRotation(0, mc.player.getYRot()).scale(45);
            site = new RocketView(mc.player.blockPosition().offset((int) ahead.x, 0, (int) ahead.z), Direction.SOUTH);
        }
        Options options = mc.options;
        vsync = options.enableVsync().get();
        limit = options.framerateLimit().get();
        pauses = options.pauseOnLostFocus;
        options.enableVsync().set(false);
        options.framerateLimit().set(260);
        options.pauseOnLostFocus = false;
        rows.clear();
        length = MINUTE * share;
        running = true;
        show(MOMENTS[0][0]);
        RocketCamera.join();
        enter(SETTLING);
    }

    /** The biggest site, so that the advice holds until the end of the game. */
    private static void show(double seconds) {
        site.moment(RocketShow.held(RocketShow.Size.GOAL, RocketSite.LAST_LEVEL, seconds), RocketClient.clock());
        RocketClient.playLocally(site);
    }

    private static void enter(int next) {
        stage = next;
        stageBegan = System.nanoTime();
        lastImage = 0;
        count = 0;
        RocketClient.hidden = stage == WITHOUT;
        RocketQuality.forced = stage < 0 ? RocketQuality.FULL : RocketQuality.values()[stage];
        RocketTimers.start();
    }

    /** Called at the start of each frame, before the show works out its moment. */
    static void frame() {
        if (!running) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!RocketCamera.active() || mc.screen != null) {
            stop();
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable("gui.arffornia.bench.stopped"), false);
            }
            return;
        }
        long now = System.nanoTime();
        double into = (now - stageBegan) / 1e9, lasts = stage < 0 ? Math.min(15, length / 2) : length;
        if (into > WARM_UP) {
            if (lastImage != 0) {
                if (count == images.length) {
                    images = Arrays.copyOf(images, count * 2);
                }
                images[count++] = now - lastImage;
            }
            lastImage = now;
        }
        if (into >= lasts + WARM_UP) {
            if (stage != SETTLING) {
                rows.add(row());
            }
            if (stage + 1 == RocketQuality.values().length) {
                finish();
                return;
            }
            enter(stage + 1);
            into = 0;
        }
        show(moment(Math.max(0, into - WARM_UP) / lasts * MINUTE));
    }

    private static double moment(double second) {
        for (double[] part : MOMENTS) {
            if (second < part[1]) {
                return part[0] + second;
            }
            second -= part[1];
        }
        double[] last = MOMENTS[MOMENTS.length - 1];
        return last[0] + last[1];
    }

    private static Row row() {
        double whole = 0;
        for (Mark mark : new Mark[] {Mark.MODEL, Mark.SMOKE, Mark.GLOW}) {
            whole += RocketTimers.median(mark, false);
        }
        double card = 0;
        for (Mark mark : new Mark[] {Mark.MODEL, Mark.SMOKE, Mark.GLOW}) {
            card += RocketTimers.quantile(mark, true, 0.95);
        }
        return new Row(stage == WITHOUT ? null : RocketQuality.values()[stage], average(images, count), low(images, count), whole, card,
                RocketTimers.median(Mark.FRAME, false), RocketTimers.median(Mark.FRAME, true));
    }

    /** Images over the time they took: an average of rates would hide the slow ones. */
    static double average(long[] nanos, int count) {
        long sum = 0;
        for (int i = 0; i < count; i++) {
            sum += nanos[i];
        }
        return sum == 0 ? 0 : count * 1e9 / sum;
    }

    /** The rate during the slowest hundredth of the images. */
    static double low(long[] nanos, int count) {
        if (count == 0) {
            return 0;
        }
        long[] sorted = Arrays.copyOf(nanos, count);
        Arrays.sort(sorted);
        int worst = Math.max(1, count / 100);
        long sum = 0;
        for (int i = count - worst; i < count; i++) {
            sum += sorted[i];
        }
        return worst * 1e9 / sum;
    }

    /** The highest level that stays smooth, or that costs almost nothing where the game alone is not smooth. */
    static RocketQuality advise(List<Row> rows) {
        double without = rows.getFirst().average(), withoutLow = rows.getFirst().low();
        RocketQuality best = RocketQuality.SMALL;
        for (Row row : rows) {
            if (row.level() != null && (smooth(row) || row.average() > without * 0.93 && row.low() > withoutLow * 0.85)) {
                best = row.level();
            }
        }
        return best;
    }

    private static boolean smooth(Row row) {
        return row.average() >= SMOOTH_AVERAGE && row.low() >= SMOOTH_LOW;
    }

    private static void finish() {
        List<Row> done = List.copyOf(rows);
        stop();
        RocketQuality advised = advise(done);
        RocketQuality.advise(advised);
        boolean smooth = done.stream().anyMatch(row -> row.level() == advised && smooth(row));
        double fastest = done.stream().mapToDouble(Row::average).max().orElse(0), slowest = done.stream().mapToDouble(Row::average).min().orElse(0);
        int screen = Minecraft.getInstance().getWindow().getRefreshRate();
        Result result = new Result(done, advised, smooth, fastest < slowest * 1.03 && Math.abs(fastest - screen) < 2, machine(), null);
        Path file = Minecraft.getInstance().gameDirectory.toPath().resolve("arffornia").resolve("bench-rocket.txt");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, result.text(), StandardCharsets.UTF_8);
            result = new Result(result.rows(), advised, smooth, result.capped(), result.machine(), file);
        } catch (IOException e) {
            Arffornia.LOGGER.warn("Could not write the rocket benchmark to {}", file, e);
        }
        Arffornia.LOGGER.info("Rocket benchmark:\n{}", result.text());
        Minecraft.getInstance().setScreen(new RocketBenchScreen(result));
    }

    private static Component machine() {
        Minecraft mc = Minecraft.getInstance();
        return Component.translatable("gui.arffornia.bench.machine", GlUtil.getRenderer().replaceAll("/.*", ""), mc.getWindow().getWidth(), mc.getWindow().getHeight(),
                mc.options.getEffectiveRenderDistance(), ModList.get().size(), Component.translatable(RocketShaderPacks.inUse() ? "gui.arffornia.bench.shaders_on" : "gui.arffornia.bench.shaders_off"),
                ModList.get().getModContainerById(Arffornia.MODID).map(mod -> mod.getModInfo().getVersion().toString()).orElse("?"));
    }

    @SubscribeEvent
    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        stop();
    }

    private static void stop() {
        if (!running) {
            return;
        }
        running = false;
        RocketTimers.stop();
        RocketQuality.forced = null;
        RocketClient.hidden = false;
        RocketClient.playLocally(null);
        RocketCamera.leave();
        Options options = Minecraft.getInstance().options;
        options.enableVsync().set(vsync);
        options.framerateLimit().set(limit);
        options.pauseOnLostFocus = pauses;
    }

    static Component name(RocketQuality level) {
        return Component.translatable("gui.arffornia.bench.level." + level.name().toLowerCase(Locale.ROOT));
    }

    static String whole(double v) {
        return String.format(Locale.ROOT, "%.0f", v);
    }

    static String millis(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
