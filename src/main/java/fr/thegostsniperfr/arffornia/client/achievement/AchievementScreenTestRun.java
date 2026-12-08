package fr.thegostsniperfr.arffornia.client.achievement;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementCatalogue;
import fr.thegostsniperfr.arffornia.achievement.AchievementState;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Screenshot harness for spec 024, inert unless {@code -Darffornia.achievements.screens=<dir>} is set (the
 * {@code clientAchievements} run): over the title screen, opens the Achievements screen on a demo player built from
 * the bundled starting catalogue, then shows the toasts of each tier, a secret, a progress and a backfill summary,
 * screenshots each step in the language of {@code options.txt} and halts (see {@code ScreenTestRun} for why halt).
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class AchievementScreenTestRun {
    static final String PROPERTY = "arffornia.achievements.screens";
    private static final long SETTLE_MS = 2500;
    private static int step = -1;
    private static long stepAt;

    private AchievementScreenTestRun() {
    }

    /** A believable demo player: a few levels of each kind, progress toward the next ones. */
    public static AchievementState demoState() {
        long day = 86_400_000L;
        long now = System.currentTimeMillis();
        Map<String, Long> unlocked = Map.ofEntries(
                Map.entry("arffornia:liftoff#1", now - 40 * day), Map.entry("arffornia:going_up#1", now - 36 * day),
                Map.entry("arffornia:signed_delivered#1", now - 33 * day), Map.entry("arffornia:goal_getter#1", now - 20 * day),
                Map.entry("arffornia:goal_getter#2", now - 9 * day), Map.entry("arffornia:core_business#1", now - 12 * day),
                Map.entry("arffornia:trailblazer#1", now - 12 * day), Map.entry("arffornia:some_assembly#1", now - 30 * day),
                Map.entry("arffornia:never_sleeps#1", now - 14 * day), Map.entry("arffornia:better_together#1", now - 35 * day),
                Map.entry("arffornia:creature_of_habit#1", now - 20 * day), Map.entry("arffornia:unboxing#1", now - 31 * day),
                Map.entry("arffornia:eat_cake#1", now - 3 * day), Map.entry("arffornia:champion#1", now - 2 * day));
        Map<String, Long> progress = Map.of("arffornia:goal_getter", 63L, "arffornia:never_sleeps", 4_180L, "arffornia:access_denied", 11L,
                "arffornia:pumpkin_patrol_2026", 0L);
        return new AchievementState(unlocked, progress, Map.of(), java.util.Set.of());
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
                if (mc.getOverlay() != null || !(mc.screen instanceof ArfTitleScreen || mc.screen instanceof TitleScreen)) {
                    return;
                }
                Achievements.useCatalogue(AchievementCatalogue.bundled());
                step = 0;
                stepAt = Util.getMillis();
                AchievementsScreen.open(Achievements.screenFor(demoState(), mc.options.languageCode));
                return;
            }
            if (Util.getMillis() - stepAt < SETTLE_MS) {
                return;
            }
            Path out = Path.of(dir);
            Files.createDirectories(out);
            String lang = mc.options.languageCode;
            List<String> names = List.of("screen-all", "screen-progression", "screen-fun", "toast-bronze", "toast-silver", "toast-gold",
                    "toast-diamond", "toast-secret", "toast-progress", "toast-backfill");
            shoot(mc, out.resolve("achievements-" + names.get(step) + "-" + lang + ".png"));
            step++;
            stepAt = Util.getMillis();
            if (step >= names.size()) {
                Files.writeString(out.resolve("done-" + lang + ".txt"), "ok\n");
                Runtime.getRuntime().halt(0);
            }
            prepare(mc, names.get(step));
        } catch (Exception e) {
            Arffornia.LOGGER.error("Achievement screen test failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    private static void prepare(Minecraft mc, String name) {
        if (name.startsWith("screen-") && mc.screen instanceof AchievementsScreen screen) {
            screen.showCategory(name.equals("screen-all") ? "" : name.substring("screen-".length()));
            return;
        }
        if (mc.screen instanceof AchievementsScreen) {
            mc.setScreen(null);
        }
        mc.getToasts().clear();
        String lang = mc.options.languageCode;
        var catalogue = Achievements.catalogue();
        ClientboundAchievementToastPacket packet = switch (name) {
            case "toast-bronze" -> unlock(catalogue, "arffornia:some_assembly", 1, lang);
            case "toast-silver" -> unlock(catalogue, "arffornia:goal_getter", 2, lang);
            case "toast-gold" -> unlock(catalogue, "arffornia:trailblazer", 1, lang);
            case "toast-diamond" -> unlock(catalogue, "arffornia:champion", 1, lang);
            case "toast-secret" -> new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.SECRET, new ItemStack(Items.CAKE), "bronze",
                    WebsiteText.of(catalogue.find("arffornia:eat_cake").orElseThrow().nameIn(lang, 1)), Component.empty());
            case "toast-progress" -> new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.PROGRESS, new ItemStack(Items.TARGET), "gold",
                    WebsiteText.of(catalogue.find("arffornia:goal_getter").orElseThrow().nameIn(lang, 3)),
                    Component.translatable("toast.arffornia.achievement.progress", 75, 150));
            default -> new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.BACKFILL, new ItemStack(Items.NETHER_STAR), "gold",
                    Component.translatable("toast.arffornia.achievement.backfill_title"), Component.translatable("toast.arffornia.achievement.backfill", 7));
        };
        mc.getToasts().addToast(new AchievementToast(packet));
    }

    private static ClientboundAchievementToastPacket unlock(AchievementCatalogue catalogue, String id, int level, String lang) {
        var def = catalogue.find(id).orElseThrow();
        Tier tier = def.level(level).orElseThrow().tier();
        return new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.UNLOCKED,
                new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(def.iconItem()))),
                tier.id(), WebsiteText.of(def.nameIn(lang, level)),
                Component.translatable("toast.arffornia.achievement.tier", Component.translatable("achievement.arffornia.tier." + tier.id()), tier.points()));
    }

    private static void shoot(Minecraft mc, Path file) throws java.io.IOException {
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(file);
        }
        Arffornia.LOGGER.info("Achievement screen test wrote {}", file);
    }
}
