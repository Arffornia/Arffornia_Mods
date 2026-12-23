package fr.thegostsniperfr.arffornia.screen;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;
import fr.thegostsniperfr.arffornia.network.ClientboundElevatorModulePacket;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.Objects;
import java.util.Optional;

public class SpaceElevatorMenu extends AbstractContainerMenu {
    private static final int INVENTORY_SLOTS = 70;
    /**
     * The screen is two panels that fit the 320x240 GUI canvas: the storage (7 x 10) and, from {@code SIDE_X}, a tab
     * row (the goal, or the build), the selected tab and the player.
     */
    public static final int STORAGE_COLUMNS = 7;
    public static final int SIDE_X = 144;
    public static final int DETAILS_Y = 50;
    public static final int UNLOCKS_X = SIDE_X + 98;
    public static final int PLAYER_INVENTORY_Y = 124;
    private static final int REQUIREMENT_SLOTS = 3;
    private static final int UNLOCK_SLOTS = 8;
    public final SpaceElevatorBlockEntity blockEntity;
    private ElevatorGoal goal;
    @Nullable
    private ArfforniaApiDtos.MilestoneDetails details;
    @Nullable
    private StageModule module;
    private final Player viewer;
    private final Container requirementSlots;
    private final Container unlockSlots;
    /** Client side: whether the goal tab shows, so its display slots are drawn and hovered. */
    public boolean showingGoal = true;

    public SpaceElevatorMenu(int pContainerId, Inventory inv, FriendlyByteBuf extraData) {
        this(pContainerId, inv, inv.player.level().getBlockEntity(extraData.readBlockPos()), ElevatorGoal.STREAM_CODEC.decode(extraData));
    }

    public SpaceElevatorMenu(int pContainerId, Inventory inv, BlockEntity entity) {
        this(pContainerId, inv, entity, ElevatorGoal.target(entity instanceof SpaceElevatorBlockEntity be ? be.getCachedMilestoneDetails() : null));
    }

