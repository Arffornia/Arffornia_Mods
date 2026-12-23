package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.gift.MilestoneGift;
import fr.thegostsniperfr.arffornia.gift.MilestoneGifts;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** The chat line of each loaded milestone gift, as its milestone completes, then one that finds the inventory full. */
final class GiftScene {
    private static final int INVENTORY_SLOTS = 36;

    private GiftScene() {
    }

    static List<Shot> build(ServerPlayer player, BlockPos origin) {
        // The fake backend has no join sync, and only a player whose team is confirmed gets a gift.
        ProgressionBackends.fake().linkPlayer(player.getUUID(), Progressions.activeProgressionOf(player));
        Progressions.refreshPlayer(player);
        Vec3 eye = Vec3.atCenterOf(origin.above(3));
        List<MilestoneGift> gifts = MilestoneGifts.gifts().stream().sorted(Comparator.comparing(MilestoneGift::id)).toList();
        List<Shot> shots = new ArrayList<>();
        for (MilestoneGift gift : gifts) {
            boolean full = gift == gifts.getLast();
            shots.add(new Shot("gift_" + gift.id().getPath() + (full ? "_full_inventory" : ""), eye, eye.add(0, 0, 8), Optional.empty(),
                    server -> player.getData(ModAttachments.MILESTONE_GIFTS_RECEIVED).size() > gifts.indexOf(gift),
                    server -> complete(server, player, gift, full), true));
        }
        return shots;
    }

    private static void complete(MinecraftServer server, ServerPlayer player, MilestoneGift gift, boolean fullInventory) {
        if (fullInventory) {
            for (int slot = 0; slot < INVENTORY_SLOTS; slot++) {
                if (player.getInventory().getItem(slot).isEmpty()) {
                    player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
                }
            }
        }
        Progressions.recordCompletedKey(server, Progressions.activeProgressionOf(player), gift.milestone());
    }
}
