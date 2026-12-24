package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.multiblock.ChestMemory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Ties the chest menu on screen to the block the player clicked, and keeps what it holds in a {@link ChestMemory}. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class SeenChests {
    /** A menu that opens later than this after the click is not the answer to it. */
    private static final int ANSWER_TICKS = 40;
    private static final int CHECK_TICKS = 20;
    private static final ChestMemory MEMORY = new ChestMemory();

    @Nullable
    private static BlockPos clicked;
    private static long clickedAt;
    @Nullable
    private static AbstractContainerMenu menu;
    /** The chest {@link #menu} shows; null when it shows something else. */
    @Nullable
    private static BlockPos opened;

    private SeenChests() {
    }

    /** How many of {@code item} the player saw in the chests around them. */
    static int count(Item item) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? 0 : MEMORY.count(player.level(), player.position(), item);
    }

    public static void rememberForTests(BlockPos pos, List<ItemStack> contents) {
        MEMORY.remember(Minecraft.getInstance().level, pos, contents);
    }

    public static void forgetForTests() {
        MEMORY.clear();
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ClientLevel level) {
            clicked = event.getPos().immutable();
            clickedAt = level.getGameTime();
        }
    }

    /** A chest minecart or a chest boat opens the same menu as a chest. */
    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel() instanceof ClientLevel) {
            clicked = null;
        }
    }

    /** An item can open a chest menu of its own (a backpack). */
    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel() instanceof ClientLevel) {
            clicked = null;
        }
    }

    /** So can a command, typed in the chat or sent by a button of another screen. */
    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (event.getNewScreen() != null && !(event.getNewScreen() instanceof MenuAccess<?>)) {
            clicked = null;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        long now = player.level().getGameTime();
        if (player.containerMenu != menu) {
            menu = player.containerMenu;
            boolean isChest = menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu;
            opened = isChest && clicked != null && now - clickedAt <= ANSWER_TICKS ? clicked : null;
            clicked = isChest ? null : clicked;
        }
        if (opened != null) {
            // the contents come after the menu, and change while it is open
            MEMORY.remember(player.level(), opened, menu.slots.stream().filter(slot -> !(slot.container instanceof Inventory)).map(Slot::getItem).toList());
        } else if (now % CHECK_TICKS == 0) {
            MEMORY.forgetChanged(player.level(), now);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        MEMORY.clear();
        menu = null;
        opened = null;
        clicked = null;
    }
}
