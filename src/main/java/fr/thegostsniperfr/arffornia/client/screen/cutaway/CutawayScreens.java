package fr.thegostsniperfr.arffornia.client.screen.cutaway;

import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.smelter.SmelterBlockEntity;
import fr.thegostsniperfr.arffornia.client.screen.MachineScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** SPIKE: picks the cutaway screen for a Smelter when {@code -Darffornia.cutaway} is set or the scene harness asks. */
public final class CutawayScreens {
    public static boolean enabled = Boolean.getBoolean("arffornia.cutaway");

    private CutawayScreens() {
    }

    public static AbstractContainerScreen<MachineMenu> create(MachineMenu menu, Inventory inventory, Component title) {
        return wanted(menu) ? new CutawayScreen(menu, inventory, title) : new MachineScreen(menu, inventory, title);
    }

    public static boolean wanted(MachineMenu menu) {
        Minecraft mc = Minecraft.getInstance();
        return enabled && mc.level != null && mc.level.getBlockEntity(menu.pos()) instanceof SmelterBlockEntity;
    }
}
