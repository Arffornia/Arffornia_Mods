package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.api.util.DimensionalBlockPos;
import appeng.util.Platform;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.WrenchClaims;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** AE2's own permission check also asks the claims. */
@Mixin(Platform.class)
abstract class PlatformMixin {
    @ModifyReturnValue(method = "hasPermissions", at = @At("RETURN"))
    private static boolean arffornia$claimsAnswerToo(boolean allowed, DimensionalBlockPos target, Player player) {
        return allowed && (!(player instanceof ServerPlayer server) || WrenchClaims.mayEdit(server, target.getPos()));
    }
}
