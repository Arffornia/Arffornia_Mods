package fr.thegostsniperfr.arffornia.screen;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModMenuTypes {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Arffornia.MODID);

    public static void register(IEventBus eventBus) {
        MENUS.register(eventBus);
    }

    public static final DeferredHolder<MenuType<?>, MenuType<SpaceElevatorMenu>> SPACE_ELEVATOR_MENU =
            MENUS.register("space_elevator_menu",
                    () -> IMenuTypeExtension.create(SpaceElevatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CrafterMenu>> CRAFTER_MENU =
            MENUS.register("crafter_menu",
                    () -> IMenuTypeExtension.create(CrafterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> MACHINE_MENU =
            MENUS.register("machine_menu",
                    () -> IMenuTypeExtension.create(MachineMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<SettlingTankMenu>> SETTLING_TANK_MENU =
            MENUS.register("settling_tank_menu",
                    () -> IMenuTypeExtension.create(SettlingTankMenu::new));


}