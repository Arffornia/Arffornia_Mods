package fr.thegostsniperfr.arffornia.client.keys;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * The few keys a player who knows neither the pack nor modded Minecraft needs, whether each is set, and the pack's
 * setting for the ones that are not.
 */
public final class BeginnerKeys {
    /** In the order a newcomer needs them; each has a line {@code gui.arffornia.keys.<name>.use} saying what it is for. */
    public static final List<String> NAMES = List.of(
            "key.arffornia.help",
            "key.arffornia.open_graph",
            "key.arffornia.tutorial_menu",
            "key.inventory",
            "key.jei.showRecipe",
            "key.jei.showUses",
            "key.ftbchunks.map",
            "justzoom.keybinds.keybind.zoom");

    private BeginnerKeys() {
    }

    /** The keys of the list this client has; a mod that is not installed has none. */
    public static List<KeyMapping> present() {
        List<KeyMapping> found = new ArrayList<>();
        for (String name : NAMES) {
            for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
                if (mapping.getName().equals(name)) {
                    found.add(mapping);
                }
            }
        }
        return found;
    }

    public static List<KeyMapping> unset() {
        return present().stream().filter(KeyMapping::isUnbound).toList();
    }

    /**
     * Gives the unset keys the pack's setting, else their mod's default; the keys the player chose stay theirs.
     *
     * @return whether every key is set: one whose place another binding has taken stays unset
     */
    public static boolean setMissing() {
        Map<String, PackKeys.Key> pack;
        try {
            pack = PackKeyDefaults.load();
        } catch (IOException e) {
            Arffornia.LOGGER.error("Pack key defaults unreadable, using each mod's own", e);
            pack = Map.of();
        }
        for (KeyMapping mapping : unset()) {
            PackKeys.Key key = pack.get(mapping.getName());
            if (key == null) {
                mapping.setToDefault();
            } else {
                mapping.setKeyModifierAndCode(KeyModifier.valueFromString(key.modifier()), InputConstants.getKey(key.key()));
            }
            if (isTaken(mapping)) {
                mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
            }
        }
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        return unset().isEmpty();
    }

    private static boolean isTaken(KeyMapping mapping) {
        return Arrays.stream(Minecraft.getInstance().options.keyMappings).filter(other -> other != mapping && !other.isUnbound())
                .anyMatch(other -> other.getKey().equals(mapping.getKey()) && clash(other, mapping));
    }

    /** {@link KeyMapping#same} alone also flags keys the pack shares on purpose, such as a menu's and the world's. */
    private static boolean clash(KeyMapping a, KeyMapping b) {
        boolean together = a.getKeyConflictContext().conflicts(b.getKeyConflictContext()) || b.getKeyConflictContext().conflicts(a.getKeyConflictContext());
        return together && a.getKeyModifier() == b.getKeyModifier();
    }
}
