package fr.thegostsniperfr.arffornia.machine.accelerator;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/**
 * Reads blocks for one ring check, looking each chunk up once: a segment's cells mostly share a chunk, and the
 * level's own lookups cost one chunk search per read. A chunk that is not loaded is never loaded; its cells read as
 * unloaded (research rule R3).
 */
final class LoadedChunks implements BlockGetter {
    private final ServerLevel level;
    private final Long2ObjectMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
    private long lastKey = Long.MIN_VALUE;
    @Nullable
    private LevelChunk last;

    LoadedChunks(ServerLevel level) {
        this.level = level;
    }

    @Nullable
    private LevelChunk chunk(BlockPos pos) {
        int x = SectionPos.blockToSectionCoord(pos.getX());
        int z = SectionPos.blockToSectionCoord(pos.getZ());
        long key = ChunkPos.asLong(x, z);
        if (key != lastKey) {
            lastKey = key;
            last = chunks.computeIfAbsent(key, ignored -> level.getChunkSource().getChunkNow(x, z));
        }
        return last;
    }

    boolean isLoaded(BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && chunk(pos) != null;
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        LevelChunk chunk = chunk(pos);
        return chunk == null ? null : chunk.getBlockEntity(pos);
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        LevelChunk chunk = chunk(pos);
        return chunk == null ? Blocks.VOID_AIR.defaultBlockState() : chunk.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        LevelChunk chunk = chunk(pos);
        return chunk == null ? Fluids.EMPTY.defaultFluidState() : chunk.getFluidState(pos);
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return level.getMinBuildHeight();
    }
}
