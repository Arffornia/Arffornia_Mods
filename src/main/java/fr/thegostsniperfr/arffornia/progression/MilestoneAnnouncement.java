package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Tells every online player that a milestone was completed, with its title in that player's own language. */
public final class MilestoneAnnouncement {
    private static final String SERVER_LANGUAGE = "en_us";

    private MilestoneAnnouncement() {
    }

    /** @param fetchedName the title the website sent for the completing player, used when the model has none */
    public static void broadcast(MinecraftServer server, Component completedBy, String milestoneKey, String fetchedName) {
        ProgressionModel model = ProgressionModels.current(server);
        server.sendSystemMessage(messageFor(completedBy, model, milestoneKey, fetchedName, SERVER_LANGUAGE));
        for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
            recipient.sendSystemMessage(messageFor(completedBy, model, milestoneKey, fetchedName, recipient.clientInformation().language()));
        }
    }

    public static Component messageFor(Component completedBy, ProgressionModel model, String milestoneKey, String fetchedName, String language) {
        String title = model.titleIn(milestoneKey, language).orElse(fetchedName);
        return Component.translatable("chat.arffornia.milestone.completed",
                completedBy,
                WebsiteText.of(title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }
}
