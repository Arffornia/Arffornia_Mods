package fr.thegostsniperfr.arffornia.client.defaults;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Gives other mods' client settings the pack's value once per install. Pack files cannot do it: the launcher rewrites
 * every file it ships on each start, which would undo a player's own wheel or minimap choice. Each default runs once,
 * is then recorded in {@code arffornia/mod-setting-defaults.txt}, and leaves a setting alone when the player already
 * changed it.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class ModSettingDefaults {
    record Default(String id, String modId, Runnable apply) {
    }

    // Lambdas, not method references: a class touching another mod must not load unless that mod is present.
    private static final List<Default> DEFAULTS = List.of(
            new Default("playeremotes.wheel", "playeremotes", () -> EmoteWheelDefault.apply()),
            new Default("ftbchunks.minimap_corner", "ftbchunks", () -> MinimapCornerDefault.apply()));

    private static boolean done;

    private ModSettingDefaults() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        // Both mods load their client config during mod construction; the loading overlay is gone once all have.
        if (done || Minecraft.getInstance().getOverlay() != null) {
            return;
        }
        done = true;
        Path ledger = FMLPaths.GAMEDIR.get().resolve(Arffornia.MODID).resolve("mod-setting-defaults.txt");
        Set<String> applied = new LinkedHashSet<>();
        try {
            if (Files.isRegularFile(ledger)) {
                applied = parse(Files.readAllLines(ledger, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            // Starting over only touches settings still at their mod's own default, so a lost ledger costs little.
            Arffornia.LOGGER.warn("Mod setting defaults: cannot read {}, checking every default again", ledger, e);
        }
        int before = applied.size();
        applyPending(DEFAULTS, applied, ModList.get()::isLoaded);
        if (applied.size() == before) {
            return;
        }
        try {
            Files.createDirectories(ledger.getParent());
            Files.write(ledger, applied, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Arffornia.LOGGER.error("Mod setting defaults: applied but cannot record them in {}", ledger, e);
        }
    }

    static Set<String> parse(List<String> lines) {
        Set<String> ids = new LinkedHashSet<>();
        for (String line : lines) {
            String id = line.strip();
            if (!id.isEmpty()) {
                ids.add(id);
            }
        }
        return ids;
    }

    /** Runs each default not yet in {@code applied} whose mod is loaded, and records it there even if it failed. */
    static void applyPending(List<Default> defaults, Set<String> applied, Predicate<String> isLoaded) {
        for (Default d : defaults) {
            if (applied.contains(d.id()) || !isLoaded.test(d.modId())) {
                continue;
            }
            try {
                d.apply().run();
            } catch (RuntimeException | LinkageError e) {
                Arffornia.LOGGER.error("Mod setting default {} failed; it will not be retried", d.id(), e);
            }
            applied.add(d.id());
        }
    }
}
