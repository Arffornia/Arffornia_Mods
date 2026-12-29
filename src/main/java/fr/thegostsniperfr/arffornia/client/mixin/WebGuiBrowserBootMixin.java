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
 *
 * <p>On Linux Chromium also asks the desktop's password store (KWallet, GNOME Keyring) for a key at every start, and the
 * desktop then asks the player to let "Chromium" in. The page keeps no password: it does without that store.
 */
@Mixin(value = BrowserBoot.class, remap = false)
abstract class WebGuiBrowserBootMixin {
    private static final List<String> FLAGS = List.of("--disable-component-update", "--password-store=basic");

    @ModifyArg(
            method = "start",
            at = @At(
                    value = "INVOKE",
                    target = "Lspace/webgui/wmc/core/RuntimeSettings;extraArguments(Ljava/util/List;)Lspace/webgui/wmc/core/RuntimeSettings;"))
    private static List<String> arffornia$addFlags(List<String> chromiumFlags) {
        List<String> flags = new ArrayList<>(chromiumFlags);
        flags.addAll(FLAGS);
        return flags;
    }
}
