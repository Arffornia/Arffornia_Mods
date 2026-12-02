package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.network.ClientboundPylonScreenPacket;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The pylon screen's server side (spec 022): what it shows, and the checks every change from it goes through. Only a
 * player of the progression the pylon belongs to, within reach, may change it; a role opens at its stage; a pylon in
 * a ring is changed only while its Injector is loaded, so the ring never misses the change.
 */
public final class PylonConfig {
    public enum Result {
        APPLIED, UNLINKED, NOT_A_PYLON, TOO_FAR, NOT_YOURS, ROLE_LOCKED, BAD_VALUE, INJECTOR_UNLOADED;

        public String translationKey() {
            return "chat.arffornia.accelerator.pylon_config." + name().toLowerCase(Locale.ROOT);
        }
    }

    private PylonConfig() {
    }

    public static void open(ServerPlayer player, PylonBlockEntity pylon) {
        if (Progressions.activeProgressionOf(player) != pylon.progressionId() || pylon.progressionId() == ModAttachments.NO_PROGRESSION) {
            player.displayClientMessage(Component.translatable(Result.NOT_YOURS.translationKey()).withStyle(ChatFormatting.RED), true);
            return;
        }
        PacketDistributor.sendToPlayer(player, screen(player, pylon));
    }

    static ClientboundPylonScreenPacket screen(ServerPlayer player, PylonBlockEntity pylon) {
        int unlocked = 0;
        for (PylonRole role : PylonRole.values()) {
            if (role.isUnlocked(player.server, pylon.progressionId())) {
                unlocked |= 1 << role.ordinal();
            }
        }
        Optional<BlockPos> injector = AcceleratorRings.get(player.serverLevel()).ownerOf(pylon.getBlockPos());
        List<BlockPos> neighbours = injector.filter(player.level()::isLoaded)
                .map(player.level()::getBlockEntity)
                .filter(InjectorBlockEntity.class::isInstance)
                .map(entity -> ((InjectorBlockEntity) entity).neighbours(pylon.getBlockPos()))
                .orElse(List.of());
        return new ClientboundPylonScreenPacket(pylon.getBlockPos(), pylon.getBlockState().getBlock().getName(), pylon.role(), pylon.boost(),
                pylon.colour().getId(), pylon.maxBend(), injector, neighbours, unlocked);
    }

    /** Applies one change from the pylon screen after every check; must run on the server thread. */
    public static Result apply(ServerPlayer player, BlockPos pos, PylonRole role, int boost, int colour, boolean unlink) {
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof PylonBlockEntity pylon)) {
            return Result.NOT_A_PYLON;
        }
        if (!ServerPayloadChecks.isNear(player, pos)) {
            return Result.TOO_FAR;
        }
        if (pylon.progressionId() == ModAttachments.NO_PROGRESSION || Progressions.activeProgressionOf(player) != pylon.progressionId()) {
            return Result.NOT_YOURS;
        }
        if (boost < PylonBlockEntity.MIN_BOOST || boost > PylonBlockEntity.MAX_BOOST || colour < 0 || colour > 15) {
            return Result.BAD_VALUE;
        }
        Optional<BlockPos> owner = AcceleratorRings.get(level).ownerOf(pos);
        InjectorBlockEntity injector = null;
        if (owner.isPresent()) {
            if (!level.isLoaded(owner.get()) || !(level.getBlockEntity(owner.get()) instanceof InjectorBlockEntity entity)) {
                return Result.INJECTOR_UNLOADED;
            }
            injector = entity;
        }
        if (unlink) {
            if (injector != null) {
                injector.unlinkPylon(pylon);
            } else {
                pylon.leaveRing();
            }
            return Result.UNLINKED;
        }
        if (role != pylon.role() && !role.isUnlocked(player.server, pylon.progressionId())) {
            return Result.ROLE_LOCKED;
        }
        pylon.configure(role, boost, DyeColor.byId(colour));
        if (injector != null) {
            injector.pylonConfigured(pylon);
        }
        return Result.APPLIED;
    }

    /** Runs {@link #apply} for a payload, tells the player when it is refused, and refreshes the screen. */
    public static void handle(ServerPlayer player, BlockPos pos, PylonRole role, int boost, int colour, boolean unlink) {
        Result result = apply(player, pos, role, boost, colour, unlink);
        if (result != Result.APPLIED && result != Result.UNLINKED) {
            player.displayClientMessage(Component.translatable(result.translationKey(), role.stage()).withStyle(ChatFormatting.RED), true);
        }
        if (player.serverLevel().isLoaded(pos) && player.serverLevel().getBlockEntity(pos) instanceof PylonBlockEntity pylon
                && result != Result.NOT_YOURS && result != Result.TOO_FAR) {
            PacketDistributor.sendToPlayer(player, screen(player, pylon));
        }
    }
}
