package fr.thegostsniperfr.arffornia.mixin.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.common.entity.EnchantedFallingBlock;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.thegostsniperfr.arffornia.compat.arsnouveau.SpellClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A block thrown by a spell drops as an item where its caster may not build, as it does when the place is taken. */
@Mixin(EnchantedFallingBlock.class)
abstract class EnchantedFallingBlockMixin {
    @Shadow
    public SpellContext context;

    @Shadow
    public boolean dropItem;

    @WrapOperation(method = "groundBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean arffornia$landsOutsideClaims(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        if (SpellClaims.mayChange(level, ((Projectile) (Object) this).getOwner(), context, pos, pos)) {
            return original.call(level, pos, state, flags);
        }
        if (!dropItem || !level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
            ((Projectile) (Object) this).discard();
        }
        return false;
    }
}
