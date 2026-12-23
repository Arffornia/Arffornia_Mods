package fr.thegostsniperfr.arffornia.shop;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The player attachment behind {@link LootStash}. Its stacks are never modified in place.
 *
 * @param legacyImported whether what waited in {@link LegacyLootStash} was taken over; saved with it, so it is never
 *                       taken twice
 */
public record StashedLoot(List<Entry> entries, boolean legacyImported) {
    public static final StashedLoot NONE = new StashedLoot(List.of(), false);

    public record Entry(UUID id, List<ItemStack> stacks) {
    }

    public StashedLoot {
        entries = List.copyOf(entries);
    }

    StashedLoot with(Entry entry) {
        List<Entry> all = new ArrayList<>(entries);
        all.add(entry);
        return new StashedLoot(all, legacyImported);
    }

    /** A stack that cannot be read any more is skipped, and the others are kept. */
    public static final IAttachmentSerializer<CompoundTag, StashedLoot> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public StashedLoot read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
            List<Entry> entries = new ArrayList<>();
            for (Tag t : tag.getList("entries", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) t;
                entries.add(new Entry(entry.getUUID("id"), LegacyLootStash.readStacks(entry.getList("stacks", Tag.TAG_COMPOUND), registries)));
            }
            return new StashedLoot(entries, tag.getBoolean("legacy_imported"));
        }

        @Override
        public CompoundTag write(StashedLoot loot, HolderLookup.Provider registries) {
            ListTag entries = new ListTag();
            for (Entry entry : loot.entries()) {
                ListTag stacks = new ListTag();
                entry.stacks().forEach(stack -> stacks.add(stack.save(registries)));
                CompoundTag saved = new CompoundTag();
                saved.putUUID("id", entry.id());
                saved.put("stacks", stacks);
                entries.add(saved);
            }
            CompoundTag tag = new CompoundTag();
            tag.put("entries", entries);
            tag.putBoolean("legacy_imported", loot.legacyImported());
            return tag;
        }
    };
}
