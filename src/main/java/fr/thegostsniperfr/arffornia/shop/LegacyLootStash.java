package fr.thegostsniperfr.arffornia.shop;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

/** Waiting items written by earlier versions of the mod, in a world file. Only read, once per player: see {@link LootStash}. */
public final class LegacyLootStash extends SavedData {
    public static final String NAME = "arffornia_loot_stash";

    private final Map<UUID, List<ItemStack>> stacks = new HashMap<>();

    static LegacyLootStash get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(LegacyLootStash::new, LegacyLootStash::load, null), NAME);
    }

    List<ItemStack> stacksOf(UUID player) {
        return stacks.getOrDefault(player, List.of()).stream().map(ItemStack::copy).toList();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        throw new UnsupportedOperationException("read only");
    }

    public static LegacyLootStash load(CompoundTag tag, HolderLookup.Provider registries) {
        LegacyLootStash stash = new LegacyLootStash();
        for (Tag t : tag.getList("entries", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) t;
            stash.stacks.computeIfAbsent(entry.getUUID("player"), ignored -> new ArrayList<>())
                    .addAll(readStacks(entry.getList("stacks", Tag.TAG_COMPOUND), registries));
        }
        return stash;
    }

    static List<ItemStack> readStacks(ListTag list, HolderLookup.Provider registries) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Tag tag : list) {
            ItemStack.parse(registries, tag).ifPresentOrElse(stacks::add, () -> Arffornia.LOGGER.error("Skipped an unreadable stashed stack: {}", tag));
        }
        return stacks;
    }
}
