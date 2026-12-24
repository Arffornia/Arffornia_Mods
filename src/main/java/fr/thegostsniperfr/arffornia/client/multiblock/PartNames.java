package fr.thegostsniperfr.arffornia.client.multiblock;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

/** A part's name where the machine is already named: "Item input" for the Item Input Port. */
public final class PartNames {
    private static final String KEY = "gui.arffornia.part.";

    private PartNames() {
    }

    public static Component of(Block block) {
        String key = KEY + BuiltInRegistries.BLOCK.getKey(block).getPath();
        return Language.getInstance().has(key) ? Component.translatable(key) : block.getName();
    }
}
