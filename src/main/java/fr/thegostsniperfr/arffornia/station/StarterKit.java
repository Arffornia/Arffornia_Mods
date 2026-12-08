package fr.thegostsniperfr.arffornia.station;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.item.StationCompassItem;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The kit a player gets once, on their first join: the configured food and the Station Compass. */
public final class StarterKit {
    private StarterKit() {
    }

    public static List<ItemStack> items(ServerPlayer player) {
        List<ItemStack> items = new ArrayList<>();
        items.add(StationCompassItem.pointing(StationTeleport.destination(player.server, StationConfig.zone()).global()));
        for (String entry : StationConfig.STARTER_KIT.get()) {
            String[] parts = entry.split(" ");
            ResourceLocation id = ResourceLocation.parse(parts[0]);
            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                Arffornia.LOGGER.warn("Starter kit item {} does not exist, skipped", id);
                continue;
            }
            items.add(new ItemStack(BuiltInRegistries.ITEM.get(id), Integer.parseInt(parts[1])));
        }
        return items;
    }

    /** Gives the kit unless this player already had it; returns whether it was given. */
    public static boolean giveOnce(ServerPlayer player) {
        StationState state = player.getData(ModAttachments.STATION);
        if (state.kitGiven()) {
            return false;
        }
        player.setData(ModAttachments.STATION, state.withKitGiven());
        for (ItemStack stack : items(player)) {
            player.getInventory().placeItemBackInInventory(stack);
        }
        return true;
    }
}
