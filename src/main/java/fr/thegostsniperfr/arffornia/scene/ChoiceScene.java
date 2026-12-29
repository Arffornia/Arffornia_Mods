package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** JEI's pages of the items that can be made two ways: the recipe pages a player opens first, then the comparison. */
public final class ChoiceScene {
    public static final String SCENE = "choices";
    private static final List<String> ITEMS = List.of("arffornia:drive_core", "arffornia:osmium_lattice", "arffornia:charged_lens",
            "arffornia:crystal_detector", "create:iron_sheet");

    /** The page JEI opens on the recipe key, the same with the mouse on the badge, the page of the last other way, and the comparison. */
    public enum Kind { RECIPE, HOVER, MACHINE, COMPARE }

    public record Page(int guiScale, String item, Kind kind) {
    }

    private ChoiceScene() {
    }

    public static Optional<Page> page(Shot shot) {
        String[] words = shot.name().split("__");
        return words.length != 4 || !words[0].equals(SCENE) ? Optional.empty()
                : Optional.of(new Page(Integer.parseInt(words[1].substring(2)), words[2].replace('.', ':'), Kind.valueOf(words[3].toUpperCase(Locale.ROOT))));
    }

    static List<Shot> build(BlockPos origin) {
        Vec3 eye = Vec3.atCenterOf(origin.above(3));
        List<Shot> shots = new ArrayList<>();
        for (int scale : List.of(2, 3)) {
            for (String item : ITEMS) {
                for (Kind kind : Kind.values()) {
                    // the badge is found by its place on the crafting page at this scale
                    if (kind == Kind.HOVER && (scale != 2 || !item.equals("arffornia:osmium_lattice") && !item.equals("arffornia:drive_core"))) {
                        continue;
                    }
                    shots.add(new Shot(String.join("__", SCENE, "gs" + scale, item.replace(':', '.'), kind.name().toLowerCase(Locale.ROOT)), eye, eye.add(0, 0, 8), Optional.empty(), server -> true, server -> {
                    }, true));
                }
            }
        }
        return shots;
    }
}
