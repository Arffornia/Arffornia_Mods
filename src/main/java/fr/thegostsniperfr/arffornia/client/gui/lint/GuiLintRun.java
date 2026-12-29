package fr.thegostsniperfr.arffornia.client.gui.lint;

import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.client.help.Followed;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.client.rocket.LaunchStrip;
import fr.thegostsniperfr.arffornia.client.recap.RecapToast;
import fr.thegostsniperfr.arffornia.client.rocket.SiteToast;
import fr.thegostsniperfr.arffornia.network.ClientboundSiteNoticePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundStageOpenedPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundRecapPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import net.minecraft.core.Direction;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementCatalogue;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.client.accelerator.PylonScreen;
import fr.thegostsniperfr.arffornia.client.achievement.AchievementScreenTestRun;
import fr.thegostsniperfr.arffornia.client.achievement.AchievementToast;
import fr.thegostsniperfr.arffornia.client.achievement.AchievementsScreen;
import fr.thegostsniperfr.arffornia.client.crate.CratePreviewScreen;
import fr.thegostsniperfr.arffornia.client.recipe.LockedCraftPreview;
import fr.thegostsniperfr.arffornia.client.screen.MachineScreen;
import fr.thegostsniperfr.arffornia.client.screen.smelter.MachineMotion;
import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterScreen;
import fr.thegostsniperfr.arffornia.client.screen.SettlingTankScreen;
import fr.thegostsniperfr.arffornia.client.screen.SpaceElevatorScreen;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialMenuScreen;
import fr.thegostsniperfr.arffornia.client.guide.LessonScreen;
import fr.thegostsniperfr.arffornia.client.guide.MachineSheetScreen;
import fr.thegostsniperfr.arffornia.client.guide.PinnedList;
import fr.thegostsniperfr.arffornia.client.guide.SeenChests;
import fr.thegostsniperfr.arffornia.client.gui.StageTitle;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.KeyText;
import fr.thegostsniperfr.arffornia.client.tutorial.TipToast;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCardScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.WelcomeScreen;
import fr.thegostsniperfr.arffornia.client.web.WebProgressionScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialScreenTestRun;
import fr.thegostsniperfr.arffornia.crate.CrateRarity;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.SlotLayout;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankMenu;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundCratePreviewPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPylonScreenPacket;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import io.netty.buffer.Unpooled;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import fr.thegostsniperfr.arffornia.client.help.HelpScreen;
import fr.thegostsniperfr.arffornia.client.help.PathScreen;
import fr.thegostsniperfr.arffornia.client.keys.BeginnerKeysScreen;
import fr.thegostsniperfr.arffornia.client.report.ProblemReportScreen;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.paths.PlayerPath;
import fr.thegostsniperfr.arffornia.report.ReportDesk.Status;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.world.Difficulty;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletableFuture;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The GUI lint run ({@code make gui-lint}), inert unless {@code -Darffornia.guiLint=<dir>} is set: in a flat world, opens
 * every Arffornia screen and the HUD with demo data, at GUI scales 1-4 on a 1920x1080 window, at scale 4 on 1280x960
 * (the 320x240 canvas every screen must fit), at auto scale on 3840x2160 and at scale 2 on the 854x480 window, and writes for each a screenshot and the
 * layout {@link GuiLint} recorded in the same frame ({@code <dir>/<lang>/<config>/<screen>.png|json}), then halts.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class GuiLintRun {
    private record Config(String name, int width, int height, int scale) {
    }

    private static final List<Config> CONFIGS = List.of(new Config("1080p-s1", 1920, 1080, 1), new Config("1080p-s2", 1920, 1080, 2),
            new Config("1080p-s3", 1920, 1080, 3), new Config("1080p-s4", 1920, 1080, 4), new Config("960p-s4", 1280, 960, 4),
            new Config("4k-auto", 3840, 2160, 0), new Config("480p-s2", 854, 480, 2));
    private static final List<String> SCREENS = List.of("space_elevator", "space_elevator_build", "space_elevator_first_goal", "space_elevator_noyau", "space_elevator_noyau_goal", "space_elevator_module_left", "space_elevator_module_early", "space_elevator_module_early_next", "space_elevator_module_now", "space_elevator_module_now_next", "space_elevator_next", "space_elevator_change", "space_elevator_long", "space_elevator_tour", "space_elevator_step", "space_elevator_step_ready", "space_elevator_ready", "space_elevator_away", "space_elevator_loading", "space_elevator_colours", "machine", "smelter", "smelter_no_fuel", "smelter_empty", "smelter_turned", "assembler", "assembler_no_fluid", "assembler_locked", "assembler_extra_items", "assembler_recipes", "assembler_recipes_many", "settling_tank", "pylon", "crate_preview",
            "crafting_locked",
            "team_news", "recap", "recap_long", "recap_post", "recap_chat", "recap_deliver", "goal_line_gift", "achievements", "tutorial_menu", "tutorial_menu_playing", "tutorial_menu_member", "welcome", "tutorial_card", "tutorial_card_resume", "tutorial_card_teleport", "help", "help_search", "paths", "paths_quests", "paths_chosen", "paths_change", "quest_toasts", "problem_report", "problem_report_limit", "problem_report_sent", "pause", "pause_tutorial", "beginner_keys", "beginner_keys_missing", "progression_unavailable", "progression_offline", "hud", "hud_pointed", "hud_recipe", "goal_line_choose", "goal_line_lesson", "goal_line_module", "goal_line_tour", "goal_line_deliver", "goal_line_followed", "hud_folded", "help_followed", "tutorial_menu_late", "toast", "toast_basics", "toast_night", "site_toast", "launch_strip", "launch_strip_followed", "launch_strip_next", "launch_strip_next_landed", "stage_title", "stage_title_busy", "stage_title_countdown", "glyph_probe_display", "glyph_probe_ui",
            "structure_smelter", "structure_settling_tank", "structure_alloy_furnace", "structure_spectrometer", "hologram_lone", "hologram_wrench", "hologram_half_built", "hologram_buried", "machine_sheet_firebox_assembler", "machine_sheet_connect_of_spectrometer",
            "glyph_probe_label", "glyph_probe_body", "glyph_probe_strong",
            "machine_sheet_smelter", "machine_sheet_assembler", "machine_sheet_layer", "machine_sheet_apart", "machine_sheet_full", "machine_sheet_card", "machine_sheet_card_assembler",
            "machine_sheet_card_extra", "machine_sheet_line", "machine_sheet_recipes", "machine_sheet_recipes_assembler", "machine_sheet_connect", "machine_sheet_connect_assembler",
            "machine_sheet_materials_assembler", "machine_sheet_of_alloy_furnace", "machine_sheet_of_spectrometer", "pin_blocks");
    /** What the server said of the team, while a screen shows another state. */
    @Nullable
    private static ProgressionSnapshot realProgression;
    private static final String PIN = "pin_";
    private static final String SHEET = "machine_sheet_";
    /** Set with -PguiLintOnly=a,b: only the screens whose name starts with one of them, for a quick look; the full run leaves it empty. */
    private static final List<String> ONLY = List.of(System.getProperty("arffornia.guiLint.only", "").split(","));
    /** Set with -PguiLintConfigs=1080p,4k: only the window sizes whose name starts with one of them; CI splits a full run this way. */
    private static final List<String> SIZES = List.of(System.getProperty("arffornia.guiLint.configs", "").split(","));

    /** The other machines have the same sheet: they are shot only on demand, the full run is long enough. */
    private static final List<String> ON_DEMAND = Stream.of("tunnel_kiln", "settling_tank", "particle_injector", "alloy_furnace", "spectrometer", "calorimeter", "quantum_trap", "void_analyser")
            .flatMap(machine -> Stream.of("of_" + machine, "connect_of_" + machine)).map(SHEET::concat).filter(screen -> !ONLY.isEmpty() && !SCREENS.contains(screen)).toList();

    /** The lessons are about other mods, so they are shot only when the run has them ({@code make lesson-screens}). */
    private static final String LESSON = "lesson_";
    private static final List<String> LESSONS = ModList.get().isLoaded("mekanism") ? List.of("lesson_connect_chests_1", "lesson_connect_chests_2", "lesson_connect_chests_3", "lesson_connect_chests_4") : List.of();

    private record Stop(Config config, String screen) {
    }

    private static final List<Stop> STOPS = Stream.concat(CONFIGS.stream().flatMap(config -> Stream.of(SCREENS, ON_DEMAND, LESSONS).flatMap(List::stream).map(screen -> new Stop(config, screen))),
                    SCREENS.stream().filter(screen -> screen.startsWith(SHEET)).map(screen -> new Stop(new Config("720p-s2", 1280, 720, 2), screen)))
            .filter(stop -> ONLY.stream().anyMatch(stop.screen()::startsWith) && SIZES.stream().anyMatch(stop.config().name()::startsWith)).toList();
    /**
     * Screens shot under a tip and an achievement toast: a toast must not cover their controls (#159). The HUD stays
     * off in these shots (toasts only draw while the GUI is shown, so the HUD layers are cancelled instead).
     */
    private static final Set<String> UNDER_TOASTS = Set.of("space_elevator", "machine", "smelter", "assembler", "settling_tank", "pylon", "crate_preview",
            "achievements", "tutorial_menu");
    private static final int TOASTS = 2;
    private static final long TOAST_SETTLE_MAX_MS = 5000;
    private static final long SETTLE_MS = 900;
    /** The working Smelter shows its time left only once it has seen the bath rise for a second. */
    private static final long SMELTING_MS = 2000;
    private static final long WORLD_MS = 6000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private enum Phase { TITLE, LOADING, RESIZE, SETTLE, SHOOT }

    private static Phase phase = Phase.TITLE;
    private static int index;
    private static long at;
    private static boolean capturing;
    private static BlockPos base;
    private static float homeYaw;
    private static float homePitch;
    /** Unformed Smelter controllers for the hologram shots, one block above the ground but the buried one. */
    private static final BlockPos LONE = new BlockPos(20, 1, 0);
    private static final BlockPos HALF_BUILT = new BlockPos(30, 1, 0);
    /** A barrel under the ground, for the counts of the chests seen. */
    private static final BlockPos STORE = new BlockPos(0, -2, 0);
    private static final BlockPos BURIED = new BlockPos(40, 0, 0);

    private GuiLintRun() {
    }

    private static Config config() {
        return STOPS.get(index).config();
    }

    private static String screen() {
        return STOPS.get(index).screen();
    }

    @SubscribeEvent
    public static void onFramePre(RenderFrameEvent.Pre event) {
        if (GuiLint.on() && phase == Phase.SHOOT) {
            GuiLint.beginFrame();
            capturing = true;
        }
    }

    @SubscribeEvent
    public static void onGuiPre(RenderGuiEvent.Pre event) {
        if (GuiLint.on() && index < STOPS.size() && UNDER_TOASTS.contains(screen())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFramePost(RenderFrameEvent.Post event) {
        if (!GuiLint.on()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            step(mc);
        } catch (Exception e) {
            Arffornia.LOGGER.error("GUI lint run failed at {} {}", index < STOPS.size() ? config().name() : "-",
                    index < STOPS.size() ? screen() : "-", e);
            Runtime.getRuntime().halt(1);
        }
    }

    private static void step(Minecraft mc) throws Exception {
        switch (phase) {
            case TITLE -> {
                if (mc.getOverlay() == null && (mc.screen instanceof TitleScreen || mc.screen instanceof ArfTitleScreen)) {
                    LevelSettings settings = new LevelSettings("arffornia-gui-lint", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                            new GameRules(), WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("arffornia-gui-lint", settings, new WorldOptions(0L, false, false),
                            access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            mc.screen);
                    phase = Phase.LOADING;
                }
            }
            case LOADING -> {
                if (mc.player != null && mc.getSingleplayerServer() != null && mc.level != null) {
                    if (at == 0) {
                        at = Util.getMillis();
                        build(mc);
                    }
                    if (Util.getMillis() - at > WORLD_MS) {
                        phase = Phase.RESIZE;
                    }
                }
            }
            case RESIZE -> {
                Config config = config();
                Window window = mc.getWindow();
                if (window.getWidth() != config.width() || window.getHeight() != config.height()) {
                    GLFW.glfwSetWindowSize(window.getWindow(), config.width(), config.height());
                    return;
                }
                if (mc.options.guiScale().get() != config.scale()) {
                    mc.options.guiScale().set(config.scale());
                    mc.resizeDisplay();
                }
                // top middle: clear of every panel and of the corner icons, whose tooltip would sit in the shot
                GLFW.glfwSetCursorPos(window.getWindow(), config.width() / 2.0, 0);
                prepare(mc, screen());
                at = Util.getMillis();
                phase = Phase.SETTLE;
            }
            case SETTLE -> {
                long waited = Util.getMillis() - at;
                boolean smelting = screen().equals("smelter") && mc.screen instanceof SmelterScreen;
                if (smelting) {
                    setData(((SmelterScreen) mc.screen).getMenu(), MachineData.PROGRESS, 500 + (int) Math.min(waited, SMELTING_MS) / 20);
                }
                // A slow frame can leave a toast mid-slide when the timer ends: its quads are off the pixel grid.
                if (waited > (smelting ? SMELTING_MS : SETTLE_MS) && (!UNDER_TOASTS.contains(screen()) || !ToastClearance.sliding() || waited > TOAST_SETTLE_MAX_MS)) {
                    phase = Phase.SHOOT;
                }
            }
            case SHOOT -> {
                if (!capturing) {
                    return;
                }
                capturing = false;
                write(mc);
                index++;
                if (index >= STOPS.size()) {
                    Path out = Path.of(System.getProperty(GuiLint.PROPERTY), mc.options.languageCode);
                    Files.writeString(out.resolve("done.txt"), "ok\n");
                    Runtime.getRuntime().halt(0);
                }
                phase = Phase.RESIZE;
            }
        }
    }

    private static void build(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        base = mc.player.blockPosition();
        homeYaw = mc.player.getYRot();
        homePitch = mc.player.getXRot();
        server.execute(() -> {
            var level = server.overworld();
            // or the first bricks in hand bring vanilla's recipe toast into the shot
            server.getPlayerList().getPlayers().getFirst().awardRecipes(server.getRecipeManager().getRecipes());
            level.setBlockAndUpdate(base.offset(-2, 0, -6), ModBlocks.SPACE_ELEVATOR.get().defaultBlockState());
            level.setBlockAndUpdate(STORE.offset(base), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(LONE.offset(base), ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState().setValue(ControllerBlock.FACING, Direction.SOUTH));
            level.setBlockAndUpdate(BURIED.offset(base), ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState().setValue(ControllerBlock.FACING, Direction.SOUTH));
            BlockPos half = HALF_BUILT.offset(base);
            level.setBlockAndUpdate(half, ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState().setValue(ControllerBlock.FACING, Direction.SOUTH));
            MultiblockDefinitions.forTrigger(level, ModBlocks.SMELTER_CONTROLLER.get()).orElseThrow().shape().missing(level, half, Direction.SOUTH).stream()
                    .filter(block -> block.pos().getY() < half.getY()).forEach(block -> level.setBlockAndUpdate(block.pos(), block.state()));
            level.setBlockAndUpdate(half.east(), Blocks.DIRT.defaultBlockState());
            level.setDayTime(6000);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        });
    }

    /** The Workshop path with the texts of the website, the longest title and a quest under way. */
    private static ClientboundPathsPacket paths(ClientboundPathsPacket.Status status, boolean onOne) {
        Map<String, List<Component>> titles = Map.of(
                "workshop", List.of(say("Tinkerer", "Bricoleur"), say("Mechanic", "Mécanicien"), say("Engineer", "Ingénieur")),
                "arcane", List.of(say("Apprentice Mage", "Apprenti mage"), say("Mage", "Mage")),
                "grower", List.of(say("Gardener", "Jardinier"), say("Grower", "Cultivateur")),
                "frontier", List.of(say("Scout", "Éclaireur"), say("Explorer", "Explorateur")));
        Map<String, List<ItemStack>> kits = Map.of(
                "workshop", List.of(new ItemStack(ModItems.WRENCH.get()), new ItemStack(Items.IRON_HELMET), new ItemStack(Items.PISTON, 8), new ItemStack(Items.LEATHER, 4)),
                "arcane", List.of(new ItemStack(Items.WRITABLE_BOOK), new ItemStack(Items.BOOK), new ItemStack(Items.OAK_SAPLING, 2), new ItemStack(Items.BONE_MEAL, 16)),
                "grower", List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.WHEAT_SEEDS, 8), new ItemStack(Items.MELON_SEEDS, 8), new ItemStack(Items.PUMPKIN_SEEDS, 8),
                        new ItemStack(Items.BEETROOT_SEEDS, 8), new ItemStack(Items.BONE_MEAL, 32)),
                "frontier", List.of(new ItemStack(Items.SPYGLASS), new ItemStack(Items.MAP), new ItemStack(Items.OAK_CHEST_BOAT), new ItemStack(Items.TORCH, 32)));
        List<ClientboundPathsPacket.Offer> offers = Arrays.stream(PlayerPath.values())
                .map(path -> new ClientboundPathsPacket.Offer(path.key(), onOne && path != PlayerPath.ARCANE && path != PlayerPath.FRONTIER, kits.get(path.key()), titles.get(path.key()))).toList();
        if (!onOne) {
            return new ClientboundPathsPacket(status, "", offers, Optional.empty());
        }
        ClientboundPathsPacket.Gain gain = new ClientboundPathsPacket.Gain(50, 30);
        boolean fresh = status == ClientboundPathsPacket.Status.CHOSEN;
        return new ClientboundPathsPacket(status, "workshop", offers, Optional.of(new ClientboundPathsPacket.Standing(titles.get("workshop").getFirst(), 1, fresh ? 100 : 150, 200,
                0, List.of(
                new ClientboundPathsPacket.Quest(new ItemStack(Items.CLOCK), say("Small gears", "Petits rouages"),
                        say("Craft 16 Cogwheels. Every Create machine turns on them.", "Fabrique 16 roues dentées. Toutes les machines de Create tournent grâce à elles."), fresh ? 0 : 12, 16, gain),
                new ClientboundPathsPacket.Quest(new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()), say("First batch", "Première fournée"),
                        say("Finish 16 recipes in Arffornia machines. The Smelter is a good start, and your team's machines count too.",
                                "Termine 16 recettes dans des machines Arffornia. La fonderie est un bon début, et les machines de ton équipe comptent aussi."), fresh ? 0 : 3, 16, gain),
                new ClientboundPathsPacket.Quest(new ItemStack(Items.WATER_BUCKET), say("Turning wheels", "Roues qui tournent"),
                        say("Place a Water Wheel in a stream and let the river work.", "Pose une roue à eau dans un courant et laisse la rivière travailler."), 0, 1, gain)))));
    }

    /** The sheet of a player who carries part of the blocks, or has all of them with a barrel they opened. */
    private static void sheet(Minecraft mc, Inventory inventory, String state) {
        carry(inventory, state);
        if (state.equals("full")) {
            List<ItemStack> stored = new ArrayList<>(Collections.nCopies(27, ItemStack.EMPTY));
            stored.set(0, new ItemStack(Items.BRICKS, 40));
            stored.set(1, new ItemStack(Items.MAGMA_BLOCK));
            SeenChests.rememberForTests(STORE.offset(base), stored);
        }
        MachineSheetScreen.openForTests(state);
    }

    private static void carry(Inventory inventory, String state) {
        inventory.clearContent();
        List<ItemStack> carried = state.equals("full")
                ? List.of(new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()), new ItemStack(Items.BRICKS, 20), new ItemStack(ModBlocks.MACHINE_CASING.get(), 8), new ItemStack(ModBlocks.FIREBOX.get()),
                        new ItemStack(ModBlocks.ITEM_INPUT_PORT.get()), new ItemStack(ModBlocks.ITEM_OUTPUT_PORT.get()))
                : List.of(new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()), new ItemStack(ModBlocks.ASSEMBLER_CONTROLLER.get()), new ItemStack(Items.BRICKS, 12),
                        new ItemStack(ModBlocks.MACHINE_CASING.get(), 18), new ItemStack(ModBlocks.ITEM_INPUT_PORT.get()), new ItemStack(ModBlocks.ENERGY_INPUT_PORT.get()));
        for (int slot = 0; slot < carried.size(); slot++) {
            inventory.setItem(slot, carried.get(slot));
        }
    }

    private static Component say(String en, String fr) {
        return WebsiteText.of(Minecraft.getInstance().options.languageCode.startsWith("fr") ? fr : en);
    }

    private static ClientboundRecapPacket demoRecap() {
        return new ClientboundRecapPacket(List.of(
                say("Your team completed “Water power” and “First automation”. Thanks to Player_Two.", "Ton équipe a terminé « Énergie hydraulique » et « Première automatisation ». Merci à Joueur_Deux.").getString(),
                say("Les Boulons reached stage 2.", "Les Boulons a atteint l’étape 2.").getString()),
                say("Next for your team: “First electricity”.", "Prochain objectif de ton équipe : « Première électricité ».").getString());
    }

    private static void gift() {
        SiteToast.show(new ClientboundTeamNewsPacket(new ItemStack(Items.BLAZE_POWDER), Component.translatable("toast.arffornia.gift.title"),
                List.of(Component.translatable("toast.arffornia.gift.received_by", "Joueur_Deux", new ItemStack(Items.BLAZE_POWDER).getDisplayName()),
                        say("Place it under a Basin and feed it coal or wood: it heats what the Mechanical Mixer mixes, brass for example.",
                                "Pose-le sous un Bassin et donne-lui du charbon ou du bois : il chauffe le mélange, pour le laiton par exemple."))));
    }

    private static Followed claimQuest() {
        return new Followed(say("Land of your own", "Un terrain à toi"), Component.translatable("gui.arffornia.paths.quest.claim"), NextStep.Show.PATHS, "claim");
    }

    private static void prepare(Minecraft mc, String name) {
        mc.setScreen(null);
        Keybindings.OPEN_GRAPH_KEY.setToDefault();
        mc.getToasts().clear();
        mc.options.hideGui = !name.startsWith("hud") && !name.startsWith("hologram") && !name.startsWith(PIN) && !name.startsWith("goal_line") && !name.startsWith("toast") && !name.equals("quest_toasts") && !name.equals("site_toast") && !name.equals("team_news") && !name.startsWith("recap") && !name.startsWith("launch_strip") && !UNDER_TOASTS.contains(name) && !name.startsWith("stage_title");
        mc.gui.getChat().clearMessages(false);
        TutorialClient.INSTANCE.showForTests(null, 0, 0, 0);
        Followed.follow(name.endsWith("_followed") && !name.startsWith("launch") ? claimQuest() : null);
        ClientConfig.TUTORIAL_COMPACT.set(name.equals("hud_folded"));
        if (realProgression != null) {
            SyncedProgressionState.set(realProgression);
            realProgression = null;
        }
        TutorialHud.showDeliveryForTests(!name.endsWith("_deliver") ? null : ClientboundUpdateTargetNamePacket.milestone(say("Automated steel production", "Production d'acier automatisée")),
                ModItems.DRIVE_CORE.get(), 64, 128);
        StageTitle.showForTests(name.startsWith("stage_title"), name.endsWith("_countdown") ? null : new ClientboundStageOpenedPacket(2, 24, name.endsWith("_busy"), true));
        LaunchStrip.showForTests(name.startsWith("launch_strip"), name.endsWith("_followed"));
        LockedCraftPreview.showForTests(null);
        PinnedList.clear();
        SeenChests.forgetForTests();
        if (!name.startsWith("hologram") && !mc.player.blockPosition().closerThan(base, 3)) {
            stand(mc, base, homeYaw, homePitch, ItemStack.EMPTY);
        }
        var inventory = mc.player.getInventory();
        // a sheet lists every machine in creative, not what most players see
        GameType mode = name.startsWith(SHEET) ? GameType.SURVIVAL : GameType.CREATIVE;
        mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().setGameMode(mode));
        if (name.startsWith(SHEET)) {
            sheet(mc, inventory, name.substring(SHEET.length()));
            return;
        }
        if (name.startsWith(LESSON)) {
            int last = name.lastIndexOf('_');
            if (!LessonScreen.openForTests("lessons/" + name.substring(LESSON.length(), last), Integer.parseInt(name.substring(last + 1)) - 1)) {
                throw new IllegalStateException("No lesson for " + name);
            }
            return;
        }
        switch (name) {
            case "space_elevator", "space_elevator_build", "space_elevator_first_goal", "space_elevator_noyau", "space_elevator_noyau_goal", "space_elevator_module_left", "space_elevator_module_early", "space_elevator_module_early_next", "space_elevator_module_now", "space_elevator_module_now_next", "space_elevator_next", "space_elevator_change", "space_elevator_long", "space_elevator_tour", "space_elevator_step",
                 "space_elevator_step_ready", "space_elevator_ready", "space_elevator_away", "space_elevator_loading", "space_elevator_colours" -> {
                boolean build = name.equals("space_elevator_build");
                boolean away = name.equals("space_elevator_away"), loading = name.equals("space_elevator_loading"), isPainting = name.equals("space_elevator_colours"), flies = away || loading || isPainting || name.equals("space_elevator_ready");
                boolean ready = loading || name.endsWith("_ready");
                boolean needsGoal = name.equals("space_elevator_noyau_goal"), noyau = needsGoal || name.equals("space_elevator_noyau"), isLong = name.equals("space_elevator_long"), moduleLeft = name.equals("space_elevator_module_left"), isEarly = name.startsWith("space_elevator_module_early"), hasEnough = moduleLeft || name.startsWith("space_elevator_module_now");
                BlockPos pos = base.offset(-2, 0, -6);
                if (mc.level.getBlockEntity(pos) instanceof SpaceElevatorBlockEntity elevator) {
                    elevator.assumeBuilt(noyau || isEarly || hasEnough || isLong || flies ? ElevatorPhases.LAST : build ? ElevatorPhases.TOWER : ElevatorPhases.FOUNDATION);
                    elevator.paint(TeamColour.ORANGE);
                    long now = mc.level.getGameTime();
                    elevator.pad().setShow(away ? RocketShow.at(RocketShow.Size.ORDINARY, elevator.pad().level(), now - 400) : null);
                    elevator.pad().goal(false, now);
                    elevator.pad().goal(loading, now - 80);
                    elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
                    elevator.itemHandler.setStackInSlot(1, new ItemStack(Items.COPPER_INGOT, ready ? 32 : 20));
                    elevator.itemHandler.setStackInSlot(2, ready ? new ItemStack(Items.REDSTONE, 16) : new ItemStack(Items.IRON_BLOCK, build ? 8 : 0));
                    elevator.itemHandler.setStackInSlot(3, new ItemStack(Items.SMOOTH_STONE, build ? 40 : 0));
                }
                if (name.equals("space_elevator_first_goal") && mc.level.getBlockEntity(pos) instanceof SpaceElevatorBlockEntity elevator) {
                    realProgression = SyncedProgressionState.get();
                    SyncedProgressionState.set(new ProgressionSnapshot(elevator.getLinkedProgressionId(), Set.of(), null, false, Set.of(), 1));
                }
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                SpaceElevatorMenu.writeOpenData(buf, pos, switch (name) {
                    case "space_elevator_module_left" -> ElevatorGoal.choose(List.of());
                    case "space_elevator_first_goal", "space_elevator_next", "space_elevator_module_early_next", "space_elevator_module_now_next" -> ElevatorGoal.choose(demoNextGoals());
                    case "space_elevator_tour" -> ElevatorGoal.tour();
                    case "space_elevator_change", "space_elevator_ready", "space_elevator_away", "space_elevator_loading" -> ElevatorGoal.target(demoMilestone(), demoNextGoals());
                    case "space_elevator_long" -> ElevatorGoal.target(longMilestone(), demoNextGoals());
                    default -> ElevatorGoal.target(demoMilestone());
                });
                SpaceElevatorMenu elevatorMenu = new SpaceElevatorMenu(1, inventory, buf);
                if (noyau || isEarly || hasEnough) {
                    elevatorMenu.showModule(needsGoal ? new StageModule(3, 1, 12, 0.4, List.of(new StageModule.Part("arffornia:matrix_core", 32, 0)))
                            : new StageModule(1, hasEnough ? 7 : 4, 7, 0.8, List.of(new StageModule.Part("arffornia:seed_core", 32, 12))), needsGoal ? say("Ore, Tripled", "Minerai triplé").getString() : null);
                }
                SpaceElevatorScreen screen = new SpaceElevatorScreen(elevatorMenu, inventory,
                        Component.translatable("block.arffornia.space_elevator"));
                open(mc, screen);
                screen.showBuildTab(build || noyau || name.equals("space_elevator_first_goal"));
                screen.showColours(isPainting);
                if (name.equals("space_elevator_change")) {
                    screen.showOtherGoals();
                }
                if (name.startsWith("space_elevator_step")) {
                    TutorialClient.INSTANCE.showForTests(TutorialScreenTestRun.demoStep(), 0, 0, 0);
                    TutorialClient.INSTANCE.action(new ClientboundTutorialActionPacket("highlight", "{\"target\":{\"widget\":\"launch\"}}", Optional.empty()));
                }
            }
            case "site_toast" -> SiteToast.show(new ClientboundSiteNoticePacket(ElevatorPhases.LAST, 2, true));
            case "team_news" -> SiteToast.show(new ClientboundTeamNewsPacket(new ItemStack(ModItems.CRATE_KEY.get()), Component.translatable("toast.arffornia.stage_key.title", 2),
                    List.of(Component.translatable("toast.arffornia.stage_key"))));
            case "recap", "recap_post" -> RecapToast.showForTests(demoRecap(), name.equals("recap"));
            case "recap_long", "recap_deliver" -> RecapToast.showForTests(new ClientboundRecapPacket(List.of(
                    say("Your team completed “Automated steel production”, “First electricity” and 4 more goals. Thanks to Player_Two and Player_Three.",
                            "Ton équipe a terminé « Production d’acier automatisée », « Première électricité » et 4 autres objectifs. Merci à Joueur_Deux et Joueur_Trois.").getString(),
                    say("Contract of the week “Bread for the orbital crew”: 12 of 25 shares. One share earns the whole reward.",
                            "Contrat de la semaine « Du pain pour l’équipage orbital » : 12 parts sur 25. Une seule part donne toute la récompense.").getString()),
                    say("Next for your team: “Bigger ore processing”.", "Prochain objectif de ton équipe : « Traitement de minerai avancé ».").getString()), true);
            case "recap_chat" -> {
                mc.setScreen(new ChatScreen(""));
                RecapToast.showForTests(demoRecap(), true);
            }
            case "goal_line_gift" -> {
                SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.module());
                gift();
            }
            case "launch_strip_next", "launch_strip_next_landed" -> {
                LaunchStrip.showNextForTests(name.endsWith("_landed"));
                gift();
            }
            case "launch_strip" -> TutorialClient.INSTANCE.showForTests(TutorialScreenTestRun.demoStep(), 0, 0, 0);
            case "launch_strip_followed", "stage_title", "stage_title_busy", "stage_title_countdown" -> {
            }
            case "machine" -> {
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
                MachineMenu.writeOpenData(buf, MachineTypes.ALLOY_FURNACE.id(), base, new SlotLayout(3, 2), false, false);
                MachineMenu menu = new MachineMenu(1, inventory, buf);
                setData(menu, MachineData.PROGRESS, 420);
                setData(menu, MachineData.ENERGY_LOW, MachineData.low(12_000));
                setData(menu, MachineData.ENERGY_HIGH, MachineData.high(12_000));
                setData(menu, MachineData.CAPACITY_LOW, MachineData.low(40_000));
                setData(menu, MachineData.CAPACITY_HIGH, MachineData.high(40_000));
                setData(menu, MachineData.STATUS, MachineStatus.RUNNING.ordinal());
                menu.getSlot(0).set(new ItemStack(Items.COPPER_INGOT, 12));
                menu.getSlot(3).set(new ItemStack(ModItems.GUNMETAL_INGOT.get(), 5));
                open(mc, new MachineScreen(menu, inventory, Component.translatable("block.arffornia.alloy_furnace")));
            }
            case "smelter", "smelter_no_fuel", "smelter_empty", "smelter_turned" -> {
                // The open-machine Smelter: making blister steel, stopped with half a bath setting for lack of coal, or new and empty.
                boolean running = name.equals("smelter") || name.equals("smelter_turned");
                boolean empty = name.equals("smelter_empty");
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
                MachineMenu.writeOpenData(buf, MachineTypes.SMELTER.id(), base, new SlotLayout(3, 2), true, false);
                MachineMenu menu = new MachineMenu(1, inventory, buf);
                setData(menu, MachineData.PROGRESS, running ? 640 : empty ? 0 : 480);
                setData(menu, MachineData.STATUS, (running ? MachineStatus.RUNNING : empty ? MachineStatus.IDLE : MachineStatus.NO_ENERGY).ordinal());
                setData(menu, MachineData.BURN, running ? 700 : 0);
                if (!empty) {
                    menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT, 12));
                    menu.getSlot(1).set(new ItemStack(Items.CHARCOAL, 6));
                    menu.getSlot(3).set(new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 4));
                }
                if (running) {
                    menu.getSlot(5).set(new ItemStack(Items.COAL, 9));
                }
                MachineMotion.forcedArrival = false;
                open(mc, new SmelterScreen(menu, inventory, Component.translatable("block.arffornia.smelter")));
                if (name.equals("smelter_turned")) {
                    double x = mc.screen.width / 2.0;
                    double y = mc.screen.height * 0.35;
                    mc.screen.mouseClicked(x, y, 0);
                    mc.screen.mouseDragged(x + 150, y - 10, 0, 150, -10);
                    mc.screen.mouseReleased(x + 150, y - 10, 0);
                }
            }
            case "assembler", "assembler_no_fluid" -> {
                boolean lacksTar = name.equals("assembler_no_fluid");
                // Spec 028: a firebox Assembler making tarred planks: four inputs, the fuel slot and its flame, the tar tank.
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
                MachineMenu.writeOpenData(buf, MachineTypes.ASSEMBLER.id(), base, new SlotLayout(4, 2), true, true);
                MachineMenu menu = new MachineMenu(1, inventory, buf);
                setData(menu, MachineData.PROGRESS, lacksTar ? 0 : 420);
                setData(menu, MachineData.CAPACITY_LOW, MachineData.low(20_000));
                setData(menu, MachineData.CAPACITY_HIGH, MachineData.high(20_000));
                setData(menu, MachineData.STATUS, (lacksTar ? MachineStatus.NO_FLUID : MachineStatus.RUNNING).ordinal());
                setData(menu, MachineData.MISSING_FLUID, lacksTar ? BuiltInRegistries.FLUID.getId(ModFluids.WOOD_TAR.get()) : 0);
                setData(menu, MachineData.BURN, 600);
                setData(menu, MachineData.FLUID_AMOUNT, lacksTar ? 0 : 2_500);
                setData(menu, MachineData.FLUID_CAPACITY, 4_000);
                setData(menu, MachineData.FLUID_ID, BuiltInRegistries.FLUID.getId(ModFluids.WOOD_TAR.get()));
                menu.getSlot(0).set(new ItemStack(Items.OAK_PLANKS, 12));
                menu.getSlot(4).set(new ItemStack(ModItems.TARRED_PLANK.get(), 8));
                menu.getSlot(6).set(new ItemStack(Items.COAL, 5));
                open(mc, new MachineScreen(menu, inventory, Component.translatable("block.arffornia.assembler")));
            }
            case "assembler_locked", "assembler_extra_items", "assembler_recipes", "assembler_recipes_many" -> {
                // Locked on the pressurised frame while its plates are on their way, or with paper in the way; or choosing among the recipes.
                boolean isExtra = name.equals("assembler_extra_items"), isChoosing = name.startsWith("assembler_recipes");
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
                MachineMenu.writeOpenData(buf, MachineTypes.ASSEMBLER.id(), base, new SlotLayout(4, 2), true, true);
                MachineMenu menu = new MachineMenu(1, inventory, buf);
                List<ResourceLocation> recipes = MachineRecipe.allOf(mc.level.getRecipeManager(), MachineTypes.ASSEMBLER.id()).stream().map(RecipeHolder::id).toList();
                setData(menu, MachineData.RECIPE, isChoosing ? 0 : 1 + recipes.indexOf(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "assembler/pressure_frame")));
                setData(menu, MachineData.STATUS, (isExtra ? MachineStatus.EXTRA_ITEMS : MachineStatus.IDLE).ordinal());
                setData(menu, MachineData.FLUID_CAPACITY, 4_000);
                menu.getSlot(0).set(new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 3));
                menu.getSlot(1).set(isExtra ? new ItemStack(Items.PAPER, 4) : new ItemStack(ModItems.GUNMETAL_INGOT.get()));
                menu.getSlot(6).set(new ItemStack(Items.COAL, 5));
                MachineScreen screen = new MachineScreen(menu, inventory, Component.translatable("block.arffornia.assembler"));
                open(mc, screen);
                if (isChoosing) {
                    screen.showRecipesForTests(name.endsWith("_many") ? 40 : 24);
                }
            }
            case "settling_tank" -> {
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
                buf.writeBlockPos(base);
                SettlingTankMenu menu = new SettlingTankMenu(1, inventory, buf);
                setData(menu, SettlingTankMenu.AMOUNT_LOW, MachineData.low(24_000));
                setData(menu, SettlingTankMenu.AMOUNT_HIGH, MachineData.high(24_000));
                setData(menu, SettlingTankMenu.CAPACITY_LOW, MachineData.low(64_000));
                setData(menu, SettlingTankMenu.CAPACITY_HIGH, MachineData.high(64_000));
                setData(menu, SettlingTankMenu.FLUID, BuiltInRegistries.FLUID.getId(Fluids.WATER));
                setData(menu, SettlingTankMenu.PROGRESS, 300);
                setData(menu, SettlingTankMenu.STATUS, MachineStatus.RUNNING.ordinal());
                setData(menu, SettlingTankMenu.WIDTH, 5);
                setData(menu, SettlingTankMenu.HEIGHT, 4);
                setData(menu, SettlingTankMenu.DEPTH, 5);
                open(mc, new SettlingTankScreen(menu, inventory, Component.translatable("block.arffornia.settling_tank")));
            }
            case "structure_smelter" -> StructurePageShot.open("smelter", ModBlocks.FIREBOX.get());
            case "structure_settling_tank" -> StructurePageShot.open("settling_tank", Blocks.GLASS);
            case "structure_alloy_furnace" -> StructurePageShot.open("alloy_furnace", ModBlocks.MOLTEN_CHANNEL.get());
            case "structure_spectrometer" -> StructurePageShot.open("spectrometer", ModBlocks.SPECTROMETER_CORE.get());
            case "hologram_lone" -> lookAtController(mc, LONE, 3, new ItemStack(ModBlocks.MACHINE_CASING.get()));
            case "hologram_half_built" -> lookAtController(mc, HALF_BUILT, 3, new ItemStack(Items.BRICKS));
            case "hologram_wrench" -> {
                lookAtController(mc, LONE, 3, new ItemStack(ModItems.WRENCH.get()));
                inventory.setItem(1, new ItemStack(Items.BRICKS, 20));
                inventory.setItem(2, new ItemStack(ModBlocks.MACHINE_CASING.get(), 20));
            }
            case "hologram_buried" -> lookAtController(mc, BURIED, 18, new ItemStack(ModItems.WRENCH.get()));
            case "crafting_locked" -> {
                CraftingMenu menu = new CraftingMenu(1, inventory);
                for (int slot : new int[]{1, 2, 3, 4, 6, 7, 8, 9}) {
                    menu.getSlot(slot).set(new ItemStack(Items.OAK_PLANKS));
                }
                menu.getSlot(5).set(new ItemStack(Items.STICK));
                LockedCraftPreview.showForTests(new LockedCraftPreview.Locked(new ItemStack(Items.CAMPFIRE),
                        Component.translatable("gui.arffornia.staged.locked_milestone", say("First power", "Première énergie"))));
                open(mc, new CraftingScreen(menu, inventory, Blocks.CRAFTING_TABLE.getName()));
            }
            case "pylon" -> PylonScreen.show(new ClientboundPylonScreenPacket(base, Component.translatable("block.arffornia.accelerator_pylon_mk2"),
                    PylonRole.BOOSTER, 3, 4, 60, Optional.of(base.offset(12, 0, 4)), List.of(base.offset(-8, 0, 0), base.offset(8, 0, 0)), 0b111));
            case "crate_preview" -> CratePreviewScreen.open(demoCrate());
            case "achievements" -> {
                Achievements.useCatalogue(AchievementCatalogue.bundled());
                AchievementsScreen.open(Achievements.screenFor(AchievementScreenTestRun.demoState(), mc.options.languageCode));
            }
            case "tutorial_menu" -> mc.setScreen(new TutorialMenuScreen(TutorialScreenTestRun.demoMenu("tutorials"), "tutorials"));
            case "tutorial_menu_late" -> {
                TutorialMenuScreen menu = new TutorialMenuScreen(null, "tutorials");
                mc.setScreen(menu);
                // The server answers once the "Loading" line has been drawn a few times.
                CompletableFuture.runAsync(() -> menu.update(TutorialScreenTestRun.demoMenu("tutorials")), CompletableFuture.delayedExecutor(150, TimeUnit.MILLISECONDS, mc));
            }
            case "tutorial_menu_playing" -> mc.setScreen(new TutorialMenuScreen(TutorialScreenTestRun.demoMenuPlaying(), "tutorials"));
            case "tutorial_menu_member" -> mc.setScreen(new TutorialMenuScreen(TutorialScreenTestRun.demoMenuPlaying(TutorialScreenTestRun.DEMO_LEADER), "tutorials"));
            case "welcome" -> mc.setScreen(WelcomeScreen.forTests());
            case "tutorial_card" -> mc.setScreen(TutorialCardScreen.forTests(TutorialCardScreen.Kind.ROOM_READY, say("The tour", "La visite"), 30));
            case "tutorial_card_resume" -> mc.setScreen(TutorialCardScreen.forTests(TutorialCardScreen.Kind.RESUME, say("First steps", "Premiers pas"), 0));
            case "tutorial_card_teleport" -> mc.setScreen(TutorialCardScreen.forTests(TutorialCardScreen.Kind.TELEPORT, say("Alexandrina_42", "Alexandrina_42"), 0));
            case "help", "help_search", "help_followed" -> {
                HelpScreen help = new HelpScreen();
                mc.setScreen(help);
                help.ask(!name.equals("help_search") ? "" : say("make electricity", "avoir de l'électricité").getString());
            }
            case "paths" -> mc.setScreen(new PathScreen(paths(ClientboundPathsPacket.Status.OPEN, false)));
            case "paths_quests" -> mc.setScreen(new PathScreen(paths(ClientboundPathsPacket.Status.OPEN, true)));
            case "paths_chosen" -> mc.setScreen(new PathScreen(paths(ClientboundPathsPacket.Status.CHOSEN, true)));
            case "paths_change" -> mc.setScreen(new PathScreen(paths(ClientboundPathsPacket.Status.OPEN, true)).changing("frontier"));
            case "quest_toasts" -> {
                mc.getToasts().addToast(new AchievementToast(new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.QUEST, new ItemStack(Items.CLOCK),
                        "bronze", say("Small gears", "Petits rouages"), Component.translatable("toast.arffornia.quest.gain", 50, 30))));
                mc.getToasts().addToast(new AchievementToast(new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.LEVEL, new ItemStack(Items.PISTON),
                        "gold", say("Mechanic", "Mécanicien"), Component.empty())));
            }
            case "problem_report" -> mc.setScreen(new ProblemReportScreen(""));
            case "problem_report_limit" -> mc.setScreen(ProblemReportScreen.forTests(say("My Smelter stopped in the middle of a batch and never starts again, even after I broke the controller and built it a second time.",
                    "Mon four s'est arrêté au milieu d'une fournée et ne repart plus, même après avoir cassé le contrôleur et tout reconstruit une seconde fois.").getString(), Status.LIMIT, 42));
            case "problem_report_sent" -> mc.setScreen(ProblemReportScreen.forTests("", Status.SENT, 1204));
            case "pause", "pause_tutorial" -> {
                TutorialClient.INSTANCE.showForTests(name.equals("pause") ? null : TutorialScreenTestRun.demoStep(), 0, 0, 0);
                mc.setScreen(new PauseScreen(true));
            }
            case "beginner_keys" -> mc.setScreen(new BeginnerKeysScreen());
            case "beginner_keys_missing" -> {
                Keybindings.OPEN_GRAPH_KEY.setKey(InputConstants.UNKNOWN);
                mc.setScreen(new BeginnerKeysScreen());
            }
            case "progression_unavailable" -> mc.setScreen(WebProgressionScreen.forTests(false));
            case "progression_offline" -> mc.setScreen(WebProgressionScreen.forTests(true));
            case "hud_recipe" -> {
                SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.milestone(say("Basic Smelting", "Fonte de base")));
                TutorialClient.INSTANCE.showForTests(new ClientboundTutorialStepPacket("arffornia:first_steps", say("First steps", "Premiers pas"), 1, 4,
                        say("Craft a piston", "Fabrique un piston"), Optional.of(say("The tracker lists what is missing.", "Le suivi liste ce qui manque.")),
                        new ItemStack(net.minecraft.world.item.Items.PISTON), "item_crafted", true, ""), 0, 0, 0);
                TutorialClient.INSTANCE.action(new ClientboundTutorialActionPacket("hud", "{\"progress\":\"recipe:minecraft:piston\"}", Optional.empty()));
            }
            case "pin_blocks" -> {
                SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.milestone(say("Basic Smelting", "Fonte de base")));
                carry(inventory, name);
                PinnedList.pinForTests("smelter");
            }
            case "goal_line_choose", "goal_line_followed" -> SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.choose());
            case "goal_line_deliver" -> {
            }
            case "goal_line_lesson" -> SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.lesson(Component.translatable("tutorial.arffornia.first_line.title")));
            case "goal_line_module" -> SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.module());
            case "goal_line_tour" -> SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.tour());
            case "hud", "hud_pointed", "hud_folded" -> {
                SyncedProgressionState.setGoal(ClientboundUpdateTargetNamePacket.milestone(say("Basic Smelting", "Fonte de base")));
                TutorialClient.INSTANCE.showForTests(TutorialScreenTestRun.demoStep(), 0, 0, 0);
                if (name.equals("hud_pointed")) {
                    TutorialClient.INSTANCE.pointAtStep();
                }
            }
            case "toast_night" -> mc.getToasts().addToast(new TipToast(new ItemStack(Items.DIRT), Component.translatable("tutorial.arffornia.field_guide.night.text"), "basics"));
            case "toast_basics" -> mc.getToasts().addToast(new TipToast(new ItemStack(Items.CHEST), KeyText.expand(Component.translatable("tutorial.arffornia.field_guide.grave.text")), "basics"));
            case "toast" -> mc.getToasts().addToast(new TipToast(ItemStack.EMPTY,
                    Component.translatable("gui.arffornia.tutorial.welcome.closed_tip",
                    fr.thegostsniperfr.arffornia.client.tutorial.KeyText.key(fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys.MENU.getName())), false));
            default -> {
                if (!name.startsWith(GlyphProbeScreen.PREFIX)) {
                    throw new IllegalStateException("unknown screen " + name);
                }
                mc.setScreen(new GlyphProbeScreen(name.substring(GlyphProbeScreen.PREFIX.length())));
            }
        }
        if (UNDER_TOASTS.contains(name)) {
            mc.getToasts().addToast(new TipToast(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()),
                    say("Place it on the pad, then open it to pick your first goal.", "Pose-le sur le socle, puis ouvre-le pour choisir ton premier objectif."), false));
            mc.getToasts().addToast(new AchievementToast(new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.UNLOCKED,
                    new ItemStack(Items.FURNACE), "gold", say("Some assembly required", "Montage requis"), Component.empty())));
        }
    }

    private static void setData(AbstractContainerMenu menu, int id, int value) {
        menu.setData(id, value);
    }

    /** Stands three blocks in front of a controller and looks at it with {@code held} in hand. */
    private static void lookAtController(Minecraft mc, BlockPos controller, float pitch, ItemStack held) {
        stand(mc, base.offset(controller.getX(), 0, controller.getZ() + 4), 180, pitch, held);
    }

    private static void stand(Minecraft mc, BlockPos pos, float yaw, float pitch, ItemStack held) {
        mc.getSingleplayerServer().execute(() -> {
            var player = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
            player.getInventory().setItem(player.getInventory().selected, held);
            player.teleportTo(player.serverLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, pitch);
        });
    }

    private static void open(Minecraft mc, Screen screen) {
        mc.setScreen(screen);
    }

    private static List<ElevatorGoal.Next> demoNextGoals() {
        return List.of(new ElevatorGoal.Next("tutorial/water_power", say("Water power", "La force de l'eau").getString(), "minecraft:water_bucket",
                        itemIds("copper", 24), Map.of("minecraft:iron_ingot", 190, "minecraft:copper_ingot", 47, "minecraft:redstone", 64)),
                new ElevatorGoal.Next("tutorial/first_electricity", say("First electricity", "Première électricité").getString(), "minecraft:redstone_lamp",
                        itemIds("lamp", 3), Map.of("minecraft:redstone", 64)),
                new ElevatorGoal.Next("tutorial/ore_doubling", say("Ore doubling", "Doubler ses minerais").getString(), "minecraft:raw_iron", List.of(), Map.of()),
                new ElevatorGoal.Next("tutorial/first_storage", say("First storage network", "Premier stockage en réseau").getString(), "minecraft:chest", List.of(), Map.of()));
    }

    /** Up to {@code count} vanilla items whose name holds {@code part}. */
    private static List<String> itemIds(String part, int count) {
        return BuiltInRegistries.ITEM.keySet().stream().filter(id -> id.getNamespace().equals("minecraft") && id.getPath().contains(part)).limit(count)
                .map(ResourceLocation::toString).toList();
    }

    /** A goal at the far end of what the website allows: many unlocks, more things to deliver than quays. */
    private static ArfforniaApiDtos.MilestoneDetails longMilestone() {
        return new ArfforniaApiDtos.MilestoneDetails(8, "long", say("Up on the Scaffold again", "Encore sur l'échafaudage").getString(), "", 2, 2, 40,
                itemIds("stone", 70).stream().map(id -> new ArfforniaApiDtos.MilestoneUnlock(id, id, null)).toList(),
                Stream.of("iron_ingot", "copper_ingot", "redstone", "gold_ingot", "quartz", "exposed_cut_copper_stairs")
                        .map(id -> new ArfforniaApiDtos.MilestoneRequirement("minecraft:" + id, id, 190)).toList());
    }

    private static ArfforniaApiDtos.MilestoneDetails demoMilestone() {
        return new ArfforniaApiDtos.MilestoneDetails(7, "basic_smelting", say("Basic Smelting", "Fonte de base").getString(), "", 2, 2, 40,
                List.of(new ArfforniaApiDtos.MilestoneUnlock("minecraft:furnace", "Furnace", null),
                        new ArfforniaApiDtos.MilestoneUnlock("minecraft:blast_furnace", "Blast Furnace", null),
                        new ArfforniaApiDtos.MilestoneUnlock("minecraft:smoker", "Smoker", null),
                        new ArfforniaApiDtos.MilestoneUnlock("minecraft:hopper", "Hopper", null),
                        new ArfforniaApiDtos.MilestoneUnlock("minecraft:piston", "Piston", null)),
                List.of(new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron Ingot", 64),
                        new ArfforniaApiDtos.MilestoneRequirement("minecraft:copper_ingot", "Copper Ingot", 32),
                        new ArfforniaApiDtos.MilestoneRequirement("minecraft:redstone", "Redstone", 16)));
    }

    private static ClientboundCratePreviewPacket demoCrate() {
        List<ClientboundCratePreviewPacket.Entry> entries = List.of(
                new ClientboundCratePreviewPacket.Entry(new ItemStack(Items.IRON_INGOT), 0.4f, 8, 16, CrateRarity.COMMON),
                new ClientboundCratePreviewPacket.Entry(new ItemStack(Items.COPPER_INGOT), 0.25f, 16, 32, CrateRarity.COMMON),
                new ClientboundCratePreviewPacket.Entry(new ItemStack(Items.REDSTONE), 0.15f, 16, 16, CrateRarity.UNCOMMON),
                new ClientboundCratePreviewPacket.Entry(new ItemStack(Items.DIAMOND), 0.12f, 1, 3, CrateRarity.RARE),
                new ClientboundCratePreviewPacket.Entry(new ItemStack(Items.EMERALD), 0.05f, 2, 4, CrateRarity.RARE),
                new ClientboundCratePreviewPacket.Entry(new ItemStack(Items.NETHERITE_SCRAP), 0.025f, 1, 1, CrateRarity.LEGENDARY),
                new ClientboundCratePreviewPacket.Entry(new ItemStack(Items.ELYTRA), 0.005f, 1, 1, CrateRarity.LEGENDARY));
        List<ClientboundCratePreviewPacket.Day> week = new ArrayList<>();
        for (int day = 1; day <= 7; day++) {
            week.add(new ClientboundCratePreviewPacket.Day(day, day == 7 ? List.of(new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.EMERALD, 4))
                    : List.of(new ItemStack(day % 2 == 0 ? Items.GOLD_INGOT : Items.IRON_INGOT, 4 * day))));
        }
        return new ClientboundCratePreviewPacket(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "streak"),
                say("Streak crate", "Caisse de série"), CrateRarity.RARE, entries, true,
                Optional.of(new ClientboundCratePreviewPacket.Calendar(3, 5, 4, week)));
    }

    /** Clickable things nobody recorded while drawing: vanilla widgets and container slots. */
    private static void targets(Screen screen) {
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget widget && !(child instanceof AbstractStringWidget) && widget.visible) {
                float fit = screen instanceof fr.thegostsniperfr.arffornia.client.gui.FitScreen fitted ? fitted.fitScale() : 1;
                GuiLint.target(child instanceof GuiLint.Surface ? "surface" : "widget", widget.getX() * fit, widget.getY() * fit, widget.getWidth() * fit, widget.getHeight() * fit,
                        widget.getMessage().getString());
            }
        }
        if (screen instanceof AbstractContainerScreen<?> container) {
            for (Slot slot : container.getMenu().slots) {
                if (slot.isActive()) {
                    GuiLint.target("slot", container.getGuiLeft() + slot.x, container.getGuiTop() + slot.y, 16, 16, "");
                }
            }
        }
    }

    private static void write(Minecraft mc) throws Exception {
        if (mc.screen != null) {
            targets(mc.screen);
        }
        Config config = config();
        Path dir = Path.of(System.getProperty(GuiLint.PROPERTY), mc.options.languageCode, config.name());
        Files.createDirectories(dir);
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(dir.resolve(screen() + ".png"));
        }
        Window window = mc.getWindow();
        JsonObject doc = new JsonObject();
        doc.addProperty("screen", screen());
        doc.addProperty("config", config.name());
        doc.addProperty("lang", mc.options.languageCode);
        doc.addProperty("windowWidth", window.getWidth());
        doc.addProperty("windowHeight", window.getHeight());
        doc.addProperty("guiScale", window.getGuiScale());
        doc.addProperty("guiWidth", window.getGuiScaledWidth());
        doc.addProperty("guiHeight", window.getGuiScaledHeight());
        doc.addProperty("screenClass", mc.screen == null ? "hud" : mc.screen.getClass().getName());
        JsonArray boxes = new JsonArray();
        for (GuiLint.Box box : GuiLint.boxes()) {
            boxes.add(GSON.toJsonTree(box));
        }
        doc.add("boxes", boxes);
        JsonArray glyphs = new JsonArray();
        for (GuiLint.Glyph glyph : GuiLint.takeGlyphs()) {
            glyphs.add(GSON.toJsonTree(glyph));
        }
        doc.add("glyphs", glyphs);
        JsonArray required = new JsonArray();
        if (screen().startsWith("hud") && !screen().equals("hud_folded")) {
            JsonObject menuKey = new JsonObject();
            menuKey.addProperty("kind", "keycap");
            menuKey.addProperty("text", fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys.MENU.getTranslatedKeyMessage().getString());
            menuKey.addProperty("why", "the tracker's menu key hint, the way back for a lost player (REC-01)");
            required.add(menuKey);
        } else if (screen().startsWith("space_elevator_step")) {
            JsonObject tracker = new JsonObject();
            tracker.addProperty("kind", "tracker");
            tracker.addProperty("text", "");
            tracker.addProperty("why", "the tour's step, which fits beside or over the Space Elevator at every scale shot here");
            required.add(tracker);
        }
        doc.add("required", required);
        if (UNDER_TOASTS.contains(screen())) {
            doc.addProperty("toasts", TOASTS);
            // The tutorial menu holds its tip until it closes, so only the achievement toast is due there.
            int due = screen().equals("tutorial_menu") ? TOASTS - 1 : TOASTS;
            doc.addProperty("toastsDrawn", config.width() == 1920 && config.scale() <= 2 ? due : 0);
        }
        Files.writeString(dir.resolve(screen() + ".json"), GSON.toJson(doc));
        Arffornia.LOGGER.info("GUI lint: {} {} ({} boxes)", config.name(), screen(), boxes.size());
    }
}
