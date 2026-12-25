package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;

/** Reaches {@link GuidePages}, which needs GuideME's classes, only when GuideME is there. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class GuideFollowsPack {
    private static final boolean HAS_GUIDE = ModList.get().isLoaded("guideme");

    private GuideFollowsPack() {
    }

    /** Whether the guide has the page of this machine in this pack. */
    public static boolean hasMachinePage(ResourceLocation machine) {
        return HAS_GUIDE && GuidePages.has(machine.withPath(path -> "multiblocks/" + path + ".md"));
    }

    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        if (HAS_GUIDE) {
            GuidePages.recipesChanged();
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (HAS_GUIDE) {
            GuidePages.tick();
        }
    }
}
