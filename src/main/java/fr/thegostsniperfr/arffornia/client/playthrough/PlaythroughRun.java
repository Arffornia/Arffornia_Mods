package fr.thegostsniperfr.arffornia.client.playthrough;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TipToast;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHighlights;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.client.multiblock.MultiblockHologram;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.KeyText;
import fr.thegostsniperfr.arffornia.client.tutorial.RecipeProgress;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialTrail;
import fr.thegostsniperfr.arffornia.client.web.PlaythroughWeb;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import fr.thegostsniperfr.arffornia.multiblock.FirstLine;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Plays a tutorial the way a player would ({@code -Darffornia.playthrough=<tutorial id>},
 * {@code -Darffornia.playthroughOut=<dir>}, {@code make playthrough TUT=<id>}): a fresh survival world, a new player,
 * then only {@link Hands}, driven by the player solution file {@code src/test/playthrough/<id>.json}. Each step passes
 * when the tracker moves on within its human budget and every clue the solution relies on was on screen. Writes
 * screenshots, {@code report.json} and {@code report.md}, then halts with 0 only when every step passed.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class PlaythroughRun {
    static final String PROPERTY = "arffornia.playthrough";
    static final String OUT_PROPERTY = "arffornia.playthroughOut";
    static final String SOLUTION_PROPERTY = "arffornia.playthroughSolution";
    /** The website model snapshot ({@code src/test/resources/progression/model-snapshot.json}) for {@code model_snapshot} fixtures. */
    static final String MODEL_PROPERTY = "arffornia.playthroughModel";
    /** Set: a failed step ends the run instead of being skipped, so a pass means no skip at all. */
    static final String NO_SKIP_PROPERTY = "arffornia.playthroughNoSkip";
    /**
     * Above the worst legitimate run (every step at its budget, about 16 min for new_player) and under the CI step
     * timeout (20 min, playthrough.yml, game start included), so a stuck run still writes its report before the kill.
     */
    private static final long WATCHDOG_MS = 17 * 60_000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static PlaythroughRun instance;

    /** Into a shot, when its screenshots are taken. */
    private static final long[] SHOT_TIMES_MS = {1200, 3200};

    private enum Phase { TITLE, LOADING, PLAYING }

    private final Path out;
    private final String tutorial;
    private Phase phase = Phase.TITLE;
    private final AtomicLong frames = new AtomicLong();
    private final ConcurrentLinkedQueue<Shot> shots = new ConcurrentLinkedQueue<>();
    /** One per cinematic played during the run: the arrival, then any replay. */
    private final List<CameraMetrics> cameras = new java.util.concurrent.CopyOnWriteArrayList<>();
    private CameraMetrics camera;
    private final long startedAt = System.currentTimeMillis();
    private int shotCount;
    private String lastScreen = "";

    private volatile StepLog current;
    private final List<StepLog> steps = new ArrayList<>();
    private final List<String> runNotes = new ArrayList<>();

    private record Shot(String name, CompletableFuture<Path> done) {
    }

    /** What happened in one step, as the report shows it. */
    static final class StepLog {
        final String id;
        final int index;
        String verdict = "pending";
        String reason = "";
        long ms;
        int actions;
        boolean skipNeeded;
        boolean skippedByTutorial;
        long targetS;
        long budgetS;
        final Set<String> screens = new LinkedHashSet<>();
        final Set<String> seenText = new LinkedHashSet<>();
        final List<String> hud = new ArrayList<>();
        final List<String> log = new ArrayList<>();
        final List<String> shots = new ArrayList<>();
        final List<String> knowledge = new ArrayList<>();
        String page = "";
        String whereToGo = "";
        String startShot = "";
        String startScreen = "";

        StepLog(String id, int index) {
            this.id = id;
            this.index = index;
        }
    }

    private PlaythroughRun(String tutorial, Path out) {
        this.tutorial = tutorial;
        this.out = out;
    }

    private static PlaythroughRun get() {
        String id = System.getProperty(PROPERTY);
        if (id == null || id.isBlank()) {
            return null;
        }
        if (instance == null) {
            instance = new PlaythroughRun(id.contains(":") ? id : Arffornia.MODID + ":" + id,
                    Path.of(System.getProperty(OUT_PROPERTY, "build/playthrough/" + id)).toAbsolutePath());
        }
        return instance;
    }

    // ------------------------------------------------------------------ client thread hooks

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        PlaythroughRun run = get();
        if (run != null) {
            run.tick(Minecraft.getInstance());
        }
    }

    @SubscribeEvent
    public static void onFrameStart(RenderFrameEvent.Pre event) {
        if (get() != null) {
            ScreenText.frameStart();
        }
    }

    @SubscribeEvent
    public static void onFrameEnd(RenderFrameEvent.Post event) {
        PlaythroughRun run = get();
        if (run != null) {
            run.frames.incrementAndGet();
            run.takeShots(Minecraft.getInstance());
            StepLog step = run.current;
            if (step != null && step.seenText.size() < 400) {
                for (ScreenText.Drawn drawn : ScreenText.lastFrame()) {
                    step.seenText.add(drawn.text().trim());
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        PlaythroughRun run = get();
        if (run == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        if (TutorialCamera.rolling()) {
            if (run.camera == null || run.camera.finished()) {
                StepLog step = run.current;
                run.camera = new CameraMetrics((step == null ? "setup" : step.id) + " #" + (run.cameras.size() + 1));
                run.cameras.add(run.camera);
            }
            run.camera.frame(System.nanoTime(), event.getCamera().getPosition(), TutorialCamera.shotIndex());
        } else if (run.camera != null && run.camera.recorded() && !run.camera.finished()) {
            run.camera.finish();
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        PlaythroughRun run = get();
        if (run != null && TutorialCamera.active() && run.camera != null) {
            run.camera.handRendered();
        }
    }

    private void tick(Minecraft mc) {
        try {
            switch (phase) {
                case TITLE -> {
                    if (mc.getOverlay() == null && (mc.screen instanceof TitleScreen || mc.screen instanceof ArfTitleScreen)) {
                        Files.createDirectories(out);
                        ScreenText.capturing = true;
                        PlaythroughWeb.install();
                        String localPage = PageServer.startIfConfigured();
                        if (localPage != null) {
                            System.setProperty("arffornia.embedUrl", localPage);
                        }
                        String name = "arffornia-playthrough";
                        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, false,
                                new GameRules(), WorldDataConfiguration.DEFAULT);
                        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(0L, false, false),
                                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                                mc.screen);
                        phase = Phase.LOADING;
                    }
                }
                case LOADING -> {
                    if (mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.player.tickCount > 20) {
                        phase = Phase.PLAYING;
                        Thread driver = new Thread(this::play, "arffornia-playthrough");
                        driver.setDaemon(true);
                        driver.start();
                        Thread watchdog = new Thread(() -> {
                            Hands.sleep(WATCHDOG_MS);
                            runNotes.add("watchdog: the run took more than " + WATCHDOG_MS / 60000 + " minutes");
                            finish();
                        }, "arffornia-playthrough-watchdog");
                        watchdog.setDaemon(true);
                        watchdog.start();
                    }
                }
                case PLAYING -> {
                    String screen = screenName();
                    if (!screen.equals(lastScreen)) {
                        lastScreen = screen;
                        StepLog step = current;
                        if (step != null) {
                            step.screens.add(screen);
                        }
                        if (!screen.equals("none")) {
                            shot("screen-" + screen);
                        }
                    }
                    StepLog step = current;
                    if (step != null) {
                        String hud = hudText(mc);
                        if (!hud.isEmpty() && (step.hud.isEmpty() || !step.hud.getLast().equals(hud))) {
                            step.hud.add(hud);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Arffornia.LOGGER.error("Playthrough failed", e);
            Runtime.getRuntime().halt(2);
        }
    }

    String screenName() {
        var screen = Minecraft.getInstance().screen;
        return screen == null ? "none" : screen.getClass().getSimpleName();
    }

    private static String hudText(Minecraft mc) {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        if (step == null || step.tutorial().isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        text.append(step.step()).append('/').append(step.total()).append(" ").append(TutorialClient.INSTANCE.objective().getString());
        TutorialClient.INSTANCE.hint().ifPresent(hint -> text.append(" | ").append(hint.getString()));
        List<ItemStack> named = TutorialClient.INSTANCE.namedItems();
        if (!named.isEmpty()) {
            text.append(" | icons:");
            named.forEach(item -> text.append(' ').append(item.getHoverName().getString()).append(';'));
        }
        String progress = TutorialClient.INSTANCE.progress();
        if (RecipeProgress.isRecipe(progress) && mc.player != null) {
            for (RecipeProgress.Need need : RecipeProgress.of(progress, mc.player)) {
                text.append(" | ").append(need.icon().getHoverName().getString()).append(' ').append(need.have()).append('/').append(need.need());
            }
            List<ItemStack> grid = RecipeProgress.grid(progress, mc.player);
            if (!grid.isEmpty()) {
                text.append(" | 3x3 grid:");
                for (int i = 0; i < grid.size(); i++) {
                    text.append(i % 3 == 0 ? (i == 0 ? " " : " / ") : ", ").append(grid.get(i).isEmpty() ? "-" : grid.get(i).getHoverName().getString());
                }
            }
        } else if (!progress.isEmpty()) {
            text.append(" | ").append(progress);
        }
        return text.toString();
    }

    long frameCount() {
        return frames.get();
    }

    // ------------------------------------------------------------------ screenshots

    /** Taken after the next rendered frame; returns once written (or after 10 s). */
    void shot(String name) {
        Shot shot = new Shot(name, new CompletableFuture<>());
        shots.add(shot);
        if (!Minecraft.getInstance().isSameThread()) {
            try {
                shot.done().get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                note("screenshot " + name + " not taken: " + e);
            }
        }
    }

    private void takeShots(Minecraft mc) {
        Shot shot;
        while ((shot = shots.poll()) != null) {
            StepLog step = current;
            String file = String.format(Locale.ROOT, "%03d-%s-%s.png", ++shotCount, step == null ? "setup" : step.id, shot.name().replaceAll("[^A-Za-z0-9_.-]", "_"));
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                Path path = out.resolve(file);
                image.writeToFile(path);
                if (step != null) {
                    step.shots.add(file);
                }
                shot.done().complete(path);
            } catch (Exception e) {
                shot.done().completeExceptionally(e);
            }
        }
    }

    // ------------------------------------------------------------------ logging from Hands

    void action(String what) {
        StepLog step = current;
        if (step != null) {
            step.actions++;
            step.log.add(String.format(Locale.ROOT, "+%5d ms  %s", System.currentTimeMillis() - stepStart, what));
        }
        Arffornia.LOGGER.info("Playthrough action: {}", what);
    }

    void note(String what) {
        StepLog step = current;
        if (step != null) {
            step.log.add(String.format(Locale.ROOT, "+%5d ms  note: %s", System.currentTimeMillis() - stepStart, what));
        } else {
            runNotes.add(what);
        }
        Arffornia.LOGGER.info("Playthrough note: {}", what);
    }

    private volatile long stepStart;
    private JsonObject solution = new JsonObject();

    private static boolean noSkip() {
        return Boolean.getBoolean(NO_SKIP_PROPERTY);
    }

    // ------------------------------------------------------------------ the playthrough thread

    private void play() {
        Hands hands = new Hands(this);
        try {
            JsonObject solution = loadSolution();
            this.solution = solution;
            if (noSkip()) {
                runNotes.add("no-skip run: a failed step ends the run, the hold-to-skip is never used");
            }
            hands.waitFor(() -> TutorialClient.INSTANCE.step() != null || Minecraft.getInstance().screen != null, 15_000);
            hands.focus();
            shot("joined");
            fixtures(hands, solution);
            start(hands, solution.getAsJsonObject("start"));
            JsonArray list = solution.getAsJsonArray("steps");
            for (int i = 0; i < list.size(); i++) {
                JsonObject step = list.get(i).getAsJsonObject();
                if (!playStep(hands, step, i + 1, i == 0 ? 90_000 : 20_000)) {
                    for (int j = i + 1; j < list.size(); j++) {
                        StepLog left = new StepLog(list.get(j).getAsJsonObject().get("id").getAsString(), j + 1);
                        left.verdict = "not_reached";
                        left.reason = "an earlier step failed with no player-visible skip";
                        steps.add(left);
                    }
                    break;
                }
            }
            Hands.sleep(1000);
        } catch (Throwable t) {
            Arffornia.LOGGER.error("Playthrough driver failed", t);
            runNotes.add("driver error: " + t);
        }
        finish();
    }

    private JsonObject loadSolution() throws Exception {
        String id = tutorial.substring(tutorial.indexOf(':') + 1);
        Path dir = Path.of(System.getProperty(SOLUTION_PROPERTY, "src/test/playthrough"));
        return JsonParser.parseString(Files.readString(dir.resolve(id + ".json"))).getAsJsonObject();
    }

    /**
     * World set-up that stands for vanilla play the tutorial assumes (D8): a chest of what the player would have
     * mined, and the website's stage-1 model in the dev backend. Never used by the tour.
     */
    private void fixtures(Hands hands, JsonObject solution) {
        if (!solution.has("fixtures")) {
            return;
        }
        JsonObject fixtures = solution.getAsJsonObject("fixtures");
        runNotes.add("fixtures (before the tutorial starts, not player actions): " + fixtures);
        var server = Minecraft.getInstance().getSingleplayerServer();
        CompletableFuture<Void> done = new CompletableFuture<>();
        server.execute(() -> {
            try {
                var player = server.getPlayerList().getPlayers().getFirst();
                if (fixtures.has("chest")) {
                    BlockPos at = player.blockPosition().relative(player.getDirection(), 3);
                    server.overworld().setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState());
                    if (server.overworld().getBlockEntity(at) instanceof Container chest) {
                        int slot = 0;
                        for (Map.Entry<String, JsonElement> entry : fixtures.getAsJsonObject("chest").entrySet()) {
                            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.getKey()));
                            for (int left = entry.getValue().getAsInt(); left > 0; ) {
                                int count = Math.min(left, new ItemStack(item).getMaxStackSize());
                                chest.setItem(slot++, new ItemStack(item, count));
                                left -= count;
                            }
                        }
                    }
                }
                if (fixtures.has("progression") && ProgressionBackends.get() instanceof InMemoryProgressionBackend backend) {
                    long id = fixtures.get("progression").getAsLong();
                    backend.createProgression(id).linkPlayer(player.getUUID(), id).setOpenStage(id, 1);
                    Progressions.refreshPlayer(player);
                }
                if (fixtures.has("model") && ProgressionBackends.get() instanceof InMemoryProgressionBackend backend) {
                    for (JsonElement key : fixtures.getAsJsonArray("model")) {
                        backend.putModelMilestone(key.getAsString(), 1);
                    }
                }
                if (fixtures.has("model_snapshot") && ProgressionBackends.get() instanceof InMemoryProgressionBackend backend) {
                    modelFromSnapshot(backend, fixtures.getAsJsonArray("model_snapshot"));
                    ProgressionModels.apply(server, ProgressionModel.of(backend.model(), "playthrough"));
                    Progressions.refreshPlayer(player);
                }
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.join();
        hands.frames(10);
    }

    /**
     * The website's milestones, as published (the snapshot of {@code GET /api/progression/model}), in the dev backend:
     * the model for rule 3 and the details the Space Elevator shows, with their real cost.
     */
    private static void modelFromSnapshot(InMemoryProgressionBackend backend, JsonArray keys) throws Exception {
        Path file = Path.of(System.getProperty(MODEL_PROPERTY, "src/test/resources/progression/model-snapshot.json"));
        JsonArray milestones = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonArray("milestones");
        int id = 9000;
        for (JsonElement wanted : keys) {
            JsonObject milestone = null;
            for (JsonElement m : milestones) {
                if (m.getAsJsonObject().get("key").getAsString().equals(wanted.getAsString())) {
                    milestone = m.getAsJsonObject();
                }
            }
            if (milestone == null) {
                throw new IllegalStateException("model snapshot has no milestone " + wanted.getAsString());
            }
            List<String> requires = new ArrayList<>();
            milestone.getAsJsonArray("requires").forEach(r -> requires.add(r.getAsString()));
            int stage = milestone.get("stage").getAsInt();
            Map<String, String> title = new HashMap<>();
            milestone.getAsJsonObject("title").entrySet().forEach(name -> title.put(name.getKey(), name.getValue().getAsString()));
            backend.putModelMilestone(wanted.getAsString(), title, stage, requires.toArray(String[]::new));
            List<ArfforniaApiDtos.MilestoneRequirement> needs = new ArrayList<>();
            for (JsonElement item : milestone.getAsJsonObject("validation").getAsJsonArray("items")) {
                String itemId = item.getAsJsonObject().get("item").getAsString();
                needs.add(new ArfforniaApiDtos.MilestoneRequirement(itemId,
                        new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId))).getHoverName().getString(),
                        item.getAsJsonObject().get("count").getAsInt()));
            }
            backend.putMilestone(new ArfforniaApiDtos.MilestoneDetails(id++, wanted.getAsString(),
                    title.getOrDefault(Minecraft.getInstance().getLanguageManager().getSelected().substring(0, 2), title.get("en")), "", stage, stage, 0, List.of(), needs));
        }
    }

    /** The website's answer for this player: their progression in the dev backend, as the embed state endpoint shapes it. */
    private String playerState(Hands hands) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        CompletableFuture<String> state = new CompletableFuture<>();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            long progression = player.getData(fr.thegostsniperfr.arffornia.progression.ModAttachments.ACTIVE_PROGRESSION);
            var snapshot = Progressions.find(server, progression);
            JsonObject json = new JsonObject();
            json.addProperty("open_stage", snapshot.map(s -> Math.max(1, s.openStage())).orElse(1));
            JsonArray completed = new JsonArray();
            snapshot.ifPresent(s -> s.completedKeys().forEach(key -> {
                JsonObject done = new JsonObject();
                done.addProperty("key", key);
                completed.add(done);
            }));
            json.add("completed", completed);
            JsonArray stages = new JsonArray();
            JsonObject stage = new JsonObject();
            stage.addProperty("number", json.get("open_stage").getAsInt());
            stage.add("module", new JsonArray());
            stages.add(stage);
            json.add("stages", stages);
            JsonObject who = new JsonObject();
            who.addProperty("name", player.getGameProfile().getName());
            json.add("player", who);
            state.complete(snapshot.isPresent() ? json.toString() : "");
        });
        return state.join();
    }

    /** {@code fixtures.page_state}: the page gets the player's website state (its state endpoint needs a real website token). */
    private void pageStateFixture(Hands hands, StepLog log) {
        JsonObject fixtures = solution.has("fixtures") ? solution.getAsJsonObject("fixtures") : new JsonObject();
        if (!fixtures.has("page_state") || !fixtures.get("page_state").getAsBoolean()) {
            return;
        }
        String state = playerState(hands);
        if (state.isEmpty()) {
            throw new Hands.Blocked("page_state fixture: the player has no website progression in the dev backend");
        }
        if (fixtures.has("page_done")) {
            JsonObject done = JsonParser.parseString(state).getAsJsonObject();
            fixtures.getAsJsonArray("page_done").forEach(key -> {
                JsonObject milestone = new JsonObject();
                milestone.add("key", key);
                done.getAsJsonArray("completed").add(milestone);
            });
            state = done.toString();
        }
        hands.webPlayerState(state);
        note("fixture: the page got the website's player state from the dev backend " + state);
    }

    private void start(Hands hands, JsonObject start) {
        StepLog log = new StepLog("start", 0);
        current = log;
        stepStart = System.currentTimeMillis();
        try {
            if (start.has("click")) {
                if (!hands.waitFor(() -> Minecraft.getInstance().screen != null, 15_000)) {
                    throw new Hands.Blocked("no card opened after joining");
                }
                hands.frames(30);
                shot("before");
                hands.clickText(text(start.get("click")), 5000);
            } else if (start.has("escape")) {
                if (!hands.waitFor(() -> Minecraft.getInstance().screen != null, 15_000)) {
                    throw new Hands.Blocked("no card opened after joining");
                }
                hands.frames(30);
                shot("before");
                hands.escape();
                if (start.has("after_escape")) {
                    afterEscape(hands, start.getAsJsonObject("after_escape"), log);
                }
            }
            if (start.has("then")) {
                for (JsonElement action : start.getAsJsonArray("then")) {
                    perform(hands, action.getAsJsonObject(), log);
                }
            }
            shot("after");
            log.verdict = "pass";
        } catch (Hands.Blocked blocked) {
            log.verdict = "fail";
            log.reason = blocked.getMessage();
        }
        log.ms = System.currentTimeMillis() - stepStart;
        steps.add(log);
    }

    /**
     * The player closed the welcome card: what is on screen must tell them how to get it back ({@code tip}), the
     * choices must come back in at most {@code max_inputs} inputs ({@code reopen}, then {@code choices} on screen),
     * and the {@code tracker} tutorial must show on the HUD.
     */
    private void afterEscape(Hands hands, JsonObject spec, StepLog log) {
        String tip = text(spec.get("tip")).toLowerCase(Locale.ROOT);
        if (!hands.waitFor(() -> ScreenText.lastFrame().stream().anyMatch(d -> d.text().toLowerCase(Locale.ROOT).contains(tip)), 5000)) {
            throw new Hands.Blocked("after Esc no tip says \"" + text(spec.get("tip")) + "\"");
        }
        shot("escape-tip");
        String tracker = spec.get("tracker").getAsString();
        if (!hands.waitFor(() -> {
            ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
            return step != null && step.tutorial().equals(tracker);
        }, 10_000)) {
            throw new Hands.Blocked("after Esc the HUD shows no " + tracker + " tracker");
        }
        shot("escape-tracker");
        int before = log.actions;
        for (JsonElement action : spec.getAsJsonArray("reopen")) {
            perform(hands, action.getAsJsonObject(), log);
        }
        int inputs = log.actions - before;
        int max = spec.get("max_inputs").getAsInt();
        for (JsonElement choice : spec.getAsJsonArray("choices")) {
            String want = text(choice).toLowerCase(Locale.ROOT);
            if (!hands.waitFor(() -> ScreenText.lastFrame().stream().anyMatch(d -> d.text().toLowerCase(Locale.ROOT).contains(want)), 5000)) {
                shot("reopen-missing");
                throw new Hands.Blocked("the welcome choice \"" + text(choice) + "\" is not back on screen after " + inputs + " inputs");
            }
        }
        shot("reopened");
        if (inputs > max) {
            throw new Hands.Blocked("the welcome choices came back after " + inputs + " inputs, more than " + max);
        }
        note("welcome choices back after " + inputs + " input(s) (at most " + max + ")");
        hands.closeScreens();
    }

    private ClientboundTutorialStepPacket hudStep(Hands hands) {
        return hands.client(() -> {
            ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
            return step == null || step.tutorial().isEmpty() ? null : step;
        });
    }

    private boolean ours(ClientboundTutorialStepPacket step) {
        return step != null && step.tutorial().equals(tutorial);
    }

    /** True when the run can go on to the next step. */
    private boolean playStep(Hands hands, JsonObject spec, int index, long arriveMs) {
        StepLog log = new StepLog(spec.get("id").getAsString(), index);
        log.targetS = spec.has("target_s") ? spec.get("target_s").getAsLong() : 0;
        log.budgetS = spec.get("budget_s").getAsLong();
        if (spec.has("knowledge")) {
            spec.getAsJsonArray("knowledge").forEach(k -> log.knowledge.add(k.getAsString()));
        }
        steps.add(log);
        long waitFrom = System.currentTimeMillis();
        while (true) {
            ClientboundTutorialStepPacket hud = hudStep(hands);
            if (ours(hud) && hud.step() >= index) {
                if (hud.step() > index) {
                    log.verdict = "skipped_by_tutorial";
                    log.skippedByTutorial = true;
                    log.reason = "the tracker went straight to step " + hud.step();
                    return true;
                }
                break;
            }
            if (System.currentTimeMillis() - waitFrom > arriveMs) {
                log.verdict = "fail";
                log.reason = "the tracker never showed this step (shows: " + (hud == null ? "nothing" : hud.tutorial() + " " + hud.step() + "/" + hud.total()) + ")";
                return false;
            }
            Hands.sleep(100);
        }
        current = log;
        stepStart = System.currentTimeMillis();
        hands.frames(5);
        shot("start");
        log.startShot = log.shots.isEmpty() ? "" : log.shots.getLast();
        log.startScreen = hands.client(this::screenName);
        String failure = null;
        JsonArray actions = spec.getAsJsonArray("actions");
        String first = actions.isEmpty() ? "" : actions.get(0).getAsJsonObject().get("do").getAsString();
        boolean waitStep = first.equals("wait") || first.equals("watch_camera") || first.equals("skip_camera");
        if (!waitStep && advanced(hands, index)) {
            failure = "the step completed before the player did anything (zero player input)";
        }
        if (log.startScreen.equals("none")) {
            failure = checkWhereToGo(hands, log, failure, "");
        }
        try {
            if (failure == null && !log.startScreen.equals("none") && Set.of("walk_to", "use", "select", "place", "place_ghosts", "key").contains(first)) {
                hands.escape();
                failure = checkWhereToGo(hands, log, failure, " (after closing the screen it opened on)");
                shot("a00-escape-after");
            }
            for (int a = 0; failure == null && a < actions.size(); a++) {
                JsonObject action = actions.get(a).getAsJsonObject();
                String name = String.format(Locale.ROOT, "a%02d-%s", a + 1, action.get("do").getAsString());
                shot(name + "-before");
                perform(hands, action, log);
                shot(name + "-after");
                if (advanced(hands, index)) {
                    break;
                }
                if (log.whereToGo.isEmpty() && hands.client(this::screenName).equals("none")) {
                    failure = checkWhereToGo(hands, log, failure, " (after closing the screen it opened on)");
                    shot(name + "-escape-after");
                }
            }
            long budgetLeft = log.budgetS * 1000 - (System.currentTimeMillis() - stepStart);
            if (failure == null && !waitAdvanced(hands, index, Math.max(0, budgetLeft))) {
                failure = "the step did not complete within its budget of " + log.budgetS + " s after the player did everything the screen asks";
            }
        } catch (Hands.Blocked blocked) {
            failure = blocked.getMessage();
            shot("blocked");
        }
        log.ms = System.currentTimeMillis() - stepStart;
        if (log.whereToGo.isEmpty()) {
            log.whereToGo = "n/a: the step is played in a screen (" + log.startScreen + ")";
        }
        if (failure == null && log.ms > log.budgetS * 1000) {
            failure = "completed in " + log.ms + " ms, over the budget of " + log.budgetS + " s";
        }
        if (failure == null && spec.has("after")) {
            failure = playAfter(hands, spec.getAsJsonArray("after"), log);
        }
        if (failure == null) {
            String missing = missingClue(hands, spec, log);
            if (missing != null) {
                failure = "not discoverable: " + missing;
            }
        }
        if (failure == null) {
            log.verdict = "pass";
            current = null;
            return true;
        }
        log.verdict = "fail";
        log.reason = failure;
        Arffornia.LOGGER.warn("Playthrough step {} failed: {}", log.id, failure);
        boolean goOn = advanced(hands, index) || !noSkip() && skip(hands, index, log);
        current = null;
        return goOn;
    }

    /** What the player does once the step is done ({@code after}): the actions above stop as soon as it completes. */
    private String playAfter(Hands hands, JsonArray actions, StepLog log) {
        try {
            for (int a = 0; a < actions.size(); a++) {
                JsonObject action = actions.get(a).getAsJsonObject();
                perform(hands, action, log);
                shot(String.format(Locale.ROOT, "z%02d-%s-after", a + 1, action.get("do").getAsString()));
            }
            return null;
        } catch (Hands.Blocked blocked) {
            shot("blocked");
            return "after the step: " + blocked.getMessage();
        }
    }

    /** Records where the screen says to go, and fails the step when nothing on screen says it. */
    private String checkWhereToGo(Hands hands, StepLog log, String failure, String when) {
        log.whereToGo = whereToGo(hands) + when;
        return failure == null && log.whereToGo.startsWith("nothing") ? "not discoverable: " + log.whereToGo : failure;
    }

    /**
     * Where a player who only sees the screen would go: a highlighted block in view, the guidance trail in view, or the
     * screen-edge pointer toward the target. Steps with no block highlight point elsewhere (a key, a screen widget) and
     * pass. Waits up to 2 s for the trail.
     */
    private String whereToGo(Hands hands) {
        long until = System.currentTimeMillis() + 2000;
        while (true) {
            String seen = hands.client(() -> {
                LocalPlayer player = Minecraft.getInstance().player;
                List<TutorialClient.Highlight> blocks = TutorialClient.INSTANCE.highlights().stream()
                        .filter(h -> h.kind() == TutorialClient.Kind.BLOCK && h.trail() && h.box() != null).toList();
                if (blocks.isEmpty() || player == null) {
                    return "n/a: the step targets no block";
                }
                for (TutorialClient.Highlight h : blocks) {
                    Vec3 to = h.box().getCenter().subtract(player.getEyePosition());
                    double degrees = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(player.getLookAngle())))));
                    if (TutorialTrail.closeInView(player, h.box())
                            || !TutorialTrail.targetHidden() && TutorialTrail.isOnScreen(player.getLookAngle(), to) && to.length() < 64) {
                        return String.format(Locale.ROOT, "target in view: highlight %.0f blocks away, %.0f degrees off the crosshair", to.length(), degrees);
                    }
                }
                if (TutorialTrail.lastDrawn() > 0 && TutorialTrail.pointerShown()) {
                    return "nothing clear: the trail and the edge pointer show together";
                }
                int motes = TutorialTrail.lastVisible();
                if (motes > 0) {
                    return "trail in view: " + motes + " motes toward " + leadsTo();
                }
                return TutorialTrail.pointerShown() ? "edge pointer toward " + leadsTo() : "";
            });
            if (!seen.isEmpty()) {
                return seen;
            }
            if (System.currentTimeMillis() > until) {
                return "nothing on screen says where to go: no highlighted block in view, no trail in view and no edge pointer";
            }
            Hands.sleep(100);
        }
    }

    private static String leadsTo() {
        return TutorialTrail.stand() == null ? Hands.fmt(TutorialTrail.target().getCenter())
                : "the place to stand, " + Hands.fmt(TutorialTrail.stand().getBottomCenter());
    }

    private boolean advanced(Hands hands, int index) {
        ClientboundTutorialStepPacket hud = hudStep(hands);
        return !ours(hud) || hud.step() > index;
    }

    private boolean waitAdvanced(Hands hands, int index, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            if (advanced(hands, index)) {
                return true;
            }
            if (System.currentTimeMillis() >= deadline) {
                return false;
            }
            Hands.sleep(100);
        }
    }

    /** The skip a player can see: hold the hint key, as the tracker's key line says. */
    private boolean skip(Hands hands, int index, StepLog log) {
        try {
            while (hands.client(() -> Minecraft.getInstance().screen != null)) {
                hands.escape();
            }
            hands.frames(5);
            String hintKey = hands.keyLabel("key.arffornia.tutorial_hint");
            boolean visible = hands.client(() -> ScreenText.lastFrame().stream().anyMatch(d -> d.text().toLowerCase(Locale.ROOT).contains("skip")));
            if (!visible) {
                log.reason += "; no Skip shown on screen";
                return false;
            }
            shot("skip-before");
            hands.hold("key.arffornia.tutorial_hint", 1600);
            log.skipNeeded = waitAdvanced(hands, index, 5000);
            shot("skip-after");
            log.reason += log.skipNeeded ? "; skipped with " + hintKey + " held (shown on the tracker)" : "; holding " + hintKey + " did not skip";
            return log.skipNeeded;
        } catch (Hands.Blocked blocked) {
            log.reason += "; skip failed: " + blocked.getMessage();
            return false;
        }
    }

    /** A clue is something the solution relied on; it must have been on screen in this step. */
    private String missingClue(Hands hands, JsonObject spec, StepLog log) {
        if (!spec.has("clues")) {
            return null;
        }
        if (!Minecraft.getInstance().options.languageCode.startsWith("en")) {
            note("clues not checked: they are written in English");
            return null;
        }
        String seen = (String.join("\n", log.hud) + "\n" + String.join("\n", log.seenText) + "\n" + log.page).toLowerCase(Locale.ROOT);
        for (JsonElement clue : spec.getAsJsonArray("clues")) {
            String text = clue.getAsString();
            if (text.startsWith("key:")) {
                String label = hands.client(() -> KeyText.key(text.substring(4)).getString());
                if (!String.join("\n", log.hud).toLowerCase(Locale.ROOT).contains(label.toLowerCase(Locale.ROOT))) {
                    return "the tracker never names the key " + label + " (" + text.substring(4) + ")";
                }
            } else if (!seen.contains(text.toLowerCase(Locale.ROOT))) {
                return "\"" + text + "\" was never shown";
            }
        }
        return null;
    }

    private void perform(Hands hands, JsonObject action, StepLog log) {
        String kind = action.get("do").getAsString();
        switch (kind) {
            case "wait" -> {
                action("wait " + action.get("s").getAsDouble() + " s");
                Hands.sleep((long) (action.get("s").getAsDouble() * 1000));
            }
            case "watch_camera" -> {
                action("watch the camera");
                long timeout = (long) (action.get("timeout_s").getAsDouble() * 1000);
                if (!hands.waitFor(TutorialCamera::rolling, action.has("start_s") ? (long) (action.get("start_s").getAsDouble() * 1000) : 3000)) {
                    throw new Hands.Blocked("the camera never started");
                }
                shot("camera-start");
                note("camera start: the player stands at " + playerWhere());
                watchShots(timeout);
                note("camera end: the player stands at " + playerWhere());
            }
            case "skip_camera" -> {
                action("skip the camera with the jump key, as its bar says");
                if (!hands.waitFor(TutorialCamera::active, action.has("start_s") ? (long) (action.get("start_s").getAsDouble() * 1000) : 3000)) {
                    throw new Hands.Blocked("the camera never started");
                }
                Hands.sleep((long) (action.has("after_s") ? action.get("after_s").getAsDouble() * 1000 : 1500));
                boolean told = hands.client(() -> ScreenText.lastFrame().stream().anyMatch(d -> d.text().contains(I18n.get("gui.arffornia.tutorial.camera.skip"))));
                if (!told) {
                    throw new Hands.Blocked("the camera shows no Skip key");
                }
                shot("camera-before-skip");
                long pressed = System.currentTimeMillis();
                hands.press("key.jump");
                if (!hands.waitFor(() -> !TutorialCamera.active(), 1000)) {
                    throw new Hands.Blocked("the camera did not end within 1 s of the skip key");
                }
                note("camera ended " + (System.currentTimeMillis() - pressed) + " ms after the skip key");
                if (!hands.waitFor(() -> !TutorialCamera.returning(), 3500)) {
                    throw new Hands.Blocked("the view stayed black more than 3.5 s after the camera ended");
                }
            }
            case "pause_button" -> {
                action("pause menu: " + text(action.get("text")));
                boolean paused = false;
                for (int attempt = 0; attempt < 3 && !paused; attempt++) {
                    hands.escape();
                    paused = hands.waitFor(() -> screenName().equals("PauseScreen"), 2000);
                }
                if (!paused) {
                    throw new Hands.Blocked("Esc pressed 3 times did not open the pause menu (screen: " + screenName() + ")");
                }
                hands.frames(10);
                shot("pause");
                hands.clickText(text(action.get("text")), 5000);
                if (action.has("confirm")) {
                    if (!hands.waitFor(() -> screenName().equals("ConfirmScreen"), 5000)) {
                        throw new Hands.Blocked("no confirmation after " + text(action.get("text")));
                    }
                    hands.frames(10);
                    shot("confirm");
                    hands.clickText(text(action.get("confirm")), 5000);
                }
                expectStep(hands, action);
            }
            case "menu_button" -> {
                action("tutorial menu: " + text(action.get("text")));
                for (int attempt = 0; attempt < 3 && !screenName().equals("none"); attempt++) {
                    hands.escape();
                    hands.waitFor(() -> screenName().equals("none"), 1500);
                }
                hands.press("key.arffornia.tutorial_menu");
                if (!hands.waitFor(() -> screenName().equals("TutorialMenuScreen"), 5000)) {
                    throw new Hands.Blocked("the menu key did not open the tutorial menu (screen: " + screenName() + ")");
                }
                hands.frames(20);
                shot("menu");
                if (action.has("row")) {
                    hands.clickTextBeside(text(action.get("row")), text(action.get("text")));
                } else {
                    hands.clickText(text(action.get("text")), 5000);
                }
                expectStep(hands, action);
            }
            case "key" -> hands.press(action.get("key").getAsString());
            case "hold_key" -> hands.hold(action.get("key").getAsString(), action.get("ms").getAsLong());
            case "escape" -> hands.escape();
            case "wait_screen" -> {
                String screen = action.get("screen").getAsString();
                if (!hands.waitFor(() -> screenName().equals(screen), (long) (action.has("timeout_s") ? action.get("timeout_s").getAsDouble() * 1000 : 5000))) {
                    throw new Hands.Blocked("screen " + screen + " did not open (screen: " + screenName() + ")");
                }
                hands.frames(10);
                if (action.has("recipe") && !hands.waitFor(TutorialHud::showsGrid, 2000)) {
                    throw new Hands.Blocked("the recipe of the step is not beside " + screen);
                }
            }
            case "type" -> hands.type(text(action.get("text")));
            case "click_text" -> {
                if (action.has("row")) {
                    hands.clickTextBeside(text(action.get("row")), text(action.get("text")));
                } else {
                    hands.clickText(text(action.get("text")), 5000);
                }
            }
            case "expect_guide" -> expectGuide(hands, action);
            case "click_widget" -> hands.clickWidget(action.get("id").getAsString());
            case "expect_widget" -> {
                String id = action.get("id").getAsString();
                if (!hands.waitFor(() -> Minecraft.getInstance().screen instanceof TutorialWidgetHost host && host.tutorialWidget(id) != null, 5000)) {
                    throw new Hands.Blocked("widget \"" + id + "\" did not appear on screen " + screenName());
                }
            }
            case "expect_toast" -> {
                String told = KeyText.expand(Component.translatable(action.get("text").getAsString())).getString();
                if (!hands.waitFor(() -> TipToast.shows(told), 20000)) {
                    throw new Hands.Blocked("no message on screen says \"" + told + "\"");
                }
                hands.frames(20);
                shot("toast");
            }
            case "expect_text" -> {
                // Up to the first argument of the text, which the solution does not know.
                String told = Language.getInstance().getOrDefault(action.get("text").getAsString()).split("%s")[0].trim();
                if (!hands.waitFor(() -> ScreenText.lastFrame().stream().anyMatch(drawn -> drawn.text().contains(told)), 20000)) {
                    throw new Hands.Blocked("no text on screen says \"" + told + "\"");
                }
                hands.frames(20);
                shot("told");
            }
            case "expect_launch_view" -> {
                if (!hands.waitFor(RocketClient::followsLaunch, 5000)) {
                    throw new Hands.Blocked("the view did not go to the rocket by itself (screen: " + screenName() + ")");
                }
                for (int second = 1; second <= action.get("watch_s").getAsInt(); second++) {
                    Hands.sleep(1000);
                    shot("launch-view-" + second);
                }
                String leave = I18n.get("gui.arffornia.rocket.camera.leave");
                if (!hands.waitFor(() -> ScreenText.lastFrame().stream().anyMatch(drawn -> drawn.text().contains(leave)), 1000)) {
                    throw new Hands.Blocked("nothing on screen says how to leave the view");
                }
                if (action.has("leave") && action.get("leave").getAsBoolean()) {
                    hands.press("key.arffornia.rocket_camera");
                    if (!hands.waitFor(() -> !RocketClient.followsLaunch(), 1000)) {
                        throw new Hands.Blocked("the view did not end with its key");
                    }
                }
            }
            case "expect_no_screen" -> {
                if (!hands.client(() -> Minecraft.getInstance().screen == null)) {
                    throw new Hands.Blocked("the world should be in view, but " + screenName() + " is open");
                }
            }
            case "expect_own_menu" -> {
                if (!hands.client(() -> Minecraft.getInstance().player.containerMenu == Minecraft.getInstance().player.inventoryMenu)) {
                    throw new Hands.Blocked("a container is still open behind the screen: the inventory would ignore clicks");
                }
            }
            case "page_ready" -> {
                if (!hands.client(PlaythroughWeb::usable)) {
                    throw new Hands.Blocked("the progression screen shows its browser error (WebGUI's Chromium did not start)");
                }
                try {
                    hands.webWaitReady((long) (action.get("timeout_s").getAsDouble() * 1000));
                    pageStateFixture(hands, log);
                } finally {
                    capturePage(hands, log);
                    shot("page");
                }
            }
            case "page_click" -> {
                try {
                    hands.webClick(text(action.get("text")), 5000);
                } finally {
                    capturePage(hands, log);
                }
            }
            case "page_wheel_after_key" -> {
                try {
                    hands.webWheelAfterKey(action.get("key").getAsString());
                } finally {
                    shot("page-wheel-after-key");
                }
            }
            case "walk_to" -> hands.walkTo(Vec3.atCenterOf(target(hands, action.get("target").getAsString())),
                    action.has("within") ? action.get("within").getAsDouble() : 2.5);
            case "use" -> hands.use(target(hands, action.get("target").getAsString()));
            case "wait_item" -> {
                String id = action.get("item").getAsString();
                hands.retryUse(target(hands, action.get("target").getAsString()), id, action.get("timeout_s").getAsLong() * 1000);
            }
            case "point_at" -> hands.pointAt(action.get("item").getAsString());
            case "select" -> hands.select(action.get("item").getAsString());
            case "place" -> {
                hands.select(action.get("item").getAsString());
                BlockPos at = target(hands, action.get("target").getAsString());
                hands.place(at, action.has("against") ? side(hands, at, action.get("against").getAsString()) : null);
            }
            case "build" -> hands.useWhileItPlaces(target(hands, action.get("target").getAsString()));
            case "place_ghosts" -> placeGhosts(hands);
            case "take_all" -> hands.takeAll(action.has("item") ? action.get("item").getAsString() : null);
            case "deposit" -> {
                List<String> items = new ArrayList<>();
                action.getAsJsonArray("items").forEach(i -> items.add(i.getAsString()));
                hands.deposit(items);
            }
            case "craft" -> {
                List<String> pattern = new ArrayList<>();
                action.getAsJsonArray("pattern").forEach(p -> pattern.add(p.getAsString()));
                Map<Character, String> key = new LinkedHashMap<>();
                action.getAsJsonObject("key").entrySet().forEach(e -> key.put(e.getKey().charAt(0), e.getValue().getAsString()));
                hands.craft(pattern, key, action.get("result").getAsString());
            }
            case "type_command" -> {
                String command = action.get("text").getAsString();
                boolean told = hands.client(() -> hudText(Minecraft.getInstance()).contains(command));
                if (!told) {
                    throw new Hands.Blocked("the tutorial text never tells the player to type " + command);
                }
                hands.press("key.command");
                hands.type(command.startsWith("/") ? command.substring(1) : command);
            }
            default -> throw new IllegalArgumentException("unknown solution action " + kind);
        }
    }

    /** A text of the solution in the client's language: {@code {en, fr}}, a lang key, or the same words in both. */
    private static String text(JsonElement text) {
        Minecraft mc = Minecraft.getInstance();
        if (text.isJsonObject()) {
            return text.getAsJsonObject().get(mc.options.languageCode.startsWith("fr") ? "fr" : "en").getAsString();
        }
        return I18n.exists(text.getAsString()) ? I18n.get(text.getAsString()) : text.getAsString();
    }

    /**
     * What the player is told to do right now: the tracker's hint is that of the lang key {@code hint}. When given,
     * {@code at} is the block that alone is outlined, {@code outlines} what the open screen outlines
     * ({@code widget:<id>} or {@code item:<id>}) and {@code recipe} whether the tracker shows a recipe.
     */
    private void expectGuide(Hands hands, JsonObject action) {
        String hint = KeyText.expand(Component.translatable(action.get("hint").getAsString())).getString();
        String at = action.has("at") ? action.get("at").getAsString() : null;
        boolean told = hands.waitFor(() -> TutorialClient.INSTANCE.hint().map(Component::getString).filter(hint::equals).isPresent()
                && (at == null || outlinedBlocks().equals(List.of(at))) && (!action.has("outlines") || screenOutlines(action.get("outlines").getAsString()))
                && (!action.has("recipe") || action.get("recipe").getAsBoolean() == showsRecipe()), 3000);
        hands.frames(5);
        shot("guide");
        if (!told) {
            throw new Hands.Blocked("the player should be told \"" + hint + "\"" + (at == null ? "" : " with only " + at + " outlined") + " (" + action + "), the game says \""
                    + hands.client(() -> TutorialClient.INSTANCE.hint().map(Component::getString).orElse("")) + "\" and outlines " + hands.client(PlaythroughRun::outlinedBlocks));
        }
        if (hands.client(() -> Minecraft.getInstance().screen == null)) {
            String where = whereToGo(hands);
            if (where.startsWith("nothing")) {
                throw new Hands.Blocked(where);
            }
        }
    }

    /** Every box the open screen outlines is on {@code what}, and there is one. */
    private static boolean screenOutlines(String what) {
        Screen screen = Minecraft.getInstance().screen;
        List<int[]> boxes = screen == null ? List.of() : TutorialClient.INSTANCE.highlights().stream()
                .flatMap(highlight -> TutorialHighlights.boxes(screen, highlight).stream()).toList();
        String id = what.substring(what.indexOf(':') + 1);
        if (what.startsWith("widget:")) {
            return screen instanceof TutorialWidgetHost host && boxes.size() == 1 && Arrays.equals(boxes.getFirst(), host.tutorialWidget(id));
        }
        return screen instanceof AbstractContainerScreen<?> container && !boxes.isEmpty() && boxes.stream().allMatch(box -> container.getMenu().slots.stream()
                .anyMatch(slot -> container.getGuiLeft() + slot.x - 1 == box[0] && container.getGuiTop() + slot.y - 1 == box[1]
                        && BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString().equals(id)));
    }

    private static boolean showsRecipe() {
        String progress = TutorialClient.INSTANCE.progress();
        return RecipeProgress.isRecipe(progress) && !RecipeProgress.of(progress, Minecraft.getInstance().player).isEmpty();
    }

    private static List<String> outlinedBlocks() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? List.of() : TutorialClient.INSTANCE.highlights().stream().filter(highlight -> highlight.kind() == TutorialClient.Kind.BLOCK)
                .map(highlight -> BuiltInRegistries.BLOCK.getKey(level.getBlockState(BlockPos.containing(highlight.box().getCenter())).getBlock()).toString()).toList();
    }

    /** Through the whole cinematic: two screenshots per shot, once its caption is up and before the cut, then wait for the end. */
    private void watchShots(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        int seen = -1;
        long changedAt = System.currentTimeMillis();
        int taken = SHOT_TIMES_MS.length;
        while (TutorialCamera.active() || TutorialCamera.returning()) {
            int index = TutorialCamera.shotIndex();
            if (index != seen) {
                seen = index;
                changedAt = System.currentTimeMillis();
                taken = 0;
            }
            if (TutorialCamera.active() && taken < SHOT_TIMES_MS.length && System.currentTimeMillis() - changedAt > SHOT_TIMES_MS[taken]) {
                shot("camera-shot-" + (index + 1) + (char) ('a' + taken));
                note("shot " + (index + 1) + ": the player stands at " + playerWhere());
                taken++;
            }
            if (System.currentTimeMillis() > deadline) {
                throw new Hands.Blocked("the camera did not end within " + timeoutMs + " ms");
            }
            Hands.sleep(50);
        }
        if (seen != TutorialCamera.shotCount() - 1) {
            throw new Hands.Blocked("the camera ended on shot " + (seen + 1) + " of " + TutorialCamera.shotCount());
        }
    }

    private String playerWhere() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player == null ? "nowhere" : String.format(Locale.ROOT, "%.1f %.1f %.1f%s", mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                mc.player.onGround() ? " on the ground" : " in the air");
    }

    /** {@code expect_step}: the tracker shows that step number (1-based) within 10 s, after a step back or a restart. */
    private void expectStep(Hands hands, JsonObject action) {
        if (!action.has("expect_step")) {
            return;
        }
        int want = action.get("expect_step").getAsInt();
        if (!hands.waitFor(() -> {
            ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
            return ours(step) && step.step() == want;
        }, 10_000)) {
            ClientboundTutorialStepPacket step = hudStep(hands);
            throw new Hands.Blocked("the tracker did not go to step " + want + " (shows " + (step == null ? "nothing" : step.step()) + ")");
        }
        hands.frames(10);
        shot("step-" + want);
        note("the tracker shows step " + want + " again");
    }

    private void capturePage(Hands hands, StepLog log) {
        try {
            JsonObject state = hands.webState();
            String card = hands.client(() -> String.valueOf(TutorialClient.INSTANCE.viewerCard()));
            log.page = state.get("url").getAsString() + " :: tutorial card asked by the game: " + card + ", cards drawn highlighted: "
                    + state.get("marked").getAsInt() + " :: " + state.get("text").getAsString();
        } catch (Hands.Blocked blocked) {
            log.page = "(page unreadable: " + blocked.getMessage() + ")";
        }
    }

    /**
     * What the solution may point at, all of it drawn for the player: the n-th block highlight of the step, the
     * nearest block of a kind in view, the block in front of the player's feet, or the hologram's trigger.
     */
    private BlockPos target(Hands hands, String target) {
        if (target.startsWith("highlight:")) {
            int n = Integer.parseInt(target.substring("highlight:".length()));
            var highlights = hands.blockHighlights();
            if (highlights.size() <= n) {
                throw new Hands.Blocked("the step shows " + highlights.size() + " block highlight(s), the solution needs #" + n);
            }
            var box = highlights.get(n).box();
            return BlockPos.containing(box.getCenter());
        }
        if (target.startsWith("line:")) {
            return linePlace(hands, offset(target.substring("line:".length())));
        }
        if (target.startsWith("block:") && target.contains("+")) {
            int plus = target.indexOf('+');
            return target(hands, target.substring(0, plus)).offset(offset(target.substring(plus + 1)));
        }
        if (target.startsWith("block:")) {
            ResourceLocation id = ResourceLocation.parse(target.substring("block:".length()));
            var block = BuiltInRegistries.BLOCK.get(id);
            return hands.client(() -> {
                LocalPlayer player = Minecraft.getInstance().player;
                ClientLevel level = Minecraft.getInstance().level;
                BlockPos best = null;
                double bestDistance = Double.MAX_VALUE;
                for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-24, -8, -24), player.blockPosition().offset(24, 8, 24))) {
                    if (level.getBlockState(pos).is(block)) {
                        double d = pos.distToCenterSqr(player.position());
                        if (d < bestDistance) {
                            bestDistance = d;
                            best = pos.immutable();
                        }
                    }
                }
                if (best == null) {
                    throw new Hands.Blocked("no " + id + " within 24 blocks");
                }
                return best;
            });
        }
        if (target.startsWith("ahead")) {
            String[] offsets = target.contains(":") ? target.substring(target.indexOf(':') + 1).split(",") : new String[] {"2", "0"};
            int forward = Integer.parseInt(offsets[0].trim());
            int left = Integer.parseInt(offsets[1].trim());
            return hands.client(() -> {
                LocalPlayer player = Minecraft.getInstance().player;
                ClientLevel level = Minecraft.getInstance().level;
                BlockPos wanted = player.blockPosition().relative(player.getDirection(), forward).relative(player.getDirection().getCounterClockWise(), left);
                BlockPos best = null;
                for (BlockPos pos : BlockPos.withinManhattan(wanted, 3, 0, 3)) {
                    boolean open = level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos.above()).canBeReplaced()
                            && !level.getBlockState(pos.below()).canBeReplaced();
                    if (open && !pos.equals(player.blockPosition()) && (best == null || pos.distManhattan(wanted) < best.distManhattan(wanted))) {
                        best = pos.immutable();
                    }
                }
                if (best == null) {
                    throw new Hands.Blocked("no free ground near " + wanted.toShortString());
                }
                return best;
            });
        }
        if (target.equals("hologram")) {
            BlockPos pinned = pinnedHologram();
            if (pinned == null) {
                throw new Hands.Blocked("no hologram is shown");
            }
            return pinned;
        }
        throw new IllegalArgumentException("unknown target " + target);
    }

    private BlockPos lineController;
    private Direction lineFront;

    /** A place of the machine sheet's picture of a whole line ({@link FirstLine}), from where the player put its Assembler Controller, the first part to build. */
    private BlockPos linePlace(Hands hands, BlockPos inPicture) {
        if (lineController == null) {
            lineController = target(hands, "block:arffornia:assembler_controller");
            lineFront = hands.client(() -> Minecraft.getInstance().level.getBlockState(lineController).getValue(ControllerBlock.FACING));
        }
        Rotation turn = switch (lineFront) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        return lineController.offset(inPicture.subtract(FirstLine.ASSEMBLER_CONTROLLER).rotate(turn));
    }

    private static BlockPos offset(String numbers) {
        String[] parts = numbers.split(",");
        return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    /** The side of {@code at} a block is clicked on: a direction's name, or the neighbour as a target. */
    private Direction side(Hands hands, BlockPos at, String against) {
        Direction named = Direction.byName(against);
        BlockPos step = named == null ? target(hands, against).subtract(at) : BlockPos.ZERO;
        return named == null ? Direction.fromDelta(step.getX(), step.getY(), step.getZ()) : named;
    }

    private static BlockPos pinnedHologram() {
        try {
            Field field = MultiblockHologram.class.getDeclaredField("pinned");
            field.setAccessible(true);
            return (BlockPos) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new Hands.Blocked("harness: cannot read the hologram: " + e);
        }
    }

    /** Places every ghost block the hologram draws with the matching item from the inventory. */
    @SuppressWarnings("unchecked")
    private void placeGhosts(Hands hands) {
        BlockPos trigger = pinnedHologram();
        if (trigger == null) {
            throw new Hands.Blocked("no hologram is shown");
        }
        List<BlockPlacement> ghosts;
        try {
            Method missing = MultiblockHologram.class.getDeclaredMethod("missing", ClientLevel.class, BlockPos.class);
            missing.setAccessible(true);
            ghosts = hands.client(() -> {
                try {
                    return List.copyOf((List<BlockPlacement>) missing.invoke(null, Minecraft.getInstance().level, trigger));
                } catch (ReflectiveOperationException e) {
                    throw new Hands.Blocked("harness: cannot read the ghosts: " + e);
                }
            });
        } catch (NoSuchMethodException e) {
            throw new Hands.Blocked("harness: cannot read the ghosts: " + e);
        }
        if (ghosts.isEmpty()) {
            throw new Hands.Blocked("the hologram shows no ghost block");
        }
        action("the hologram shows " + ghosts.size() + " ghost(s): " + ghosts.stream().map(g -> BuiltInRegistries.BLOCK.getKey(g.state().getBlock()) + "@" + g.pos().toShortString()).toList());
        for (BlockPlacement ghost : ghosts) {
            String item = BuiltInRegistries.ITEM.getKey(ghost.state().getBlock().asItem()).toString();
            hands.walkTo(Vec3.atCenterOf(ghost.pos()), 3);
            hands.select(item);
            hands.place(ghost.pos(), null);
        }
    }

    // ------------------------------------------------------------------ the report

    private synchronized void finish() {
        try {
            JsonObject report = new JsonObject();
            report.addProperty("tutorial", tutorial);
            report.addProperty("started", java.time.Instant.ofEpochMilli(startedAt).toString());
            report.addProperty("total_ms", System.currentTimeMillis() - startedAt);
            report.addProperty("embed_url", System.getProperty("arffornia.embedUrl", ""));
            JsonArray notes = new JsonArray();
            runNotes.forEach(notes::add);
            report.add("notes", notes);
            JsonArray list = new JsonArray();
            boolean ok = true;
            for (StepLog step : steps) {
                JsonObject s = new JsonObject();
                s.addProperty("index", step.index);
                s.addProperty("id", step.id);
                s.addProperty("verdict", step.verdict);
                s.addProperty("reason", step.reason);
                s.addProperty("ms", step.ms);
                s.addProperty("target_s", step.targetS);
                s.addProperty("budget_s", step.budgetS);
                s.addProperty("actions", step.actions);
                s.addProperty("skip_needed", step.skipNeeded);
                s.addProperty("where_to_go", step.whereToGo);
                s.add("screens", GSON.toJsonTree(step.screens));
                s.add("hud", GSON.toJsonTree(step.hud));
                s.add("knowledge_assumed", GSON.toJsonTree(step.knowledge));
                s.addProperty("page", step.page);
                s.add("log", GSON.toJsonTree(step.log));
                s.add("screenshots", GSON.toJsonTree(step.shots));
                s.add("text_on_screen", GSON.toJsonTree(step.seenText));
                list.add(s);
                ok &= step.verdict.equals("pass") || step.verdict.equals("skipped_by_tutorial");
            }
            report.add("steps", list);
            report.add("camera", cameras.isEmpty() ? new JsonObject() : cameras.getFirst().summary());
            JsonArray allCameras = new JsonArray();
            cameras.forEach(c -> allCameras.add(c.summary()));
            report.add("cameras", allCameras);
            report.addProperty("passed", ok);
            Files.createDirectories(out);
            Files.writeString(out.resolve("report.json"), GSON.toJson(report), StandardCharsets.UTF_8);
            Files.writeString(out.resolve("report.md"), markdown(report), StandardCharsets.UTF_8);
            comprehensionBundles();
            Arffornia.LOGGER.info("Playthrough {} finished: {}", tutorial, ok ? "PASS" : "FAIL");
            Runtime.getRuntime().halt(ok ? 0 : 1);
        } catch (Throwable t) {
            Arffornia.LOGGER.error("Playthrough report failed", t);
            Runtime.getRuntime().halt(2);
        }
    }

    /**
     * The comprehension gate's input: per step, only what a newcomer would have, the screenshot at the step's start and
     * one where the player reached the target, with the tracker text. A reviewer who sees nothing else must be able to
     * say the next action and where to go; {@code comprehension.md} is the table they fill.
     */
    private void comprehensionBundles() throws java.io.IOException {
        Path root = out.resolve("comprehension");
        Files.createDirectories(root);
        StringBuilder index = new StringBuilder("# Comprehension gate: ").append(tutorial).append("\n\n")
                .append("Look only at each bundle. Fill (a) the next action and (b) where to go; a step passes when both are stated without guessing.\n\n")
                .append("| # | Step | Tracker text | Where to go (harness) | (a) next action | (b) where to go | Verdict |\n|---|---|---|---|---|---|---|\n");
        for (StepLog step : steps) {
            if (step.shots.isEmpty()) {
                continue;
            }
            Path dir = root.resolve(String.format(Locale.ROOT, "%02d-%s", step.index, step.id));
            Files.createDirectories(dir);
            List<String> picked = new ArrayList<>();
            String start = step.startShot.isEmpty() ? step.shots.getFirst() : step.startShot;
            if (!step.startScreen.equals("none")) {
                start = step.shots.stream().filter(f -> f.contains("-escape-after")).findFirst().orElse(start);
            }
            picked.add(start);
            step.shots.stream().filter(f -> f.contains("-use-before") || f.contains("-place-before") || f.contains("-place_ghosts-before"))
                    .findFirst().ifPresent(picked::add);
            for (String file : picked) {
                Files.copy(out.resolve(file), dir.resolve(file), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            String tracker = step.hud.isEmpty() ? "(no tracker)" : step.hud.getFirst();
            Files.writeString(dir.resolve("bundle.md"), "# " + step.index + ". " + step.id + "\n\nTracker: " + tracker + "\n\nWhere to go (harness): "
                    + step.whereToGo + "\n\nScreenshots: " + String.join(", ", picked) + "\n\n(a) Next action:\n\n(b) Where to go:\n", StandardCharsets.UTF_8);
            index.append("| ").append(step.index).append(" | ").append(step.id).append(" | ").append(tracker.replace("|", "/")).append(" | ")
                    .append(step.whereToGo.replace("|", "/")).append(" |  |  |  |\n");
        }
        Files.writeString(root.resolve("comprehension.md"), index.toString(), StandardCharsets.UTF_8);
    }

    private static String markdown(JsonObject report) {
        StringBuilder md = new StringBuilder();
        md.append("# Playthrough of ").append(report.get("tutorial").getAsString()).append("\n\n");
        md.append("Result: **").append(report.get("passed").getAsBoolean() ? "PASS" : "FAIL").append("**, ")
                .append(report.get("total_ms").getAsLong() / 1000).append(" s in all. Viewer page: `").append(report.get("embed_url").getAsString()).append("`\n\n");
        for (JsonElement note : report.getAsJsonArray("notes")) {
            md.append("- ").append(note.getAsString()).append('\n');
        }
        md.append("\n| # | Step | Verdict | Time | Target | Budget | Actions | Skip | Reason |\n|---|---|---|---|---|---|---|---|---|\n");
        for (JsonElement e : report.getAsJsonArray("steps")) {
            JsonObject s = e.getAsJsonObject();
            md.append("| ").append(s.get("index").getAsInt()).append(" | ").append(s.get("id").getAsString()).append(" | ").append(s.get("verdict").getAsString())
                    .append(" | ").append(String.format(Locale.ROOT, "%.1f s", s.get("ms").getAsLong() / 1000.0)).append(" | ").append(s.get("target_s").getAsLong())
                    .append(" s | ").append(s.get("budget_s").getAsLong()).append(" s | ").append(s.get("actions").getAsInt()).append(" | ")
                    .append(s.get("skip_needed").getAsBoolean() ? "yes" : "").append(" | ").append(s.get("reason").getAsString().replace("|", "/")).append(" |\n");
        }
        for (JsonElement e : report.getAsJsonArray("steps")) {
            JsonObject s = e.getAsJsonObject();
            md.append("\n## ").append(s.get("index").getAsInt()).append(". ").append(s.get("id").getAsString()).append(" (").append(s.get("verdict").getAsString()).append(")\n\n");
            md.append("Screens: ").append(s.get("screens")).append("\n\n");
            for (JsonElement h : s.getAsJsonArray("hud")) {
                md.append("- HUD: ").append(h.getAsString()).append('\n');
            }
            for (JsonElement k : s.getAsJsonArray("knowledge_assumed")) {
                md.append("- Assumes the player knows: ").append(k.getAsString()).append('\n');
            }
            if (!s.get("page").getAsString().isEmpty()) {
                md.append("- Page: ").append(s.get("page").getAsString()).append('\n');
            }
            md.append("\n```\n");
            for (JsonElement l : s.getAsJsonArray("log")) {
                md.append(l.getAsString()).append('\n');
            }
            md.append("```\n");
            md.append("\nScreenshots: ").append(s.getAsJsonArray("screenshots").size()).append(" (first ")
                    .append(s.getAsJsonArray("screenshots").isEmpty() ? "-" : s.getAsJsonArray("screenshots").get(0).getAsString()).append(")\n");
        }
        for (JsonElement element : report.getAsJsonArray("cameras")) {
            JsonObject camera = element.getAsJsonObject();
            md.append("\n## Camera: ").append(camera.get("cinematic").getAsString()).append("\n\n| Metric | Value |\n|---|---|\n");
            for (Map.Entry<String, JsonElement> entry : camera.entrySet()) {
                if (!entry.getKey().startsWith("samples") && !entry.getKey().equals("cinematic")) {
                    md.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()).append(" |\n");
                }
            }
        }
        return md.toString();
    }
}
