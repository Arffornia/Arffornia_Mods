package fr.thegostsniperfr.arffornia.machine.heliostat;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

@EventBusSubscriber(modid = Arffornia.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class HeliostatCapabilities {
    private HeliostatCapabilities() {
    }

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.STEAM_TURBINE_BE.get(), (turbine, side) -> turbine.steam());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.STEAM_TURBINE_BE.get(), (turbine, side) -> turbine.energy());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.HELIOSTAT_RECEIVER_BE.get(), (receiver, side) -> receiver.ports());
    }
}
