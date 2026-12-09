package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.menu.me.items.CraftingTermMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CraftingTermMenu.class)
public interface CraftingTermMenuAccess {
    @Invoker("updateCurrentRecipeAndOutput")
    void arffornia$updateOutput(boolean forceUpdate);
}
