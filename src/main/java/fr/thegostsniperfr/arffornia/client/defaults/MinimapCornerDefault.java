package fr.thegostsniperfr.arffornia.client.defaults;

import dev.ftb.mods.ftbchunks.client.FTBChunksClientConfig;
import dev.ftb.mods.ftbchunks.client.MinimapPosition;
import fr.thegostsniperfr.arffornia.Arffornia;

/** Moves the FTB Chunks minimap to the top left: the tutorial tracker and the milestone line own the top right. */
final class MinimapCornerDefault {
    private MinimapCornerDefault() {
    }

    static void apply() {
        if (FTBChunksClientConfig.MINIMAP_POSITION.get() != MinimapPosition.TOP_RIGHT) {
            return;
        }
        FTBChunksClientConfig.MINIMAP_POSITION.set(MinimapPosition.TOP_LEFT);
        FTBChunksClientConfig.saveConfig();
        Arffornia.LOGGER.info("Mod setting defaults: minimap moved to the top left");
    }
}
