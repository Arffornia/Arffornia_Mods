package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.progression.NoyauDeliveries;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * The Noyau port of a finished Space Elevator (spec 025). It takes the items of the open stage's module up to what is
 * still missing, and holds nothing: what entered is delivered. Hoppers and pipes use it as an item handler, players
 * through {@link #feed}. Server side only.
 */
public record NoyauPort(SpaceElevatorBlockEntity elevator) implements IItemHandler {
    /** The open stage's module with everything this team already put in, or empty while it is not known. */
    public Optional<StageModule> module() {
        MinecraftServer server = elevator.getLevel() == null ? null : elevator.getLevel().getServer();
        if (server == null) {
            return Optional.empty();
        }
        long progressionId = elevator.getLinkedProgressionId();
        return Progressions.find(server, progressionId).filter(progression -> !progression.retired()).map(ProgressionSnapshot::module)
                .map(module -> module.plus(item -> elevator.noyau().count(module.stage(), item) + ProgressionEventOutbox.get(server).deliveries(progressionId).stream()
                        .filter(event -> !elevator.noyau().holds(event.id())).map(event -> event.delivery().orElseThrow())
                        .filter(delivery -> delivery.stage() == module.stage() && delivery.item().equals(item))
                        .mapToInt(ProgressionEventOutbox.Delivery::count).sum()));
    }

    private static String idOf(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private int missing(Item item) {
        return elevator.acceptsModules() ? module().flatMap(module -> module.part(idOf(item))).map(StageModule.Part::missing).orElse(0) : 0;
    }

    /** Delivers what the module still misses of {@code stack}, without changing the stack; returns how many. */
    public int deliver(ItemStack stack, @Nullable ServerPlayer player) {
        int taken = stack.isEmpty() ? 0 : Math.min(stack.getCount(), missing(stack.getItem()));
        if (taken > 0) {
            int stage = module().orElseThrow().stage();
            elevator.noyau().add(stage, idOf(stack.getItem()), taken, player == null ? null : player.getUUID());
            elevator.pad().bringModule(stage, idOf(stack.getItem()));
            elevator.setChanged();
            NoyauDeliveries.waiting(elevator);
        }
        return taken;
    }

    /** A player uses the port with {@code held}: it is delivered, or they learn why not. */
    public void feed(ServerPlayer player, ItemStack held) {
        int taken = deliver(held, player);
        if (taken == 0) {
            player.displayClientMessage(refusal(held).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        Component item = held.getHoverName();
        String id = idOf(held.getItem());
        held.shrink(taken);
        NoyauDeliveries.givenByHand(elevator);
        tellDelivered(player, item, id, taken);
    }

    /** Delivers every module item from the Elevator's storage, then from the player's inventory. */
    public void feedAll(ServerPlayer player) {
        boolean any = false;
        for (int slot = 0; slot < elevator.itemHandler.getSlots(); slot++) {
            // Stored items leave with this chunk, not with the player's file, so nobody is named for them.
            int taken = deliver(elevator.itemHandler.getStackInSlot(slot), null);
            elevator.itemHandler.extractItem(slot, taken, false);
            any |= taken > 0;
        }
        boolean isGivenByHand = false;
        for (ItemStack stack : player.getInventory().items) {
            int taken = deliver(stack, player);
            stack.shrink(taken);
            isGivenByHand |= taken > 0;
        }
        if (isGivenByHand) {
            NoyauDeliveries.givenByHand(elevator);
        }
        if (!any && !isGivenByHand) {
            player.displayClientMessage(refusal(ItemStack.EMPTY).withStyle(ChatFormatting.YELLOW), true);
        }
    }

    private void tellDelivered(ServerPlayer player, Component item, String id, int taken) {
        module().flatMap(module -> module.part(id)).ifPresent(part -> player.displayClientMessage(Component.translatable(
                "chat.arffornia.noyau.delivered", taken, item, part.delivered(), part.count()).withStyle(ChatFormatting.GREEN), true));
    }

    /** Why the port takes nothing of {@code held}, or what it waits for when the hand is empty. */
    public MutableComponent refusal(ItemStack held) {
        if (!elevator.acceptsModules()) {
            return Component.translatable("chat.arffornia.noyau.build_first", ElevatorPhases.name(ElevatorPhases.MODULE_PHASE));
        }
        StageModule module = module().orElse(null);
        if (module == null) {
            return Component.translatable("chat.arffornia.noyau.unknown");
        }
        if (module.parts().isEmpty()) {
            return Component.translatable("chat.arffornia.noyau.none", module.stage());
        }
        if (module.isDelivered()) {
            return module.milestonesMissing() > 0
                    ? Component.translatable("chat.arffornia.noyau.milestones_left", module.stage(), module.done(), module.milestonesNeeded())
                    : Component.translatable("chat.arffornia.noyau.complete", module.stage());
        }
        if (!held.isEmpty() && module.part(idOf(held.getItem())).isPresent()) {
            return Component.translatable("chat.arffornia.noyau.enough", held.getHoverName());
        }
        return Component.translatable("chat.arffornia.noyau.needs", module.stage(), missingParts(module));
    }

    /** "20 Relay Core, 3 ...": what {@code module} still waits for; empty once it has everything. */
    public static Component missingParts(StageModule module) {
        return ComponentUtils.formatList(module.parts().stream().filter(part -> part.missing() > 0).toList(),
                part -> Component.translatable("chat.arffornia.noyau.part", part.missing(), nameOf(part)));
    }

    private static Component nameOf(StageModule.Part part) {
        Item item = SpaceElevatorBlockEntity.requiredItem(part.item());
        return item == null ? Component.translationArg(ResourceLocation.parse(part.item())) : item.getDescription();
    }

    @Override
    public int getSlots() {
        return 1;
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        int taken = stack.isEmpty() ? 0 : simulate ? Math.min(stack.getCount(), missing(stack.getItem())) : deliver(stack, null);
        return taken == 0 ? stack : stack.copyWithCount(stack.getCount() - taken);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return Item.ABSOLUTE_MAX_STACK_SIZE;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return missing(stack.getItem()) > 0;
    }
}
