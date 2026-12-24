package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.paths.PathTitles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;

/** A player's level title over their head, as the player list shows it. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class NameTitles {
    private NameTitles() {
    }

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player player && Minecraft.getInstance().getConnection() != null) {
            PlayerInfo listed = Minecraft.getInstance().getConnection().getPlayerInfo(player.getUUID());
            if (listed != null) {
                PathTitles.withTitleOf(listed.getTabListDisplayName(), event.getContent()).ifPresent(event::setContent);
            }
        }
    }
}
