package fr.thegostsniperfr.arffornia.client;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.create.KineticPortGear;
import fr.thegostsniperfr.arffornia.client.keys.PackKeyDefaults;
import fr.thegostsniperfr.arffornia.compat.create.CreateCompat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;

/** Client-only constructor: runs at mod construction, before NeoForge registers the mod keys or saves options.txt. */
@Mod(value = Arffornia.MODID, dist = Dist.CLIENT)
public final class ArfforniaClientMod {
    public ArfforniaClientMod() {
        PackKeyDefaults.captureSavedBindings();
        if (ModList.get().isLoaded(CreateCompat.MOD_ID)) {
            KineticPortGear.init();
        }
    }
}
