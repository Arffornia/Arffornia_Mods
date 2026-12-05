package fr.thegostsniperfr.arffornia.client.keys;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gives the pack's bindings ({@value #RESOURCE}) to the keys a player never saved, so a first launch has no
 * conflicting defaults while every binding already in {@code options.txt} stays the player's.
 * <p>
 * {@code options.txt} is read in the client mod constructor ({@code ArfforniaClientMod}), before anything of this
 * session can save it: the client writes every binding on its first save, defaults included, so a later read could not
 * tell them from choices.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class PackKeyDefaults {
    static final String RESOURCE = "/arffornia/keys/pack-defaults.txt";

    private static Set<String> savedAtStartup;
    private static boolean done;

    private PackKeyDefaults() {
    }

    public static void captureSavedBindings() {
        Path options = FMLPaths.GAMEDIR.get().resolve("options.txt");
        try {
            savedAtStartup = Files.isRegularFile(options)
                    ? PackKeys.savedNames(Files.readAllLines(options, StandardCharsets.UTF_8))
                    : Set.of();
        } catch (IOException e) {
            Arffornia.LOGGER.error("Pack key defaults: cannot read {}, leaving every binding as it is", options, e);
        }
    }

    static boolean isSettled() {
        return done;
    }

    static byte[] resource() throws IOException {
        try (InputStream in = PackKeyDefaults.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IOException(RESOURCE + " is missing from the jar");
            }
            return in.readAllBytes();
        }
    }

    private static Map<String, PackKeys.Key> load() throws IOException {
        return PackKeys.parseDefaults(Arrays.asList(new String(resource(), StandardCharsets.UTF_8).split("\n")));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        // NeoForge reloads options.txt for the mod keys when loading ends, under the loading overlay.
        if (done || mc.getOverlay() != null) {
            return;
        }
        done = true;
        if (savedAtStartup == null) {
            return;
        }
        try {
            apply(mc, load());
        } catch (IOException | IllegalArgumentException e) {
            Arffornia.LOGGER.error("Pack key defaults not applied", e);
        }
    }

    private static void apply(Minecraft mc, Map<String, PackKeys.Key> defaults) {
        Map<String, KeyMapping> registered = new HashMap<>();
        for (KeyMapping mapping : mc.options.keyMappings) {
            registered.put(mapping.getName(), mapping);
        }
        Map<String, PackKeys.Key> apply = PackKeys.toApply(defaults, savedAtStartup, registered.keySet());
        if (apply.isEmpty()) {
            return;
        }
        apply.forEach((name, key) -> registered.get(name)
                .setKeyModifierAndCode(KeyModifier.valueFromString(key.modifier()), InputConstants.getKey(key.key())));
        KeyMapping.resetMapping();
        mc.options.save();
        Arffornia.LOGGER.info("Pack key defaults: {} bindings set ({})", apply.size(),
                apply.keySet().stream().sorted().collect(Collectors.joining(", ")));
    }
}
