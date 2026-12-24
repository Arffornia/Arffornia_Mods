package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.menu.me.items.PatternEncodingTermMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PatternEncodingTermMenu.class)
public interface PatternEncodingTermMenuAccess {
    @Invoker("getAndUpdateOutput")
    ItemStack arffornia$updateOutput();
}
