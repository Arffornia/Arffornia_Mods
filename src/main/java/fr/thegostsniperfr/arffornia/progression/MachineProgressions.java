package fr.thegostsniperfr.arffornia.progression;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;

import java.util.Optional;

/**
 * Rules shared by machines that belong to a progression (Space Elevator, Smelter and the other machines).
 */
public final class MachineProgressions {
    /**
     * What a machine's use returns when it refuses the player. It must consume the click: a result that does not
     * (FAIL, PASS) lets the server go on to use the held item against the machine.
     */
    public static final InteractionResult REFUSED = InteractionResult.CONSUME_PARTIAL;

    private MachineProgressions() {
    }

    /**
     * A machine may only be placed by a player whose active progression is known, so it is never left unlinked.
     * The client cannot tell and always predicts success; the server corrects it.
     */
    public static boolean canPlace(BlockPlaceContext context) {
        if (context.getLevel().isClientSide()) {
            return true;
        }
        if (context.getPlayer() instanceof ServerPlayer player
                && Progressions.activeProgressionOf(player) != ModAttachments.NO_PROGRESSION) {
            return true;
        }
        if (context.getPlayer() != null) {
            context.getPlayer().sendSystemMessage(Component.translatable("chat.arffornia.machine.no_progression").withStyle(ChatFormatting.RED));
        }
        return false;
    }

    /** Decision D9: a machine serves only the team it was placed for, never a player of another team. */
    public static boolean isOwner(ServerPlayer player, long machineProgressionId) {
        return machineProgressionId != ModAttachments.NO_PROGRESSION && Progressions.activeProgressionOf(player) == machineProgressionId;
    }

    /**
     * True when {@code player} may use the machine placed for {@code machineProgressionId}: it is their team's and it
     * may run. Otherwise tells them why not.
     */
    public static boolean checkUse(ServerPlayer player, long machineProgressionId) {
        if (machineProgressionId == ModAttachments.NO_PROGRESSION || isOwner(player, machineProgressionId)) {
            return checkServing(player, machineProgressionId);
        }
        // A retired team's members were all moved to other progressions: tell them how to recover their machine.
        if (Progressions.find(player.server, machineProgressionId).filter(ProgressionSnapshot::retired).isPresent()) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.machine.retired").withStyle(ChatFormatting.RED));
            return false;
        }
        if (Progressions.activeProgressionOf(player) == ModAttachments.NO_PROGRESSION) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.machine.player_loading").withStyle(ChatFormatting.YELLOW));
            return false;
        }
        player.sendSystemMessage(Component.translatable("chat.arffornia.machine.other_team").withStyle(ChatFormatting.RED));
        return false;
    }

    /**
     * True when the machine may run for {@code progressionId}; otherwise tells {@code player} why not.
     */
    public static boolean checkServing(ServerPlayer player, long progressionId) {
        if (progressionId == ModAttachments.NO_PROGRESSION) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.machine.not_linked").withStyle(ChatFormatting.RED));
            return false;
        }
        Optional<ProgressionSnapshot> snapshot = Progressions.find(player.server, progressionId);
        if (snapshot.isEmpty()) {
            Progressions.ensureKnown(player.server, progressionId);
            player.sendSystemMessage(Component.translatable("chat.arffornia.machine.loading").withStyle(ChatFormatting.YELLOW));
            return false;
        }
        if (snapshot.get().retired()) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.machine.retired").withStyle(ChatFormatting.RED));
            return false;
        }
        return true;
    }
}
