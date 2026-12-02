package fr.thegostsniperfr.arffornia.client.ponder;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialMenuScreen;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Screenshot harness, inert unless {@code -Darffornia.ponder.screens=<dir>} is set (the {@code clientPonder} run, see
 * {@code make ponder-screens}): in a fresh flat world, plays each Arffornia Ponder scene and shoots it at the times its
 * texts show, opens the scenes of an item the way holding [W] does, shows the item tooltips with Ponder's hint, then
 * the rules tab of the tutorial menu, in the language of {@code options.txt}, and halts (see {@code ScreenTestRun} for why halt).
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class PonderScreenTestRun {
    static final String PROPERTY = "arffornia.ponder.screens";
    private static final long SETTLE_MS = 1500;
    private static final long SEEK_MS = 700;
    private static final String WORLD = "arffornia-ponder";

    private record Shot(String name, Runnable prepare, long waitMs) {
    }

    private static List<Shot> shots;
    private static int step = -1;
    private static long stepAt;
    private static boolean worldRequested;
    private static long readySince;

    private PonderScreenTestRun() {
    }

    private static List<Shot> plan() {
        List<Shot> plan = new ArrayList<>();
        scene(plan, ArfforniaPonder.SPACE_ELEVATOR, 50, 135, 280, 365, 445, 545);
        scene(plan, ArfforniaPonder.STAGE_BAND, 60, 200, 270, 350, 410, 445);
        scene(plan, ArfforniaPonder.CRAFTER, 45, 115, 190, 280, 400);
        scene(plan, ArfforniaPonder.SMELTER, 30, 110, 200, 260, 335, 395, 430, 480, 600);
        plan.add(new Shot("hold-w-crafter", () -> {
            Minecraft.getInstance().setScreen(null);
            require(ArfforniaPonder.openFor(new ItemStack(ModBlocks.CRAFTER_BLOCK.get())), "no scene for the Crafter");
        }, SETTLE_MS));
        plan.add(new Shot("tooltips", () -> Minecraft.getInstance().setScreen(new TooltipScreen()), SETTLE_MS));
        plan.add(new Shot("rules", () -> {
            Minecraft.getInstance().setScreen(new TutorialMenuScreen(null, "rules"));
        }, SETTLE_MS));
        return plan;
    }

    /** Ponder scenes need a client level for their registries, so the run plays in a flat world like a player would. */
    private static void createWorld(Minecraft mc) {
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(0L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc.screen);
    }

    private static void scene(List<Shot> plan, ResourceLocation id, int... ticks) {
        plan.add(new Shot(id.getPath() + "-open", () -> {
            Minecraft.getInstance().setScreen(null);
            require(ArfforniaPonder.openScene(id.toString()), "scene " + id + " did not open");
        }, SETTLE_MS));
        for (int t : ticks) {
            plan.add(new Shot(id.getPath() + "-t" + t, () -> require(PonderBridge.seek(Minecraft.getInstance().screen, t), "no Ponder screen"), SEEK_MS));
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalStateException(message);
        }
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        String dir = System.getProperty(PROPERTY);
        if (dir == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            if (step < 0) {
                if (!worldRequested) {
                    if (mc.getOverlay() != null || !(mc.screen instanceof ArfTitleScreen || mc.screen instanceof TitleScreen)) {
                        return;
                    }
                    require(ArfforniaPonder.available(), "Ponder is not loaded");
                    createWorld(mc);
                    worldRequested = true;
                    return;
                }
                if (mc.level == null || mc.player == null) {
                    readySince = 0;
                    return;
                }
                if (readySince == 0) {
                    readySince = Util.getMillis();
                }
                if (Util.getMillis() - readySince < 6000) {
                    return;
                }
                mc.setScreen(null);
                mc.options.hideGui = true;
                shots = plan();
                step = 0;
                shots.getFirst().prepare().run();
                stepAt = Util.getMillis();
                return;
            }
            Shot shot = shots.get(step);
            if (Util.getMillis() - stepAt < shot.waitMs()) {
                return;
            }
            Path out = Path.of(dir);
            Files.createDirectories(out);
            String lang = mc.options.languageCode;
            Path file = out.resolve(shot.name() + "-" + lang + ".png");
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(file);
            }
            Arffornia.LOGGER.info("Ponder screen test wrote {}", file);
            if (++step >= shots.size()) {
                Files.writeString(out.resolve("done-" + lang + ".txt"), "ok\n");
                Runtime.getRuntime().halt(0);
            }
            shots.get(step).prepare().run();
            stepAt = Util.getMillis();
        } catch (Exception e) {
            Arffornia.LOGGER.error("Ponder screen test failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    /** The tooltips of the Arffornia items with scenes, as a player hovering them in an inventory sees them. */
    private static final class TooltipScreen extends Screen {
        private final List<ItemStack> stacks = List.of(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), new ItemStack(ModBlocks.CRAFTER_BLOCK.get()),
                new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()));

        TooltipScreen() {
            super(Component.empty());
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            for (int i = 0; i < stacks.size(); i++) {
                int x = 20 + i * width / 3;
                graphics.renderItem(stacks.get(i), x, 40);
                graphics.renderTooltip(font, stacks.get(i), x + 4, 70);
            }
        }
    }
}
