package fr.thegostsniperfr.arffornia.shop;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Items a player won but has not received yet: what did not fit when a reward was delivered, and the loot of a crate
 * while its sequence plays. They are given when the player joins, respawns, ends a crate sequence or runs the claim
 * command, as far as they fit; the rest waits. Nothing is ever dropped. They are saved in the player file, with the
 * inventory they go to and the key they came from, so a crash can neither lose them nor give them twice. A held entry
 * (a sequence still playing) is not given until it is released; holds are not saved, so a restart releases them.
 * Server thread only.
 */
public final class LootStash {
    private static final Set<UUID> HELD = new HashSet<>();

    private LootStash() {
    }

    public static void add(ServerPlayer player, List<ItemStack> stacks) {
        put(player, stacks);
    }

    /** @return the entry id, to {@link #release} it */
    public static UUID addHeld(ServerPlayer player, List<ItemStack> stacks) {
        UUID id = put(player, stacks);
        HELD.add(id);
        return id;
    }

    private static UUID put(ServerPlayer player, List<ItemStack> stacks) {
        UUID id = UUID.randomUUID();
        List<ItemStack> kept = stacks.stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
        player.setData(ModAttachments.STASHED_LOOT, of(player).with(new StashedLoot.Entry(id, kept)));
        return id;
    }

    public static void release(UUID id) {
        HELD.remove(id);
    }

    public static void onServerStopped() {
        HELD.clear();
    }

    public static boolean has(ServerPlayer player) {
        return !of(player).entries().isEmpty();
    }

    /** Stacks waiting for a player and not held. */
    public static List<ItemStack> waiting(ServerPlayer player) {
        return of(player).entries().stream().filter(entry -> !HELD.contains(entry.id()))
                .flatMap(entry -> entry.stacks().stream()).map(ItemStack::copy).toList();
    }

    /** Tells the player, in one chat line, what room the waiting stacks need and how to take them; nothing when they fit. */
    public static void tellWhatNeedsRoom(ServerPlayer player) {
        int missing = InventoryRoom.slotsMissing(player.getInventory(), waiting(player));
        if (missing > 0) {
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.rewards.stashed", missing,
                    Arffornia.CLAIM_REWARD_COMMAND.copy().withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.YELLOW));
        }
    }

    /** False while their inventory is about to be thrown away: in a tutorial plot, or dead until they respawn. */
    public static boolean keepsWhatTheyAreGiven(ServerPlayer player) {
        return player.isAlive() && !TutorialDimension.hasPlotInventory(player);
    }

    /**
     * Gives the player's released stacks that fit; while they would not keep them nothing is given, and it all stays.
     *
     * @return the slots still missing for what stays, 0 when the stash is empty for them
     */
    public static int deliver(ServerPlayer player) {
        if (!keepsWhatTheyAreGiven(player)) {
            return 0;
        }
        StashedLoot loot = of(player);
        List<StashedLoot.Entry> kept = new ArrayList<>();
        int missing = 0;
        for (StashedLoot.Entry entry : loot.entries()) {
            if (HELD.contains(entry.id())) {
                kept.add(entry);
                continue;
            }
            List<ItemStack> leftovers = InventoryRoom.give(player.getInventory(), entry.stacks());
            if (count(leftovers) != count(entry.stacks())) {
                Arffornia.LOGGER.info("Gave stashed loot to {}: {}, still waiting: {}", player.getName().getString(), entry.stacks(), leftovers);
            }
            if (!leftovers.isEmpty()) {
                kept.add(new StashedLoot.Entry(entry.id(), leftovers));
                missing += InventoryRoom.slotsFor(leftovers);
            }
        }
        player.setData(ModAttachments.STASHED_LOOT, new StashedLoot(kept, loot.legacyImported()));
        return missing;
    }

    private static StashedLoot of(ServerPlayer player) {
        StashedLoot loot = player.getData(ModAttachments.STASHED_LOOT);
        if (loot.legacyImported()) {
            return loot;
        }
        List<ItemStack> legacy = LegacyLootStash.get(player.server).stacksOf(player.getUUID());
        List<StashedLoot.Entry> entries = new ArrayList<>(loot.entries());
        if (!legacy.isEmpty()) {
            entries.add(new StashedLoot.Entry(UUID.randomUUID(), legacy));
        }
        StashedLoot imported = new StashedLoot(entries, true);
        player.setData(ModAttachments.STASHED_LOOT, imported);
        return imported;
    }

    private static int count(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }
}
