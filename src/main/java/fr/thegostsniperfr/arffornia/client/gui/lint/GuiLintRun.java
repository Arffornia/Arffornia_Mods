package fr.thegostsniperfr.arffornia.client.gui.lint;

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
import fr.thegostsniperfr.arffornia.client.ClientProgressionData;
import fr.thegostsniperfr.arffornia.client.accelerator.PylonScreen;
import fr.thegostsniperfr.arffornia.client.achievement.AchievementScreenTestRun;
import fr.thegostsniperfr.arffornia.client.achievement.AchievementToast;
import fr.thegostsniperfr.arffornia.client.achievement.AchievementsScreen;
import fr.thegostsniperfr.arffornia.client.crate.CratePreviewScreen;
import fr.thegostsniperfr.arffornia.client.recipe.LockedCraftPreview;
import fr.thegostsniperfr.arffornia.client.screen.MachineScreen;
import fr.thegostsniperfr.arffornia.client.screen.SettlingTankScreen;
import fr.thegostsniperfr.arffornia.client.screen.SpaceElevatorScreen;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialMenuScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.tutorial.TipToast;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCardScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.WelcomeScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialScreenTestRun;
import fr.thegostsniperfr.arffornia.crate.CrateRarity;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineType;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankMenu;
import fr.thegostsniperfr.arffornia.multiblock.MachinePorts;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundCratePreviewPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPylonScreenPacket;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import io.netty.buffer.Unpooled;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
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
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntConsumer;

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
    private static final List<String> SCREENS = only(List.of("space_elevator", "space_elevator_build", "machine", "smelter_full", "smelter_no_fuel",
            "smelter_no_tank", "smelter_rotation", "smelter_slow", "smelter_ready", "smelter_status", "smelter_ports", "smelter_ports_scroll", "alloy_furnace", "assembler", "assembler_missing", "tunnel_kiln", "injector", "settling_tank", "pylon", "crate_preview",
            "crafting_locked",
            "achievements", "tutorial_menu", "tutorial_menu_playing", "tutorial_menu_member", "welcome", "tutorial_card", "tutorial_card_resume", "tutorial_card_teleport", "hud", "hud_recipe", "toast", "glyph_probe_display", "glyph_probe_ui",
            "glyph_probe_label", "glyph_probe_body", "glyph_probe_strong"));
    /**
     * Screens shot under a tip and an achievement toast: a toast must not cover their controls (#159). The HUD stays
     * off in these shots (toasts only draw while the GUI is shown, so the HUD layers are cancelled instead).
     */
    private static final Set<String> UNDER_TOASTS = Set.of("space_elevator", "machine", "smelter_no_fuel", "assembler", "settling_tank", "pylon", "crate_preview",
            "achievements", "tutorial_menu");
    private static final int TOASTS = 2;
    private static final long TOAST_SETTLE_MAX_MS = 5000;
    private static final long SETTLE_MS = 900;
    private static final long WORLD_MS = 6000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private enum Phase { TITLE, LOADING, RESIZE, SETTLE, SHOOT, FRAMES }

    /**
     * {@code -Darffornia.guiLint.frames=<n>}: after the 1080p scale 3 shot of an animated screen, n more frames 100 ms
     * apart with its demo numbers moving ({@code <dir>/<lang>/anim/<screen>_<k>.png}), for a GIF preview.
     */
    private static final int FRAMES = Integer.getInteger("arffornia.guiLint.frames", 0);
    private static final String FRAMES_CONFIG = "1080p-s3";
    private static final long FRAME_MS = 100;
    @Nullable
    private static IntConsumer animation;
    private static int frame;

    private static Phase phase = Phase.TITLE;
    private static int index;
    private static long at;
    private static boolean capturing;
    private static BlockPos base;

    private GuiLintRun() {
    }

    private static Config config() {
        return CONFIGS.get(index / SCREENS.size());
    }

    private static String screen() {
        return SCREENS.get(index % SCREENS.size());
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
        if (GuiLint.on() && index < CONFIGS.size() * SCREENS.size() && UNDER_TOASTS.contains(screen())) {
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
            Arffornia.LOGGER.error("GUI lint run failed at {} {}", index < CONFIGS.size() * SCREENS.size() ? config().name() : "-",
                    index < CONFIGS.size() * SCREENS.size() ? screen() : "-", e);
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
                GLFW.glfwSetCursorPos(window.getWindow(), 0, 0);
                prepare(mc, screen());
                at = Util.getMillis();
                phase = Phase.SETTLE;
            }
            case SETTLE -> {
                long waited = Util.getMillis() - at;
                // A slow frame can leave a toast mid-slide when the timer ends: its quads are off the pixel grid.
                if (waited > SETTLE_MS && (!UNDER_TOASTS.contains(screen()) || !ToastClearance.sliding() || waited > TOAST_SETTLE_MAX_MS)) {
                    phase = Phase.SHOOT;
                }
            }
            case SHOOT -> {
                if (!capturing) {
                    return;
                }
                capturing = false;
                write(mc);
                if (FRAMES > 0 && animation != null && config().name().equals(FRAMES_CONFIG)) {
                    frame = 0;
                    animation.accept(0);
                    at = Util.getMillis();
                    phase = Phase.FRAMES;
                    return;
                }
                next(mc);
            }
            case FRAMES -> {
                if (Util.getMillis() - at < FRAME_MS) {
                    return;
                }
                Path dir = Path.of(System.getProperty(GuiLint.PROPERTY), mc.options.languageCode, "anim");
                Files.createDirectories(dir);
                try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                    image.writeToFile(dir.resolve(String.format(Locale.ROOT, "%s_%03d.png", screen(), frame)));
                }
                frame++;
                if (frame >= FRAMES) {
                    next(mc);
                    return;
                }
                animation.accept(frame);
                at = Util.getMillis();
            }
        }
    }

    private static void next(Minecraft mc) throws Exception {
        index++;
        if (index >= CONFIGS.size() * SCREENS.size()) {
            Path out = Path.of(System.getProperty(GuiLint.PROPERTY), mc.options.languageCode);
            Files.writeString(out.resolve("done.txt"), "ok\n");
            Runtime.getRuntime().halt(0);
        }
        phase = Phase.RESIZE;
    }

    private static void build(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        base = mc.player.blockPosition();
        server.execute(() -> {
            var level = server.overworld();
            level.setBlockAndUpdate(base.offset(-2, 0, -6), ModBlocks.SPACE_ELEVATOR.get().defaultBlockState());
            level.setDayTime(6000);
        });
    }

    private static Component say(String en, String fr) {
        return WebsiteText.of(Minecraft.getInstance().options.languageCode.startsWith("fr") ? fr : en);
    }

    private static void prepare(Minecraft mc, String name) {
        animation = null;
        mc.setScreen(null);
        mc.getToasts().clear();
        mc.options.hideGui = !name.startsWith("hud") && !name.equals("toast") && !UNDER_TOASTS.contains(name);
        mc.gui.getChat().clearMessages(false);
        TutorialClient.INSTANCE.showForTests(null, 0, 0, 0);
        LockedCraftPreview.showForTests(null);
        var inventory = mc.player.getInventory();
        switch (name) {
            case "space_elevator", "space_elevator_build" -> {
                boolean build = name.equals("space_elevator_build");
                BlockPos pos = base.offset(-2, 0, -6);
                if (mc.level.getBlockEntity(pos) instanceof SpaceElevatorBlockEntity elevator) {
                    elevator.assumeBuilt(ElevatorPhases.TOWER);
                    elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
                    elevator.itemHandler.setStackInSlot(1, new ItemStack(Items.COPPER_INGOT, 20));
                    elevator.itemHandler.setStackInSlot(2, new ItemStack(Items.IRON_BLOCK, 8));
                    elevator.itemHandler.setStackInSlot(3, new ItemStack(Items.SMOOTH_STONE, 40));
                }
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                buf.writeBlockPos(pos);
                buf.writeUtf(new Gson().toJson(demoMilestone()));
                buf.writeBoolean(false);
                SpaceElevatorScreen screen = new SpaceElevatorScreen(new SpaceElevatorMenu(1, inventory, buf), inventory,
                        Component.translatable("block.arffornia.space_elevator"));
                open(mc, screen);
                screen.showBuildTab(build);
            }
            case "machine", "smelter_full", "smelter_no_fuel", "smelter_no_tank", "smelter_rotation", "smelter_slow", "smelter_ready", "smelter_status", "smelter_ports", "smelter_ports_scroll" -> {
                // The coal-fired Smelter (spec 028) with its tar tank, working, then each state tied to a step.
                MachineStatus status = switch (name) {
                    case "smelter_full" -> MachineStatus.OUTPUT_FULL;
                    case "smelter_no_fuel", "smelter_slow" -> MachineStatus.NO_ENERGY;
                    case "smelter_no_tank" -> MachineStatus.NO_FLUID_PORT;
                    case "smelter_ready" -> MachineStatus.IDLE;
                    default -> MachineStatus.RUNNING;
                };
                boolean rotation = name.equals("smelter_rotation") || name.equals("smelter_slow");
                MachineMenu menu = machine(mc, MachineTypes.SMELTER, name.equals("smelter_ports_scroll"), !rotation, !name.equals("smelter_no_tank"), status,
                        status == MachineStatus.OUTPUT_FULL ? 900 : status == MachineStatus.NO_ENERGY ? 300 : 550,
                        status == MachineStatus.NO_ENERGY || rotation ? 0 : 600, rotation ? MachineData.DRIVE_ROTATION : MachineData.DRIVE_FUEL);
                setData(menu, MachineData.FLUID_AMOUNT, 750);
                setData(menu, MachineData.FLUID_CAPACITY, 4_000);
                setData(menu, MachineData.FLUID_ID, BuiltInRegistries.FLUID.getId(ModFluids.WOOD_TAR.get()));
                boolean idle = status == MachineStatus.IDLE;
                menu.getSlot(0).set(idle ? ItemStack.EMPTY : new ItemStack(Items.RAW_IRON, 12));
                if (idle) {
                    setData(menu, MachineData.PROGRESS, 0);
                }
                boolean full = status == MachineStatus.OUTPUT_FULL;
                menu.getSlot(3).set(new ItemStack(Items.IRON_INGOT, full ? 64 : 6));
                menu.getSlot(4).set(full ? new ItemStack(Items.IRON_INGOT, 64) : ItemStack.EMPTY);
                if (!rotation) {
                    menu.getSlot(5).set(status == MachineStatus.NO_ENERGY ? ItemStack.EMPTY : new ItemStack(Items.COAL, 5));
                }
                MachineScreen screen = new MachineScreen(menu, inventory, Component.translatable("block.arffornia.smelter"));
                open(mc, screen);
                if (name.equals("machine")) {
                    // one whole craft over the frames, tar rising in the tank as each ingot pours
                    animation = k -> {
                        setData(menu, MachineData.PROGRESS, k * MachineData.PROGRESS_SCALE / Math.max(1, FRAMES - 1));
                        setData(menu, MachineData.FLUID_AMOUNT, 400 + k * 2_800 / Math.max(1, FRAMES - 1));
                    };
                }
                if (name.equals("smelter_status") || name.startsWith("smelter_ports")) {
                    screen.openTab(name.equals("smelter_status") ? "status" : "ports");
                }
                if (name.equals("smelter_ports_scroll")) {
                    // more ports than rows: the scrollbar shows and the rows start further down the list
                    screen.scrollFlyout(3);
                }
            }
            case "alloy_furnace" -> {
                MachineMenu menu = machine(mc, MachineTypes.ALLOY_FURNACE, true, false, MachineStatus.RUNNING, 300, 700, MachineData.DRIVE_FUEL);
                menu.getSlot(0).set(new ItemStack(Items.RAW_COPPER, 18));
                menu.getSlot(1).set(new ItemStack(Items.RAW_GOLD, 3));
                menu.getSlot(5).set(new ItemStack(Items.COAL, 9));
                open(mc, new MachineScreen(menu, inventory, Component.translatable("block.arffornia.alloy_furnace")));
            }
            case "assembler" -> {
                // Spec 028: a firebox Assembler making tarred planks: four inputs, the fuel slot and its flame, the tar tank.
                MachineMenu menu = machine(mc, MachineTypes.ASSEMBLER, true, true, MachineStatus.RUNNING, 520, 600, MachineData.DRIVE_FUEL);
                setData(menu, MachineData.FLUID_AMOUNT, 2_500);
                setData(menu, MachineData.FLUID_CAPACITY, 4_000);
                setData(menu, MachineData.FLUID_ID, BuiltInRegistries.FLUID.getId(ModFluids.WOOD_TAR.get()));
                menu.getSlot(0).set(new ItemStack(Items.OAK_PLANKS, 12));
                menu.getSlot(4).set(new ItemStack(ModItems.TARRED_PLANK.get(), 8));
                menu.getSlot(6).set(new ItemStack(Items.COAL, 5));
                open(mc, new MachineScreen(menu, inventory, Component.translatable("block.arffornia.assembler")));
                // one craft over the frames: the tar bath draws the tank down
                animation = k -> {
                    setData(menu, MachineData.PROGRESS, k * MachineData.PROGRESS_SCALE / Math.max(1, FRAMES - 1));
                    setData(menu, MachineData.FLUID_AMOUNT, 3_600 - k * 2_400 / Math.max(1, FRAMES - 1));
                };
            }
            case "assembler_missing" -> {
                // The waxed wire recipe with its honeycomb missing: the ghost in the empty input, the title row asks for it.
                MachineMenu menu = machine(mc, MachineTypes.ASSEMBLER, true, true, MachineStatus.IDLE, 0, 600, MachineData.DRIVE_FUEL);
                setData(menu, MachineData.FLUID_AMOUNT, 0);
                setData(menu, MachineData.FLUID_CAPACITY, 4_000);
                menu.getSlot(0).set(new ItemStack(Items.COPPER_INGOT, 12));
                menu.getSlot(1).set(new ItemStack(Items.STRING, 8));
                menu.getSlot(6).set(new ItemStack(Items.COAL, 9));
                open(mc, new MachineScreen(menu, inventory, Component.translatable("block.arffornia.assembler")));
            }
            case "tunnel_kiln" -> {
                MachineMenu menu = machine(mc, MachineTypes.TUNNEL_KILN, false, false, MachineStatus.RUNNING, 450, 0, MachineData.DRIVE_ENERGY);
                setEnergy(menu, 24_000, 40_000);
                menu.getSlot(0).set(new ItemStack(Items.CLAY_BALL, 32));
                menu.getSlot(1).set(new ItemStack(Items.BRICK, 16));
                open(mc, new MachineScreen(menu, inventory, Component.translatable("block.arffornia.tunnel_kiln")));
            }
            case "injector" -> {
                MachineMenu menu = machine(mc, MachineTypes.INJECTOR, false, false, MachineStatus.RUNNING, 500, 0, MachineData.DRIVE_ENERGY);
                setEnergy(menu, 150_000, 200_000);
                menu.getSlot(0).set(new ItemStack(Items.REDSTONE, 16));
                menu.getSlot(1).set(new ItemStack(Items.GLOWSTONE_DUST, 4));
                open(mc, new MachineScreen(menu, inventory, Component.translatable("block.arffornia.particle_injector")));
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
                animation = k -> setData(menu, SettlingTankMenu.PROGRESS, k * MachineData.PROGRESS_SCALE / Math.max(1, FRAMES - 1));
            }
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
            case "tutorial_menu_playing" -> mc.setScreen(new TutorialMenuScreen(TutorialScreenTestRun.demoMenuPlaying(), "tutorials"));
            case "tutorial_menu_member" -> mc.setScreen(new TutorialMenuScreen(TutorialScreenTestRun.demoMenuPlaying(TutorialScreenTestRun.DEMO_LEADER), "tutorials"));
            case "welcome" -> mc.setScreen(WelcomeScreen.forTests());
            case "tutorial_card" -> mc.setScreen(TutorialCardScreen.forTests(TutorialCardScreen.Kind.ROOM_READY, say("The tour", "La visite"), 30));
            case "tutorial_card_resume" -> mc.setScreen(TutorialCardScreen.forTests(TutorialCardScreen.Kind.RESUME, say("First steps", "Premiers pas"), 0));
            case "tutorial_card_teleport" -> mc.setScreen(TutorialCardScreen.forTests(TutorialCardScreen.Kind.TELEPORT, say("Alexandrina_42", "Alexandrina_42"), 0));
            case "hud_recipe" -> {
                ClientProgressionData.currentMilestoneTarget = say("Basic Smelting", "Fonte de base");
                TutorialClient.INSTANCE.showForTests(new ClientboundTutorialStepPacket("arffornia:first_steps", say("First steps", "Premiers pas"), 1, 4,
                        say("Craft a piston", "Fabrique un piston"), Optional.of(say("The tracker lists what is missing.", "Le suivi liste ce qui manque.")),
                        new ItemStack(net.minecraft.world.item.Items.PISTON), "item_crafted", true, ""), 0, 0, 0);
                TutorialClient.INSTANCE.action(new ClientboundTutorialActionPacket("hud", "{\"progress\":\"recipe:minecraft:piston\"}", Optional.empty()));
            }
            case "hud" -> {
                ClientProgressionData.currentMilestoneTarget = say("Basic Smelting", "Fonte de base");
                TutorialClient.INSTANCE.showForTests(TutorialScreenTestRun.demoStep(), 0, 0, 0);
            }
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

    /** A machine menu as the server would open it, with demo numbers: progress and burn in thousandths. */
    private static MachineMenu machine(Minecraft mc, MachineType type, boolean fuel, boolean tank, MachineStatus status, int progress, int burn,
                                       int drive) {
        return machine(mc, type, false, fuel, tank, status, progress, burn, drive);
    }

    private static MachineMenu machine(Minecraft mc, MachineType type, boolean manyPorts, boolean fuel, boolean tank, MachineStatus status,
                                       int progress, int burn, int drive) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
        // the Smelter's ports as the GameTest structure has them; the last one switched off with the Wrench
        List<MachinePorts.Entry> ports = type == MachineTypes.SMELTER ? List.of(new MachinePorts.Entry(PortKind.ITEM_INPUT, Direction.UP),
                new MachinePorts.Entry(PortKind.FIREBOX, Direction.NORTH), new MachinePorts.Entry(PortKind.ITEM_OUTPUT, Direction.WEST),
                new MachinePorts.Entry(PortKind.FLUID_OUTPUT, Direction.EAST)) : List.of();
        if (manyPorts) {
            List<MachinePorts.Entry> all = new ArrayList<>();
            for (int i = 0; i < MachinePorts.MAX; i++) {
                all.add(ports.get(i % ports.size()));
            }
            ports = all;
        }
        MachineMenu.writeOpenData(buf, base, type.id(), type.layout(), fuel, tank, ports);
        MachineMenu menu = new MachineMenu(1, mc.player.getInventory(), buf);
        setData(menu, MachineData.PROGRESS, progress);
        setData(menu, MachineData.STATUS, status.ordinal());
        setData(menu, MachineData.BURN, burn);
        setData(menu, MachineData.DRIVE, drive);
        setData(menu, MachineData.TIME, 200);
        List<MachinePorts.State> states = new ArrayList<>();
        for (int i = 0; i < ports.size(); i++) {
            states.add(List.of(MachinePorts.State.ON, MachinePorts.State.ON, MachinePorts.State.PARTIAL, MachinePorts.State.OFF).get(i % 4));
        }
        for (int slot = 0; slot < MachinePorts.STATE_SLOTS; slot++) {
            setData(menu, MachineData.COUNT + slot, MachinePorts.pack(states, slot));
        }
        setEnergy(menu, 0, type.energyCapacity());
        return menu;
    }

    private static void setEnergy(MachineMenu menu, int energy, int capacity) {
        setData(menu, MachineData.ENERGY_LOW, MachineData.low(energy));
        setData(menu, MachineData.ENERGY_HIGH, MachineData.high(energy));
        setData(menu, MachineData.CAPACITY_LOW, MachineData.low(capacity));
        setData(menu, MachineData.CAPACITY_HIGH, MachineData.high(capacity));
    }

    /** The screens named in {@code -Darffornia.guiLint.only} (comma-separated), else all of them. */
    private static List<String> only(List<String> all) {
        String names = System.getProperty("arffornia.guiLint.only", "");
        if (names.isBlank()) {
            return all;
        }
        List<String> wanted = Arrays.stream(names.split(",")).map(String::trim).toList();
        List<String> shot = all.stream().filter(wanted::contains).toList();
        if (shot.size() != wanted.size()) {
            throw new IllegalArgumentException("GUI_LINT_ONLY has a name that is not a screen of " + all + ": " + wanted);
        }
        return shot;
    }

    private static void setData(AbstractContainerMenu menu, int id, int value) {
        menu.setData(id, value);
    }

    private static void open(Minecraft mc, Screen screen) {
        mc.setScreen(screen);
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
            if (child instanceof AbstractWidget widget && widget.visible) {
                float fit = screen instanceof fr.thegostsniperfr.arffornia.client.gui.FitScreen fitted ? fitted.fitScale() : 1;
                GuiLint.target("widget", widget.getX() * fit, widget.getY() * fit, widget.getWidth() * fit, widget.getHeight() * fit,
                        widget.getMessage().getString());
            }
        }
        boolean slotsHidden = screen instanceof MachineScreen machine && machine.hidesSlots();
        if (screen instanceof AbstractContainerScreen<?> container && !slotsHidden) {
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
        if (screen().startsWith("hud")) {
            JsonObject menuKey = new JsonObject();
            menuKey.addProperty("kind", "keycap");
            menuKey.addProperty("text", fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys.MENU.getTranslatedKeyMessage().getString());
            menuKey.addProperty("why", "the tracker's menu key hint, the way back for a lost player (REC-01)");
            required.add(menuKey);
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
