package fr.thegostsniperfr.arffornia.compat.ftbchunks;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.ModList;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/** Keeps a building that grows by itself out of other teams' FTB Chunks claims. */
public final class SiteClaims {
    private static final boolean CLAIMS_LOADED = ModList.get().isLoaded("ftbchunks");

    private SiteClaims() {
    }

    /**
     * The first of {@code cells} in the claim of a team none of {@code builders} is in. Who claimed the ground under the
     * post says nothing: a neighbour can do that too. Empty without FTB Chunks.
     */
    public static Optional<BlockPos> foreign(ServerLevel level, Collection<UUID> builders, Collection<BlockPos> cells) {
        return CLAIMS_LOADED ? ClaimCheck.foreign(level, builders, cells) : Optional.empty();
    }

    /** Holds the FTB Chunks references so this class loads only when the mod is present. */
    private static final class ClaimCheck {
        static Optional<BlockPos> foreign(ServerLevel level, Collection<UUID> builders, Collection<BlockPos> cells) {
            if (!FTBChunksAPI.api().isManagerLoaded()) {
                return Optional.empty();
            }
            ClaimedChunkManager manager = FTBChunksAPI.api().getManager();
            return cells.stream().filter(cell -> {
                ClaimedChunk claim = manager.getChunk(new ChunkDimPos(level.dimension(), new ChunkPos(cell)));
                return claim != null && builders.stream().noneMatch(claim.getTeamData()::isTeamMember);
            }).findFirst();
        }
    }
}
