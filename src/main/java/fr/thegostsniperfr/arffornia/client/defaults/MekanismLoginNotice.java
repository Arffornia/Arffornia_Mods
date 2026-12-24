package fr.thegostsniperfr.arffornia.client.defaults;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;

import java.util.Arrays;

/**
 * Keeps Mekanism's "currently in alpha" line out of the chat: it told pack makers about the first 1.21 builds and covers
 * a third of a player's screen at every login. Mekanism 10.7.14 always sends it outside a dev environment, whatever its
 * config says; 10.7.15 no longer does. Delete this class once the packs ship 10.7.15 or later.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class MekanismLoginNotice {
    private static final String KEY = "constants.mekanism.alpha_warning";

    private MekanismLoginNotice() {
    }

    @SubscribeEvent
    public static void onSystemMessage(ClientChatReceivedEvent.System event) {
        if (!event.isOverlay() && isNotice(event.getMessage())) {
            event.setCanceled(true);
            Arffornia.LOGGER.info("Left out of the chat: {}", event.getMessage().getString());
        }
    }

    /** Mekanism wraps the line in a "[Mekanism] ..." format, so it is an argument of the message. */
    static boolean isNotice(Component message) {
        return message.getSiblings().stream().anyMatch(MekanismLoginNotice::isNotice) || message.getContents() instanceof TranslatableContents text
                && (text.getKey().equals(KEY) || Arrays.stream(text.getArgs()).anyMatch(part -> part instanceof Component inner && isNotice(inner)));
    }
}
