package fr.thegostsniperfr.arffornia.client.station;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Screenshot harness, inert unless {@code -Darffornia.station.screens=<dir>} is set (the {@code clientStation} run, see
 * {@code make station-screens}): in a fresh flat world with a station recorded 24 blocks away, the player holds the
 * Station Compass the first-join kit gave in the off hand (the tutorial tracker sits bottom right); shoots it in hand, then with its tooltip, in the language of
 * {@code options.txt}, and halts.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class StationScreenTestRun {
    private static final String PROPERTY = "arffornia.station.screens";
    private static final String WORLD = "arffornia-station";
    private static final long SETTLE_MS = 2500;

    private static int step = -1;
    private static long stepAt;
    private static boolean worldRequested;
    private static long readySince;

    private StationScreenTestRun() {
    }

    private static void createWorld(Minecraft mc) {
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(0L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc.screen);
    }

    /** On the integrated server: a station north-east of the player, and the kit's compass in the selected slot. */
    private static void prepare(Minecraft mc) {
        ServerPlayer player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        BlockPos spawn = player.blockPosition().offset(17, 0, -17);
        PlacedZones.get(player.server).put(new PlacedZones.Placed(StationConfig.zone(), player.level().dimension(), spawn, spawn, 180f,
                BoundingBox.fromCorners(spawn.offset(-4, -2, -4), spawn.offset(4, 8, 4))));
        int slot = -1;
        for (int i = 0; i < player.getInventory().getContainerSize() && slot < 0; i++) {
            if (player.getInventory().getItem(i).is(ModItems.STATION_COMPASS.get())) {
                slot = i;
            }
        }
        if (slot < 0) {
            throw new IllegalStateException("the first-join kit gave no Station Compass");
        }
        player.setItemSlot(EquipmentSlot.OFFHAND, player.getInventory().removeItemNoUpdate(slot));
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0f, 15f);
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
                mc.getSingleplayerServer().execute(() -> prepare(mc));
                mc.setScreen(null);
                mc.gui.getChat().clearMessages(false);
                step = 0;
                stepAt = Util.getMillis();
                return;
            }
            if (Util.getMillis() - stepAt < SETTLE_MS) {
                return;
            }
            Path out = Path.of(dir);
            Files.createDirectories(out);
            String lang = mc.options.languageCode;
            String name = step == 0 ? "compass-in-hand" : "compass-tooltip";
            Path file = out.resolve(name + "-" + lang + ".png");
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(file);
            }
            Arffornia.LOGGER.info("Station screen test wrote {}", file);
            if (++step >= 2) {
                Files.writeString(out.resolve("done-" + lang + ".txt"), "ok\n");
                Runtime.getRuntime().halt(0);
            }
            mc.setScreen(new TooltipScreen(mc.player.getOffhandItem()));
            stepAt = Util.getMillis();
        } catch (Exception e) {
            Arffornia.LOGGER.error("Station screen test failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    /** The held compass's tooltip over the unblurred world, as a player hovering it in the hotbar reads it. */
    private static final class TooltipScreen extends Screen {
        private final ItemStack stack;

        TooltipScreen(ItemStack stack) {
            super(Component.empty());
            this.stack = stack;
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = width / 2 - 70;
            int y = height / 2 - 30;
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(2f, 2f, 1f);
            graphics.renderItem(stack, 0, 0);
            graphics.pose().popPose();
            graphics.renderTooltip(font, stack, x + 36, y + 8);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
