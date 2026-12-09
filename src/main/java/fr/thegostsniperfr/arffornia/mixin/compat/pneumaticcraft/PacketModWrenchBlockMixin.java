package fr.thegostsniperfr.arffornia.mixin.compat.pneumaticcraft;

import fr.thegostsniperfr.arffornia.compat.ftbchunks.WrenchClaims;
import me.desht.pneumaticcraft.common.network.PacketModWrenchBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Another mod's wrench on a PneumaticCraft block or entity is cancelled on the client and replayed on the server by
 * this packet, so the server never sees a block-use event and FTB Chunks never checks the claim: sneaking dismantles
 * the block. The packet now needs the claim's break right, like any wrench ({@link WrenchClaims}), at the sent
 * position and, for an entity, where the entity really is: the client picks both independently.
 */
@Mixin(PacketModWrenchBlock.class)
abstract class PacketModWrenchBlockMixin {
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private static void arffornia$requireClaimEdit(PacketModWrenchBlock message, IPayloadContext ctx, CallbackInfo ci) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        Level level = player.level();
        BlockPos pos = message.pos();
        // PneumaticCraft drops a packet for an unloaded position; the claim check would load the chunk first.
        if (!level.isAreaLoaded(pos, 0)) {
            ci.cancel();
            return;
        }
        BlockPos target = message.context().map(side -> pos, entityId -> {
            Entity entity = level.getEntity(entityId);
            return entity == null ? pos : entity.blockPosition();
        });
        if (!WrenchClaims.mayEdit(player, pos) || !WrenchClaims.mayEdit(player, target)) {
            ci.cancel();
        }
    }
}
