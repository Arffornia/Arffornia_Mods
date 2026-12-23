package fr.thegostsniperfr.arffornia.paths;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.ToIntFunction;

/** The four paths of the website, by key, each with the first goal a player leaves the meeting with (one of its early quests). */
public enum PlayerPath {
    WORKSHOP("create:cogwheel", 16, null),
    ARCANE("ars_nouveau:novice_spell_book", 1, null),
    GROWER("farmersdelight:skillet", 1, null),
    FRONTIER("minecraft:red_bed", 1, player -> player.getStats().getValue(Stats.CUSTOM.get(Stats.SLEEP_IN_BED)));

    private final String goalItem;
    private final int target;
    private final ToIntFunction<ServerPlayer> count;

    PlayerPath(String goalItem, int target, ToIntFunction<ServerPlayer> count) {
        this.goalItem = goalItem;
        this.target = target;
        this.count = count != null ? count : player -> player.getStats().getValue(Stats.ITEM_CRAFTED.get(item(goalItem)));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(Items.AIR);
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

    public Component goal() {
        return Component.translatable("gui.arffornia.paths." + key() + ".goal");
    }

    /** The item of the first goal; empty when this pack does not have it. */
    public ItemStack goalIcon() {
        return new ItemStack(item(goalItem));
    }

    public int target() {
        return target;
    }

    public int done(ServerPlayer player) {
        return goalIcon().isEmpty() ? target : Math.min(target, count.applyAsInt(player));
    }
}
