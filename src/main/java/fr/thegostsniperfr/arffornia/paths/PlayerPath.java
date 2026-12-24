package fr.thegostsniperfr.arffornia.paths;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** The four paths of the website, by key. */
public enum PlayerPath {
    WORKSHOP("create:cogwheel", "minecraft:piston"),
    ARCANE("ars_nouveau:novice_spell_book", "minecraft:enchanted_book"),
    GROWER("farmersdelight:skillet", "minecraft:wheat"),
    FRONTIER("minecraft:spyglass", "minecraft:spyglass");

    private final String icon;
    private final String inVanilla;

    PlayerPath(String icon, String inVanilla) {
        this.icon = icon;
        this.inVanilla = inVanilla;
    }

    public static Optional<PlayerPath> of(String key) {
        return Arrays.stream(values()).filter(path -> path.key().equals(key)).findFirst();
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("gui.arffornia.paths." + key());
    }

    /** What the player does on this path, in one sentence. */
    public Component line() {
        return Component.translatable("gui.arffornia.paths." + key() + ".line");
    }

    /** A vanilla item when this pack does not have the mod. */
    public ItemStack icon() {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(icon)).orElseGet(() -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(inVanilla))));
    }
}
