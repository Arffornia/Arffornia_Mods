package fr.thegostsniperfr.arffornia.compat.curios;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

import java.util.Map;

/** Saves, empties and refills the Curios slots of a player. Only call when Curios is loaded. */
public final class AccessorySlots {
    private AccessorySlots() {
    }

    private static Map<String, ICurioStacksHandler> slotsOf(ServerPlayer player) {
        return CuriosApi.getCuriosInventory(player).map(worn -> worn.getCurios()).orElse(Map.of());
    }

    public static ListTag save(ServerPlayer player) {
        ListTag saved = new ListTag();
        slotsOf(player).forEach((type, slots) -> {
            save(player, saved, type, false, slots.getStacks());
            save(player, saved, type, true, slots.getCosmeticStacks());
        });
        return saved;
    }

    private static void save(ServerPlayer player, ListTag saved, String type, boolean isCosmetic, IItemHandlerModifiable stacks) {
        for (int slot = 0; slot < stacks.getSlots(); slot++) {
            ItemStack stack = stacks.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putString("type", type);
                entry.putBoolean("cosmetic", isCosmetic);
                entry.putInt("slot", slot);
                entry.put("item", stack.save(player.registryAccess()));
                saved.add(entry);
            }
        }
    }

    public static void clear(ServerPlayer player) {
        slotsOf(player).values().forEach(slots -> {
            clear(slots.getStacks());
            clear(slots.getCosmeticStacks());
        });
    }

    private static void clear(IItemHandlerModifiable stacks) {
        for (int slot = 0; slot < stacks.getSlots(); slot++) {
            stacks.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    /**
     * Replaces what the player wears with {@code saved}. A slot that another accessory opened is gone while that one is
     * off, so what no longer has its slot goes to the inventory.
     */
    public static void load(ServerPlayer player, ListTag saved) {
        clear(player);
        Map<String, ICurioStacksHandler> worn = slotsOf(player);
        for (Tag tag : saved) {
            CompoundTag entry = (CompoundTag) tag;
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("item"));
            ICurioStacksHandler slots = worn.get(entry.getString("type"));
            IItemHandlerModifiable stacks = slots == null ? null : entry.getBoolean("cosmetic") ? slots.getCosmeticStacks() : slots.getStacks();
            int slot = entry.getInt("slot");
            if (stacks != null && slot < stacks.getSlots()) {
                stacks.setStackInSlot(slot, stack);
            } else {
                player.getInventory().placeItemBackInInventory(stack);
            }
        }
    }
}
