package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.api.features.IPlayerRegistry;
import appeng.api.networking.IGridNode;
import appeng.api.networking.spatial.ISpatialService;
import appeng.blockentity.spatial.SpatialIOPortBlockEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import net.minecraft.core.GlobalPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.UUID;

/** The spatial port follows the claim rule for machines ({@link MachineClaims}), for its whole region. */
@Mixin(SpatialIOPortBlockEntity.class)
abstract class SpatialIOPortMixin {
    @WrapMethod(method = "transition")
    private void arffornia$staysOutOfClaims(Operation<Void> original) {
        if (arffornia$regionIsOpen()) {
            original.call();
        }
    }

    @Unique
    private boolean arffornia$regionIsOpen() {
        SpatialIOPortBlockEntity port = (SpatialIOPortBlockEntity) (Object) this;
        IGridNode node = port.getMainNode().getNode();
        if (node == null || !node.isActive()) {
            return true;
        }
        ISpatialService region = node.getGrid().getSpatialService();
        if (!region.hasRegion() || !region.isValidRegion()) {
            return true;
        }
        IPlayerRegistry players = IPlayerRegistry.getMapping(port.getLevel());
        UUID owner = players == null ? null : players.getProfileId(node.getOwningPlayerId());
        return MachineClaims.mayReach(port.getLevel(), GlobalPos.of(port.getLevel().dimension(), port.getBlockPos()), owner, region.getMin(), region.getMax());
    }
}
