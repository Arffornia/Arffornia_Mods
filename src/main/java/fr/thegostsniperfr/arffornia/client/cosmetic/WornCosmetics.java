package fr.thegostsniperfr.arffornia.client.cosmetic;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.tutorial.CinematicBodies;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.cosmetic.Outfit;
import fr.thegostsniperfr.arffornia.network.ClientboundOutfitPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** What the server said each player wears, and whether it is drawn now. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class WornCosmetics {
    private static final double FARTHEST_HAT = 48;
    private static final Map<UUID, Outfit> OUTFITS = new HashMap<>();

    private WornCosmetics() {
    }

    static void accept(ClientboundOutfitPacket packet) {
        if (packet.outfit().equals(Outfit.NONE)) {
            OUTFITS.remove(packet.player());
        } else {
            OUTFITS.put(packet.player(), packet.outfit());
        }
    }

    /** An invisible player is given away by nothing, not even to their team, which sees them through. */
    private static Outfit drawn(Player player) {
        boolean isOthers = player != Minecraft.getInstance().player;
        return player.isInvisible() || player.isSpectator() || CinematicBodies.hidden(player) || isOthers && !ClientConfig.OTHERS_COSMETICS.get()
                ? Outfit.NONE : OUTFITS.getOrDefault(player.getUUID(), Outfit.NONE);
    }

    static Optional<ResourceLocation> pet(Player player) {
        return drawn(player).pet();
    }

    /**
     * The hat is drawn in place of a helmet, which still protects. A block, a skull or goggles on the head were put there
     * to be seen: they stay, and the hat gives way. From afar the helmet is back, as no hat is drawn.
     */
    static Optional<ResourceLocation> hat(Player player) {
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        return head.isEmpty() || head.getItem() instanceof ArmorItem armour && armour.getEquipmentSlot() == EquipmentSlot.HEAD
                ? drawn(player).hat().filter(key -> CosmeticClient.isNear(player.position(), FARTHEST_HAT)) : Optional.empty();
    }

    public static boolean hidesHelmet(LivingEntity entity) {
        return entity instanceof Player player && hat(player).isPresent();
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        OUTFITS.clear();
    }
}
