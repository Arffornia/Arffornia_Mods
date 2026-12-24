package fr.thegostsniperfr.arffornia.creative;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.GuideBook;
import fr.thegostsniperfr.arffornia.item.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Arffornia.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ARFFORNIA_TAB = CREATIVE_MODE_TABS.register("arffornia_tab",
            () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModItems.WRENCH.get()))
                    .title(Component.translatable("creativetab.arffornia_tab"))
                    .displayItems((displayParameters, output) -> {
                        output.accept(ModItems.WRENCH.get());
                        GuideBook.stack().ifPresent(output::accept);
                        output.accept(ModItems.STATION_COMPASS.get());
                        output.accept(ModBlocks.SPACE_ELEVATOR.get());
                        output.accept(ModBlocks.SMELTER_CONTROLLER.get());
                        output.accept(ModBlocks.ALLOY_CRUCIBLE.get());
                        output.accept(ModBlocks.MOLTEN_CHANNEL.get());
                        output.accept(ModBlocks.MACHINE_CASING.get());
                        output.accept(ModBlocks.ITEM_INPUT_PORT.get());
                        output.accept(ModBlocks.ITEM_OUTPUT_PORT.get());
                        output.accept(ModBlocks.ENERGY_INPUT_PORT.get());
                        output.accept(ModBlocks.HELIOSTAT_RECEIVER.get());
                        output.accept(ModBlocks.HELIOSTAT_MIRROR.get());
                        output.accept(ModBlocks.STEAM_TURBINE.get());
                        output.accept(ModBlocks.SETTLING_TANK_CONTROLLER.get());
                        output.accept(ModBlocks.SETTLING_TANK_CASING.get());
                        output.accept(ModBlocks.FLUID_INPUT_PORT.get());
                        output.accept(ModBlocks.FLUID_OUTPUT_PORT.get());
                        output.accept(ModItems.SLAG.get());
                        output.accept(ModBlocks.TUNNEL_KILN_ENTRY.get());
                        output.accept(ModBlocks.TUNNEL_KILN_CASING.get());
                        output.accept(ModBlocks.TUNNEL_KILN_EXIT.get());
                        output.accept(ModBlocks.INJECTOR_CONTROLLER.get());
                        output.accept(ModBlocks.PYLON_MK1.get());
                        output.accept(ModBlocks.PYLON_MK2.get());
                        output.accept(ModBlocks.PYLON_MK3.get());
                        output.accept(ModBlocks.SPECTROMETER_CORE.get());
                        output.accept(ModBlocks.CALORIMETER_CORE.get());
                        output.accept(ModBlocks.QUANTUM_TRAP_CORE.get());
                        output.accept(ModBlocks.VOID_ANALYSER_CORE.get());
                        output.accept(ModBlocks.CRATE.get());
                        output.accept(ModBlocks.TUTORIAL_GATE.get());
                        ModItems.COMPONENTS.forEach(component -> output.accept(component.get()));
                        output.accept(ModBlocks.FIREBOX.get());
                        output.accept(ModBlocks.ASSEMBLER_CONTROLLER.get());
                        for (String optional : List.of("kinetic_input_port", "gas_input_port", "gas_output_port")) {
                            BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, optional)).ifPresent(output::accept);
                        }
                        output.accept(ModItems.WOOD_TAR_BUCKET.get());
                        ModItems.MATERIALS.forEach(material -> output.accept(material.get()));
                    })
                    .build());

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
    }
}