package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * When a founder takes their team's progression back, the website joins the one they had meanwhile to it and answers
 * for both with the one it kept. Machines placed for the other one are linked to the one it kept: loaded ones when the
 * server learns it, the others when they load. Every method runs on the server thread.
 */
public final class MergedProgressions {
    private static final Set<BlockEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());

    private MergedProgressions() {
    }

    /** Call when a linked block entity loads on the server. */
    public static <T extends BlockEntity & ProgressionLinked> void loaded(ServerLevel level, T machine) {
        LOADED.add(machine);
        long kept = ProgressionStore.get(level.getServer()).keptFor(machine.linkedProgression());
        if (kept != machine.linkedProgression()) {
            machine.linkToProgression(kept);
        }
    }

    static void merged(MinecraftServer server, long unused, long kept) {
        if (!ProgressionStore.get(server).merge(unused, kept)) {
            return;
        }
        Arffornia.LOGGER.info("Progression {} was joined to {}: linking its machines to it.", unused, kept);
        PlacedElevators.get(server).move(unused, kept);
        for (BlockEntity machine : List.copyOf(LOADED)) {
            if (machine.isRemoved()) {
                LOADED.remove(machine);
            } else if (machine instanceof ProgressionLinked linked && linked.linkedProgression() == unused && machine.getLevel() instanceof ServerLevel level && level.getServer() == server) {
                linked.linkToProgression(kept);
                level.sendBlockUpdated(machine.getBlockPos(), machine.getBlockState(), machine.getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        Progressions.refreshProgression(server, kept);
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (player.getData(ModAttachments.ACTIVE_PROGRESSION) == unused) {
                Progressions.refreshPlayer(player);
            }
        }
    }
}
