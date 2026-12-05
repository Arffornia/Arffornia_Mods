package fr.thegostsniperfr.arffornia.client.keys;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Started with {@code -Darffornia.dumpKeys=<dir>} ({@code tools/keys/dump.sh}), writes once the game has loaded and the
 * pack defaults are applied, then quits:
 * <ul>
 *   <li>{@value #KEYS}: the default binding each mod gives its keys, the snapshot the key tests read;</li>
 *   <li>{@value #CONFLICTS}: the pairs the Controls screen shows in red for the current bindings, checked by the
 *   same code as the screen, each with its {@link #kind}, after a stamp of the pack defaults file they were measured
 *   with.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class KeyBindingDump {
    public static final String STARTUP_PROPERTY = "arffornia.dumpKeys";
    public static final String KEYS = "pack-keys.txt";
    public static final String CONFLICTS = "pack-key-conflicts.txt";

    private static boolean done;

    private KeyBindingDump() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (done) {
            return;
        }
        String dir = System.getProperty(STARTUP_PROPERTY);
        if (dir == null) {
            done = true;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // A fresh instance opens the accessibility onboarding screen instead of the title screen.
        if (mc.getOverlay() != null || mc.screen == null || !PackKeyDefaults.isSettled()) {
            return;
        }
        done = true;
        List<PackKeys.Binding> defaults = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        KeyMapping[] mappings = mc.options.keyMappings;
        for (KeyMapping mapping : mappings) {
            defaults.add(new PackKeys.Binding(mapping.getName(), mapping.getDefaultKey().getName(),
                    mapping.getDefaultKeyModifier().name(), contextName(mapping.getKeyConflictContext()), mapping.getCategory()));
            if (mapping.isUnbound()) {
                continue;
            }
            for (KeyMapping other : mappings) {
                if (other != mapping && !other.isUnbound() && mapping.getName().compareTo(other.getName()) < 0
                        && (mapping.same(other) || other.same(mapping) || mapping.hasKeyModifierConflict(other) || other.hasKeyModifierConflict(mapping))) {
                    conflicts.add(kind(mapping, other) + " " + describe(mapping) + " | " + describe(other));
                }
            }
        }
        try {
            Path out = Path.of(dir);
            Files.createDirectories(out);
            Files.write(out.resolve(KEYS), PackKeys.format(defaults));
            List<String> conflictLines = new ArrayList<>();
            conflictLines.add(PackKeys.defaultsStamp(PackKeyDefaults.resource()));
            conflictLines.addAll(conflicts.stream().sorted().toList());
            Files.write(out.resolve(CONFLICTS), conflictLines);
            Arffornia.LOGGER.info("Key dump: {} bindings, {} conflicts written to {}", defaults.size(), conflicts.size(), out);
        } catch (IOException e) {
            Arffornia.LOGGER.error("Key dump failed", e);
        }
        mc.stop();
    }

    /**
     * {@code CONTEXT}: never active together, the screen flags them because they share a key. {@code MODIFIER}: one is a
     * modifier key bound alone, the other a chord using it. {@code KEY}: both can fire on the same press.
     */
    private static String kind(KeyMapping a, KeyMapping b) {
        IKeyConflictContext ca = a.getKeyConflictContext();
        IKeyConflictContext cb = b.getKeyConflictContext();
        if (!ca.conflicts(cb) && !cb.conflicts(ca)) {
            return "CONTEXT";
        }
        if (a.hasKeyModifierConflict(b) || b.hasKeyModifierConflict(a)) {
            return "MODIFIER";
        }
        return "KEY";
    }

    private static String describe(KeyMapping mapping) {
        return mapping.getName() + " " + mapping.getKey().getName() + " " + mapping.getKeyModifier().name();
    }

    private static String contextName(IKeyConflictContext context) {
        return context instanceof KeyConflictContext known ? known.name() : "OTHER";
    }
}
