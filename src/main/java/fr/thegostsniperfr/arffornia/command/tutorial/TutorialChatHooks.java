package fr.thegostsniperfr.arffornia.command.tutorial;

import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.level.ServerPlayer;

/**
 * The queue and the room offer said in chat, with clickable {@code Go now} and {@code Later}. The client cards of
 * phase B replace it ({@code Tutorials.removeHooks(TutorialChatHooks.INSTANCE)}).
 */
public final class TutorialChatHooks implements TutorialHooks {
    public static final TutorialChatHooks INSTANCE = new TutorialChatHooks();

    private TutorialChatHooks() {
    }

    @Override
    public void queued(ServerPlayer player, TutorialDef def, int position) {
        if (position > 1) {
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.queued", position).withStyle(ChatFormatting.YELLOW));
        } else if (position == 0) {
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.queue_left").withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public void roomReady(ServerPlayer player, TutorialDef def, int seconds) {
        player.sendSystemMessage(ServerLang.translatable("chat.arffornia.tutorial.room_ready", seconds).withStyle(ChatFormatting.GREEN)
                .append(" ").append(ServerLang.translatable("chat.arffornia.tutorial.room_go").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tutorial queue go"))))
                .append(" ").append(ServerLang.translatable("chat.arffornia.tutorial.room_later").withStyle(style -> style.withColor(ChatFormatting.GRAY)
                        .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tutorial queue later")))));
    }
}
