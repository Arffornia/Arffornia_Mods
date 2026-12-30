package fr.thegostsniperfr.arffornia.compat.ftbchunks;

import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbchunks.api.FTBChunksTags;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * The claim rule for machines, the one FTB Chunks has for pistons: a machine works on unclaimed land, on the land of the
 * team it stands on, and in claims whose block editing is public. A machine that knows its owner also works in that
 * player's claims from anywhere.
 */
public final class MachineClaims {
    private static final boolean CLAIMS_LOADED = ModList.get().isLoaded("ftbchunks");
    /** How far from itself, in blocks, a mob changes blocks. */
    private static final int MOB_REACH = 5;

    private MachineClaims() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(MachineClaims::onMobGriefing);
    }

    public static boolean mayReach(Level level, BlockPos machine, BlockPos target) {
        return mayReach(level, GlobalPos.of(level.dimension(), machine), null, target, target);
    }

    /** For a machine that may have come from another dimension: {@code machine} is where it was built. */
    public static boolean mayReach(Level level, GlobalPos machine, BlockPos target) {
        return mayReach(level, machine, null, target, target);
    }

    /** Whether every chunk of the box is open to the machine. */
    public static boolean mayReach(Level level, GlobalPos machine, @Nullable UUID owner, BlockPos from, BlockPos to) {
        return !CLAIMS_LOADED || !(level instanceof ServerLevel server) || ClaimCheck.mayReach(server, machine, owner, from, to);
    }

    /** Whether the player may change blocks in every chunk of the box, for what a player does from afar. */
    public static boolean mayEdit(ServerPlayer player, BlockPos from, BlockPos to) {
        return !CLAIMS_LOADED || ClaimCheck.mayEdit(player, from, to);
    }

    /** Whether no claim within {@code radius} blocks refuses explosions. */
    public static boolean mayExplode(Level level, BlockPos center, int radius) {
        return !CLAIMS_LOADED || !(level instanceof ServerLevel server)
                || ClaimCheck.allClaims(server, around(center, -radius), around(center, radius), ChunkTeamData::canExplosionsDamageTerrain);
    }

    private static void onMobGriefing(EntityMobGriefingEvent event) {
        if (event.getEntity() != null && event.getEntity().level() instanceof ServerLevel level
                && event.getEntity().getType().is(FTBChunksTags.Entities.ENTITY_MOB_GRIEFING_BLACKLIST_TAG)) {
            BlockPos pos = event.getEntity().blockPosition();
            if (!ClaimCheck.allClaims(level, around(pos, -MOB_REACH), around(pos, MOB_REACH), ChunkTeamData::allowMobGriefing)) {
                event.setCanGrief(false);
            }
        }
    }

    private static BlockPos around(BlockPos pos, int horizontal) {
        return pos.offset(horizontal, 0, horizontal);
    }

    /** Holds the FTB Chunks references so this class loads only when the mod is present. */
    private static final class ClaimCheck {
        static boolean mayReach(ServerLevel level, GlobalPos machine, @Nullable UUID owner, BlockPos from, BlockPos to) {
            ChunkPos home = new ChunkPos(machine.pos());
            boolean staysHome = machine.dimension() == level.dimension() && new ChunkPos(from).equals(home) && new ChunkPos(to).equals(home);
            if (staysHome || !FTBChunksWorldConfig.PISTON_PROTECTION.get() || !FTBChunksAPI.api().isManagerLoaded()) {
                return true;
            }
            ClaimedChunk source = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(machine.dimension(), home));
            UUID sourceTeam = source == null ? null : source.getTeamData().getTeam().getId();
            return allClaims(level, from, to, claim -> claim.getTeam().getId().equals(sourceTeam)
                    || claim.getTeam().getProperty(FTBChunksProperties.BLOCK_EDIT_MODE) == PrivacyMode.PUBLIC
                    || owner != null && mayEdit(claim, owner));
        }

        /** The bucket's protection reads the "edit blocks" setting alone, without the exceptions made for some blocks. */
        static boolean mayEdit(ServerPlayer player, BlockPos from, BlockPos to) {
            return !FTBChunksAPI.api().isManagerLoaded() || ChunkPos.rangeClosed(new ChunkPos(from), new ChunkPos(to)).noneMatch(chunk ->
                    FTBChunksAPI.api().getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND, chunk.getWorldPosition(), Protection.EDIT_FLUID, null));
        }

        private static boolean mayEdit(ChunkTeamData claim, UUID player) {
            return claim.isTeamMember(player)
                    || claim.getTeam().getProperty(FTBChunksProperties.BLOCK_EDIT_MODE) == PrivacyMode.ALLIES && claim.isAlly(player);
        }

        static boolean allClaims(ServerLevel level, BlockPos from, BlockPos to, Predicate<ChunkTeamData> open) {
            if (FTBChunksWorldConfig.DISABLE_PROTECTION.get() || !FTBChunksAPI.api().isManagerLoaded()) {
                return true;
            }
            return ChunkPos.rangeClosed(new ChunkPos(from), new ChunkPos(to)).allMatch(chunk -> {
                ClaimedChunk claim = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level.dimension(), chunk));
                return claim == null || open.test(claim.getTeamData());
            });
        }
    }
}
