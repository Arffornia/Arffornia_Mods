package fr.thegostsniperfr.arffornia.compat.ftbchunks;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.ModList;

import java.util.Collection;
import java.util.Optional;

/** Keeps a building that grows by itself out of other teams' FTB Chunks claims. */
public final class SiteClaims {
    private static final boolean CLAIMS_LOADED = ModList.get().isLoaded("ftbchunks");

    private SiteClaims() {
    }

    /**
     * The first of {@code cells} in a claim that is not the builders': neither the team that claimed {@code home} nor
     * one of {@code builders} owns it. Empty without FTB Chunks.
     */
    public static Optional<BlockPos> foreign(ServerLevel level, BlockPos home, Collection<ServerPlayer> builders, Collection<BlockPos> cells) {
        return CLAIMS_LOADED ? ClaimCheck.foreign(level, home, builders, cells) : Optional.empty();
    }

    /** Holds the FTB Chunks references so this class loads only when the mod is present. */
    private static final class ClaimCheck {
        static Optional<BlockPos> foreign(ServerLevel level, BlockPos home, Collection<ServerPlayer> builders, Collection<BlockPos> cells) {
            if (!FTBChunksAPI.api().isManagerLoaded()) {
                return Optional.empty();
            }
            ClaimedChunkManager manager = FTBChunksAPI.api().getManager();
            ClaimedChunk ours = manager.getChunk(new ChunkDimPos(level.dimension(), new ChunkPos(home)));
            return cells.stream().filter(cell -> {
                ClaimedChunk claim = manager.getChunk(new ChunkDimPos(level.dimension(), new ChunkPos(cell)));
                return claim != null && (ours == null || !claim.getTeamData().getTeam().getId().equals(ours.getTeamData().getTeam().getId()))
                        && builders.stream().noneMatch(player -> claim.getTeamData().isTeamMember(player.getUUID()));
            }).findFirst();
        }
    }
}
