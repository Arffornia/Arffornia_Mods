package fr.thegostsniperfr.arffornia.client.cosmetic;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundOutfitPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CosmeticClient {
    private CosmeticClient() {
    }

    @SubscribeEvent
    public static void onSetup(FMLClientSetupEvent event) {
        ClientboundOutfitPacket.showWith(WornCosmetics::accept);
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        event.getSkins().forEach(skin -> {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new HatLayer(renderer));
            }
        });
    }

    static boolean isNear(Vec3 place, double farthest) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(place) < farthest * farthest;
    }
}
