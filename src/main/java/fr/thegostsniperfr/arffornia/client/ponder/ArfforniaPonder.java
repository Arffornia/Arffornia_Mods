package fr.thegostsniperfr.arffornia.client.ponder;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.util.List;

/**
 * Opens the Arffornia Ponder scenes from anywhere on the client (the {@code scene} tutorial action, the rules page).
 * Ponder ships inside Create; without it every call is a no-op that returns false, and no Ponder class is loaded.
 */
public final class ArfforniaPonder {
    public static final ResourceLocation SPACE_ELEVATOR = id("space_elevator");
    public static final ResourceLocation STAGE_BAND = id("stage_band");
    public static final ResourceLocation SMELTER = id("smelter");
    public static final ResourceLocation ASSEMBLER = id("assembler");
    public static final List<ResourceLocation> SCENES = List.of(SPACE_ELEVATOR, STAGE_BAND, SMELTER, ASSEMBLER);

    private ArfforniaPonder() {
    }

    public static boolean available() {
        return ModList.get().isLoaded("ponder");
    }

    /** Called once at client setup. */
    public static void register() {
        if (available()) {
            PonderBridge.register();
        }
    }

    /**
     * Opens one scene by id ({@code arffornia:space_elevator}, or a bare {@code space_elevator}); the other scenes of
     * the same item follow it. False when Ponder is missing or the id is unknown.
     */
    public static boolean openScene(String sceneId) {
        ResourceLocation id = sceneId.contains(":") ? ResourceLocation.tryParse(sceneId) : ResourceLocation.tryBuild(Arffornia.MODID, sceneId);
        return id != null && SCENES.contains(id) && available() && PonderBridge.openScene(id);
    }

    /** Opens every scene of an item, what holding [W] over it does. False when it has none. */
    public static boolean openFor(ItemStack stack) {
        return !stack.isEmpty() && available() && PonderBridge.openFor(stack);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, path);
    }
}
