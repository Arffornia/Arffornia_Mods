package fr.thegostsniperfr.arffornia.machine.heliostat;

import fr.thegostsniperfr.arffornia.item.ModDataComponents;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Linking with the Wrench (spec 022): use it on a mirror, then on a receiver. The mirror waits on the Wrench until the
 * link is made; the receiver decides whether it is accepted.
 */
public final class HeliostatLinks {
    private HeliostatLinks() {
    }

    public static void selectMirror(ItemStack wrench, ServerPlayer player, BlockPos mirror) {
        Component refused = player.level().getBlockEntity(mirror) instanceof MirrorBlockEntity entity ? refusal(player, entity.progressionId()) : null;
        if (refused != null) {
            wrench.remove(ModDataComponents.WRENCH_LINK.get());
            player.displayClientMessage(refused, true);
            return;
        }
        wrench.set(ModDataComponents.WRENCH_LINK.get(), GlobalPos.of(player.level().dimension(), mirror.immutable()));
        player.displayClientMessage(Component.translatable("chat.arffornia.heliostat.mirror_selected"), true);
    }

    public static ReceiverBlockEntity.Link linkTo(ItemStack wrench, ServerPlayer player, ReceiverBlockEntity receiver) {
        GlobalPos pending = wrench.get(ModDataComponents.WRENCH_LINK.get());
        if (pending == null) {
            player.displayClientMessage(Component.translatable("chat.arffornia.heliostat.select_mirror_first").withStyle(ChatFormatting.YELLOW), true);
            return new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.NOT_A_MIRROR, MirrorCheck.Result.NOT_LINKED);
        }
        ServerLevel level = (ServerLevel) receiver.getLevel();
        ReceiverBlockEntity.Link link;
        Component refused = null;
        if (!pending.dimension().equals(level.dimension())) {
            link = new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.TOO_FAR, MirrorCheck.Result.TOO_FAR);
        } else if (!level.isLoaded(pending.pos())) {
            link = new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.NOT_A_MIRROR, MirrorCheck.Result.UNLOADED);
        } else {
            refused = refusalToLink(player, receiver, level.getBlockEntity(pending.pos()));
            link = refused != null ? new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.NOT_YOURS, MirrorCheck.Result.NOT_LINKED)
                    : receiver.link(level, pending.pos());
        }
        if (link.result() != ReceiverBlockEntity.LinkResult.FULL) {
            wrench.remove(ModDataComponents.WRENCH_LINK.get());
        }
        player.displayClientMessage(refused != null ? refused : message(link, receiver), true);
        return link;
    }

    /**
     * Why {@code player} may not link a heliostat block of team {@code owner} (decision D9), or null when they may. One
     * placed before heliostats had an owner belongs to no team and is linked by nobody, like an unlinked machine: it is
     * picked up and placed again.
     */
    @Nullable
    private static Component refusal(ServerPlayer player, long owner) {
        if (owner == ModAttachments.NO_PROGRESSION) {
            return Component.translatable("chat.arffornia.machine.not_linked").withStyle(ChatFormatting.RED);
        }
        return MachineProgressions.isOwner(player, owner) ? null
                : Component.translatable("chat.arffornia.machine.other_team").withStyle(ChatFormatting.RED);
    }

    @Nullable
    private static Component refusalToLink(ServerPlayer player, ReceiverBlockEntity receiver, @Nullable BlockEntity mirror) {
        Component refused = refusal(player, receiver.progressionId());
        if (refused == null && mirror instanceof MirrorBlockEntity entity) {
            refused = refusal(player, entity.progressionId());
        }
        return refused;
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
            case NOT_YOURS -> Component.translatable("chat.arffornia.machine.other_team").withStyle(ChatFormatting.RED);
        };
    }
}
