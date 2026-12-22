package fr.thegostsniperfr.arffornia.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface ChunkMapInvoker {
    /** Queues the write of one changed chunk. */
    @Invoker("save")
    boolean arffornia$save(ChunkAccess chunk);
}
