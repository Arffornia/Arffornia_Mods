package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.multiblock.MachineWork;
import fr.thegostsniperfr.arffornia.multiblock.Materials;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/** What a list of the guide asks for and what the player has of it, on them or in the chests they opened. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class Stock {
    /** A pack has thousands of recipes, too many to search for every refresh of a list. */
    private static final Map<Block, Optional<CraftingRecipe>> RECIPES = new HashMap<>();

    /** The machines worth building with the loaded recipes; null until asked for, and again when the server sends other recipes. */
    @Nullable
    private static List<MultiblockDefinition> useful;
    /** Every machine in the order of the list; sorting them builds all their plans. */
    private static List<MultiblockDefinition> sorted = List.of();
    /** The definitions {@link #useful} and {@link #sorted} were read from. */
    private static List<MultiblockDefinition> known = List.of();

    /** One line of a list. */
    record Need(Item item, int wanted, int carried, int inChests) {
        static Need of(Item item, int wanted) {
            return new Need(item, wanted, Stock.carried(item), SeenChests.count(item));
        }

        int held() {
            return Math.min(wanted, carried + inChests);
        }

        int lacking() {
            return wanted - held();
        }

        /** Whether the count would be lower without the chests. */
        boolean needsChests() {
            return carried < wanted && inChests > 0;
        }
    }

    private Stock() {
    }

    static int carried(Item item) {
        return Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.getInventory().countItem(item);
    }

    static List<Need> blocks(Map<Block, Integer> wanted) {
        return lackingFirst(wanted.entrySet().stream().map(entry -> Need.of(entry.getKey().asItem(), entry.getValue())).toList());
    }

    /** The materials of the blocks of {@code wanted} the player has not got. */
    static List<Need> materials(MachineSheet sheet, Map<Block, Integer> wanted) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return List.of();
        }
        return lackingFirst(Materials.of(sheet, wanted, item -> carried(item) + SeenChests.count(item), Stock::recipe, level.registryAccess())
                .entrySet().stream().map(entry -> Need.of(entry.getKey(), entry.getValue())).toList());
    }

    private static List<Need> lackingFirst(List<Need> needs) {
        return needs.stream().sorted(Comparator.comparing(need -> need.lacking() == 0)).toList();
    }

    static Optional<CraftingRecipe> recipe(Block block) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? Optional.empty() : RECIPES.computeIfAbsent(block, asked -> Materials.recipe(level.getRecipeManager(), level.registryAccess(), asked));
    }

    /** Asks for the statistics {@link #isOffered} reads; the answer comes a moment later. */
    static void askWhatWasHad() {
        if (Minecraft.getInstance().getConnection() != null) {
            Minecraft.getInstance().getConnection().send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS));
        }
    }

    /** The machines the guide proposes, and {@code shown} whatever led the player to it. */
    static List<MultiblockDefinition> offered(MultiblockDefinition shown) {
        if (known != MultiblockDefinitions.client()) {
            known = MultiblockDefinitions.client();
            sorted = MachineSheet.machines();
            useful = null;
        }
        return sorted.stream().filter(machine -> machine.id().equals(shown.id()) || isOffered(machine)).toList();
    }

    /** Whether the guide proposes {@code machine}: it is worth building here, the player has or had its controller, or they are in creative. */
    private static boolean isOffered(MultiblockDefinition machine) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        if (useful == null) {
            useful = MachineWork.useful(known, player.connection.getRecipeManager(), player.level().registryAccess());
        }
        Item item = machine.trigger().asItem();
        return useful.contains(machine) || player.isCreative() || carried(item) + SeenChests.count(item) > 0
                || Stream.of(Stats.ITEM_USED, Stats.ITEM_PICKED_UP, Stats.ITEM_CRAFTED).anyMatch(kind -> player.getStats().getValue(kind.get(item)) > 0);
    }

    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        RECIPES.clear();
        useful = null;
    }
}
