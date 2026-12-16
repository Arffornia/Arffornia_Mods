package fr.thegostsniperfr.arffornia.client.screen;

import net.minecraft.resources.ResourceLocation;

/**
 * Opens a machine's recipes in a recipe viewer. JEI sets one when it loads; without it the machine screens show no
 * recipes tab, and no JEI class is ever loaded.
 */
public interface RecipeViewer {
    RecipeViewer NONE = new RecipeViewer() {
        @Override
        public boolean has(ResourceLocation machine) {
            return false;
        }

        @Override
        public void show(ResourceLocation machine) {
        }
    };

    boolean has(ResourceLocation machine);

    void show(ResourceLocation machine);

    static RecipeViewer get() {
        return Holder.current;
    }

    static void set(RecipeViewer viewer) {
        Holder.current = viewer;
    }

    final class Holder {
        private static volatile RecipeViewer current = NONE;

        private Holder() {
        }
    }
}
