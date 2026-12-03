package fr.thegostsniperfr.arffornia.client.accelerator;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.client.multiblock.BuiltBlocksRenderer;
import fr.thegostsniperfr.arffornia.machine.accelerator.AcceleratorClientHooks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class AcceleratorClient {
    /** A formed detector's parts are invisible blocks this renderer draws: past vanilla's 64 blocks it was a hole in the ground across a big ring. */
    private static final int DETECTOR_VIEW_DISTANCE = 128;

    private AcceleratorClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        AcceleratorClientHooks.set(PylonScreen::show);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.ACCELERATOR_INJECTOR_BE.get(), context -> new InjectorRenderer());
        event.registerBlockEntityRenderer(ModBlockEntities.ACCELERATOR_DETECTOR_BE.get(), context -> new BuiltBlocksRenderer<>() {
            @Override
            public int getViewDistance() {
                return DETECTOR_VIEW_DISTANCE;
            }
        });
    }
}