    private SpaceElevatorMenu(int pContainerId, Inventory inv, BlockEntity entity, ElevatorGoal goal) {
        super(ModMenuTypes.SPACE_ELEVATOR_MENU.get(), pContainerId);

        if (entity instanceof SpaceElevatorBlockEntity be) {
            this.blockEntity = be;
        } else {
            throw new IllegalStateException("Incorrect BlockEntity type provided to SpaceElevatorMenu!");
        }

        this.viewer = inv.player;
        this.requirementSlots = new SimpleContainer(REQUIREMENT_SLOTS);
        this.unlockSlots = new SimpleContainer(UNLOCK_SLOTS);

        for (int k = 0; k < INVENTORY_SLOTS; ++k) {
            this.addSlot(new SlotItemHandler(this.blockEntity.itemHandler, k, 8 + (k % STORAGE_COLUMNS) * 18, 20 + (k / STORAGE_COLUMNS) * 18) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    blockEntity.setChanged();
                }
            });
        }

        for (int i = 0; i < 3; ++i) {
            for (int j = 0; j < 9; ++j) {
                this.addSlot(new Slot(inv, j + i * 9 + 9, SIDE_X + 8 + j * 18, PLAYER_INVENTORY_Y + i * 18));
            }
        }
        for (int i = 0; i < 9; ++i) {
            this.addSlot(new Slot(inv, i, SIDE_X + 8 + i * 18, PLAYER_INVENTORY_Y + 58));
        }

        for (int i = 0; i < REQUIREMENT_SLOTS; i++) {
            this.addSlot(new GoalSlot(this.requirementSlots, i, SIDE_X + 8, DETAILS_Y + i * 18));
        }
        for (int i = 0; i < UNLOCK_SLOTS; i++) {
            this.addSlot(new GoalSlot(this.unlockSlots, i, UNLOCKS_X + (i % 4) * 18, DETAILS_Y + (i / 4) * 18));
        }

        showGoal(goal);
    }

    public static void writeOpenData(FriendlyByteBuf buf, BlockPos pos, ElevatorGoal goal) {
        buf.writeBlockPos(pos);
        ElevatorGoal.STREAM_CODEC.encode(buf, goal);
    }

    public ElevatorGoal goal() {
        return goal;
    }

    /** The targeted milestone, or null while the team has none to deliver. */
    @Nullable
    public ArfforniaApiDtos.MilestoneDetails details() {
        return details;
    }

    /** The open stage's Noyau module, or null while the Elevator cannot take it or it is not known. */
    @Nullable
    public StageModule module() {
        return module;
    }

    /** The module as the player can complete it now: what waits in the Elevator's storage counts beside what was delivered. */
    @Nullable
    public StageModule moduleWithStorage() {
        return module == null ? null : module.plus(id -> {
            Item item = SpaceElevatorBlockEntity.requiredItem(id);
            return item == null ? 0 : blockEntity.countItems(item);
        });
    }

    public void showModule(@Nullable StageModule shown) {
        this.module = shown;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        StageModule current = blockEntity.acceptsModules() ? blockEntity.noyauHandler().module().orElse(null) : null;
        if (viewer instanceof ServerPlayer player && !Objects.equals(current, module)) {
            module = current;
            PacketDistributor.sendToPlayer(player, new ClientboundElevatorModulePacket(containerId, Optional.ofNullable(current)));
        }
    }

    public void showGoal(ElevatorGoal shown) {
        this.goal = shown;
        this.details = shown.details();
        requirementSlots.clearContent();
        unlockSlots.clearContent();
        if (details == null) return;

        // Populate requirements
        for (int i = 0; i < REQUIREMENT_SLOTS; i++) {
            if (i < details.requirements().size()) {
                ArfforniaApiDtos.MilestoneRequirement req = details.requirements().get(i);
                Item item = SpaceElevatorBlockEntity.requiredItem(req.itemId());
                this.requirementSlots.setItem(i, item == null ? ItemStack.EMPTY : new ItemStack(item, 1));
            } else {
                this.requirementSlots.setItem(i, ItemStack.EMPTY);
            }
        }

        // Populate unlocks
        for (int i = 0; i < UNLOCK_SLOTS; i++) {
            if (i < details.unlocks().size()) {
                ArfforniaApiDtos.MilestoneUnlock unlock = details.unlocks().get(i);
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(unlock.itemId()));
                ItemStack stack = new ItemStack(item);
                this.unlockSlots.setItem(i, stack);
            } else {
                this.unlockSlots.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player pPlayer, int pIndex) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(pIndex);

        if (slot.hasItem()) {
            ItemStack sourceStack = slot.getItem();
            itemstack = sourceStack.copy();

            int readOnlySlotsStart = INVENTORY_SLOTS + 36;
            if (pIndex >= readOnlySlotsStart) {
                return ItemStack.EMPTY;
            }

            if (pIndex < INVENTORY_SLOTS) { // from block inventory to player inventory
                if (!this.moveItemStackTo(sourceStack, INVENTORY_SLOTS, readOnlySlotsStart, true)) {
                    return ItemStack.EMPTY;
                }
            } else { // from player inventory to block inventory
                if (!this.moveItemStackTo(sourceStack, 0, INVENTORY_SLOTS, false)) {
                    return ItemStack.EMPTY;
                }
            }

            if (sourceStack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }

        return itemstack;
    }

    @Override
    public boolean stillValid(Player pPlayer) {
        return stillValid(ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()), pPlayer, ModBlocks.SPACE_ELEVATOR.get())
                && (!(pPlayer instanceof ServerPlayer serverPlayer) || MachineProgressions.isOwner(serverPlayer, blockEntity.getLinkedProgressionId()));
    }

    private final class GoalSlot extends DisplaySlot {
        GoalSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean isActive() {
            return showingGoal && details != null;
        }
    }
}
