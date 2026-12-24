package fr.thegostsniperfr.arffornia.compat.ftbchunks;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Spec 023 {@code claim_entered}: fired when a player walks into a claimed chunk, or when the one they stand in is
 * claimed; {@code foreign} when the claim is another team's, {@code own} when it is theirs. Registered only when FTB Chunks is loaded.
 */
public final class ClaimWatch {
    private static final int CHECK_TICKS = 20;
    private final Map<UUID, Ground> last = new HashMap<>();

    /** Where a player stands and which team holds it, null when none does. */
    private record Ground(ChunkDimPos chunk, @Nullable UUID holder) {
    }

    public ClaimWatch() {
        NeoForge.EVENT_BUS.addListener(this::onTick);
        NeoForge.EVENT_BUS.addListener(this::onLogout);
    }

    private void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % CHECK_TICKS != 0 || !TriggerBus.listens("claim_entered")) {
            return;
        }
        ChunkDimPos here = new ChunkDimPos(player.level().dimension(), new ChunkPos(player.blockPosition()));
        if (!FTBChunksAPI.api().isManagerLoaded()) {
            return;
        }
        ClaimedChunk claim = FTBChunksAPI.api().getManager().getChunk(here);
        Ground ground = new Ground(here, claim == null ? null : claim.getTeamData().getTeam().getId());
        if (!ground.equals(last.put(player.getUUID(), ground)) && claim != null) {
            boolean own = claim.getTeamData().isTeamMember(player.getUUID());
            TriggerBus.fire(player, TriggerEvent.of("claim_entered", Map.of("foreign", !own, "own", own)));
        }
    }

    private void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        last.remove(event.getEntity().getUUID());
    }
}
