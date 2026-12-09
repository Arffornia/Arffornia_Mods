package fr.thegostsniperfr.arffornia.machine.heliostat;

import fr.thegostsniperfr.arffornia.item.ModDataComponents;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.Progressions;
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
        if (player.level().getBlockEntity(mirror) instanceof MirrorBlockEntity entity && !mayLink(player, entity.progressionId())) {
            wrench.remove(ModDataComponents.WRENCH_LINK.get());
            player.displayClientMessage(Component.translatable("chat.arffornia.machine.other_team").withStyle(ChatFormatting.RED), true);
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
        if (!pending.dimension().equals(level.dimension())) {
            link = new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.TOO_FAR, MirrorCheck.Result.TOO_FAR);
        } else if (!level.isLoaded(pending.pos())) {
            link = new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.NOT_A_MIRROR, MirrorCheck.Result.UNLOADED);
        } else if (!mayLink(player, receiver.progressionId())
                || level.getBlockEntity(pending.pos()) instanceof MirrorBlockEntity mirror && !mayLink(player, mirror.progressionId())) {
            link = new ReceiverBlockEntity.Link(ReceiverBlockEntity.LinkResult.NOT_YOURS, MirrorCheck.Result.NOT_LINKED);
        } else {
            link = receiver.link(level, pending.pos());
            if (link.result() == ReceiverBlockEntity.LinkResult.LINKED) {
                claimIfUnowned(player, receiver, level.getBlockEntity(pending.pos()));
            }
        }
        if (link.result() != ReceiverBlockEntity.LinkResult.FULL) {
            wrench.remove(ModDataComponents.WRENCH_LINK.get());
        }
        player.displayClientMessage(message(link, receiver), true);
        return link;
    }

    /** A heliostat placed before ownership belongs to no team: the first team to link it takes it. */
    private static boolean mayLink(ServerPlayer player, long owner) {
        return owner == ModAttachments.NO_PROGRESSION || MachineProgressions.isOwner(player, owner);
    }

    private static void claimIfUnowned(ServerPlayer player, ReceiverBlockEntity receiver, @Nullable BlockEntity mirror) {
        long team = Progressions.activeProgressionOf(player);
        if (team == ModAttachments.NO_PROGRESSION) {
            return;
        }
        if (receiver.progressionId() == ModAttachments.NO_PROGRESSION) {
            receiver.claim(team);
        }
        if (mirror instanceof MirrorBlockEntity entity && entity.progressionId() == ModAttachments.NO_PROGRESSION) {
            entity.claim(team);
        }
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
