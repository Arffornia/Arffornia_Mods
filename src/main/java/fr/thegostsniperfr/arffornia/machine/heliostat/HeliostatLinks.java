package fr.thegostsniperfr.arffornia.machine.heliostat;

import fr.thegostsniperfr.arffornia.item.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Linking with the Wrench (spec 022): use it on a mirror, then on a receiver. The mirror waits on the Wrench until the
 * link is made; the receiver decides whether it is accepted.
 */
public final class HeliostatLinks {
    private HeliostatLinks() {
    }

    public static void selectMirror(ItemStack wrench, ServerPlayer player, BlockPos mirror) {
        wrench.set(ModDataComponents.HELIOSTAT_LINK.get(), GlobalPos.of(player.level().dimension(), mirror.immutable()));
        player.displayClientMessage(Component.translatable("chat.arffornia.heliostat.mirror_selected"), true);
    }

    public static ReceiverBlockEntity.Link linkTo(ItemStack wrench, ServerPlayer player, ReceiverBlockEntity receiver) {
        GlobalPos pending = wrench.get(ModDataComponents.HELIOSTAT_LINK.get());
        if (pending == null) {
            player.displayClientMessage(Component.translatable("chat.arffornia.heliostat.select_mirror_first").withStyle(ChatFormatting.YELLOW), true);
            return new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.NOT_A_MIRROR, MirrorCheck.Result.NOT_LINKED);
        }
        ServerLevel level = (ServerLevel) receiver.getLevel();
        ReceiverBlockEntity.Link link;
        if (!pending.dimension().equals(level.dimension())) {
            link = new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.TOO_FAR, MirrorCheck.Result.TOO_FAR);
        } else if (!level.isLoaded(pending.pos())) {
            link = new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.NOT_A_MIRROR, MirrorCheck.Result.UNLOADED);
        } else {
            link = receiver.link(level, pending.pos());
        }
        if (link.result() != ReceiverBlockEntity.LinkResult.FULL) {
            wrench.remove(ModDataComponents.HELIOSTAT_LINK.get());
        }
        player.displayClientMessage(message(link, receiver), true);
        return link;
    }

    private static Component message(ReceiverBlockEntity.Link link, ReceiverBlockEntity receiver) {
        return switch (link.result()) {
            case LINKED -> link.check() == MirrorCheck.Result.VALID
                    ? Component.translatable("chat.arffornia.heliostat.linked", receiver.linkedMirrors()).withStyle(ChatFormatting.GREEN)
                    : Component.translatable("chat.arffornia.heliostat.linked_not_counting", receiver.linkedMirrors(),
                            Component.translatable(link.check().translationKey())).withStyle(ChatFormatting.YELLOW);
            case ALREADY_LINKED -> Component.translatable("chat.arffornia.heliostat.already_linked").withStyle(ChatFormatting.YELLOW);
            case TOO_FAR -> Component.translatable("chat.arffornia.heliostat.too_far", MirrorCheck.MAX_DISTANCE).withStyle(ChatFormatting.RED);
            case FULL -> Component.translatable("chat.arffornia.heliostat.full", receiver.linkedMirrors()).withStyle(ChatFormatting.RED);
            case NOT_A_MIRROR -> Component.translatable("chat.arffornia.heliostat.mirror_gone").withStyle(ChatFormatting.RED);
        };
    }
}
