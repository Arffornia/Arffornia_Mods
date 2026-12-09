package fr.thegostsniperfr.arffornia.mixin.compat.sophisticated;

import net.minecraft.world.Container;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CraftingUpgradeContainer.class)
public interface CraftingUpgradeContainerAccess {
    @Invoker("onCraftMatrixChanged")
    void arffornia$rematch(Container grid);
}
