package fr.thegostsniperfr.arffornia.compat.arsnouveau;

import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.AbstractEffect;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.TileCaster;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentPierce;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectAnimate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectColdSnap;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCrush;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectCut;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectEvaporate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFreeze;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHarvest;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectIgnite;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRedstone;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRotate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectRune;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectWololo;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Spells follow the land claims: a turret or a rune by the rule for machines, a player by the player's own rights. Ars Nouveau
 * asks before breaking and placing blocks; only the effects that change blocks without asking are checked here.
 */
public final class SpellClaims {
    private static final Set<AbstractEffect> CHANGES_THE_BLOCK = Set.of(EffectAnimate.INSTANCE, EffectCrush.INSTANCE, EffectCut.INSTANCE,
            EffectHarvest.INSTANCE, EffectRotate.INSTANCE, EffectWololo.INSTANCE);
    private static final Set<AbstractEffect> CHANGES_ITS_NEIGHBOURS = Set.of(EffectColdSnap.INSTANCE, EffectEvaporate.INSTANCE, EffectFreeze.INSTANCE,
            EffectIgnite.INSTANCE, EffectRedstone.INSTANCE, EffectRune.INSTANCE);

    private SpellClaims() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SpellClaims::onEffect);
    }

    public static boolean mayChange(Level level, @Nullable Entity caster, @Nullable SpellContext spell, BlockPos from, BlockPos to) {
        if (spell != null && spell.getCaster() instanceof TileCaster machine) {
            BlockEntity tile = machine.getTile();
            return MachineClaims.mayReach(level, GlobalPos.of(tile.getLevel().dimension(), tile.getBlockPos()), caster == null ? null : caster.getUUID(), from, to);
        }
        return !(caster instanceof ServerPlayer player) || MachineClaims.mayEdit(player, from, to);
    }

    private static void onEffect(EffectResolveEvent.Pre event) {
        boolean spreads = CHANGES_ITS_NEIGHBOURS.contains(event.resolveEffect);
        if (event.world.isClientSide() || !spreads && !CHANGES_THE_BLOCK.contains(event.resolveEffect) || !changesBlocks(event)) {
            return;
        }
        int reach = reach(event) + (spreads ? 1 : 0);
        BlockPos hit = event.rayTraceResult instanceof BlockHitResult block ? block.getBlockPos() : BlockPos.containing(event.rayTraceResult.getLocation());
        if (!mayChange(event.world, event.shooter, event.context, hit.offset(-reach, 0, -reach), hit.offset(reach, 0, reach))) {
            event.setCanceled(true);
        }
    }

    /** How far to the side the effect goes: Ars Nouveau centres its area on the block, and pierces away from the face that was hit. */
    private static int reach(EffectResolveEvent.Pre event) {
        int area = (int) Math.ceil(event.spellStats.getAoeMultiplier());
        int pierce = event.spellStats.getBuffCount(AugmentPierce.INSTANCE);
        if (event.resolveEffect == EffectColdSnap.INSTANCE) {
            return area + pierce;
        }
        boolean isSideHit = event.rayTraceResult instanceof BlockHitResult hit && !hit.isInside() && hit.getDirection().getAxis().isHorizontal();
        return (1 + area) / 2 + (isSideHit ? pierce : 0);
    }

    /** On a creature these effects leave the blocks alone, except the ice shards of Cold Snap. */
    private static boolean changesBlocks(EffectResolveEvent.Pre event) {
        return event.rayTraceResult.getType() == HitResult.Type.BLOCK
                || event.rayTraceResult.getType() == HitResult.Type.ENTITY && event.resolveEffect == EffectColdSnap.INSTANCE;
    }
}
