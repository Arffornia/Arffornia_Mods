package fr.thegostsniperfr.arffornia.client.mixin;

import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import net.minecraft.Util;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Under the GUI lint a focused EditBox always shows its cursor, so whether it is in a shot does not depend on when the shot is taken. */
@Mixin(EditBox.class)
abstract class EditBoxLintMixin {
    @Shadow
    private long focusedTime;

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;getMillis()J"))
    private long arffornia$frozenBlink() {
        return GuiLint.on() ? focusedTime : Util.getMillis();
    }
}
