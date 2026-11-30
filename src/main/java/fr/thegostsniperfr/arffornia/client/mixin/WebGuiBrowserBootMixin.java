package fr.thegostsniperfr.arffornia.client.mixin;

import land.webgui.browser.BrowserBoot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.ArrayList;
import java.util.List;

/**
 * WebGUI 2.0.0 hardcodes its Chromium flags. Its bundled jcef_helper (jcefmaven 1.0.66, CEF 135) aborts with
 * "stack smashing detected" whenever a utility process exits, and the component updater starts one to unzip
 * every download: a ~100 MB core dump every ~35 s while the game runs. The progression page needs no component.
 */
@Mixin(value = BrowserBoot.class, remap = false)
abstract class WebGuiBrowserBootMixin {
    private static final String DISABLE_COMPONENT_UPDATE = "--disable-component-update";

    @ModifyArg(
            method = "start",
            at = @At(
                    value = "INVOKE",
                    target = "Lspace/webgui/wmc/core/RuntimeSettings;extraArguments(Ljava/util/List;)Lspace/webgui/wmc/core/RuntimeSettings;"))
    private static List<String> arffornia$disableComponentUpdate(List<String> chromiumFlags) {
        List<String> flags = new ArrayList<>(chromiumFlags);
        flags.add(DISABLE_COMPONENT_UPDATE);
        return flags;
    }
}
