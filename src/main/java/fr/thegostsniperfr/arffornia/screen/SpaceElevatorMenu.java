package fr.thegostsniperfr.arffornia.screen;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.network.ClientboundElevatorModulePacket;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.StageModule;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The launch post's screen. What was delivered stays on the quay: its slots only keep the client's counts right, and
 * neither show nor answer a click. A click on a wanted stack of the player's inventory delivers it, up to what is asked.
 */
public class SpaceElevatorMenu extends AbstractContainerMenu {
    /** {@link #clickMenuButton} ids. */
    public static final int DEPOSIT_ALL = 0, TAKE_BACK = 1;
    private static final long BUTTON_COOLDOWN_MS = 150;
    private static final int STORAGE_SLOTS = 70;
    /** The screen is two panels on the 320x240 GUI canvas: what the goal unlocks, then from here the goal and the player. */
    public static final int SIDE_X = 144;
    public static final int PLAYER_INVENTORY_Y = 124;
    public final SpaceElevatorBlockEntity blockEntity;
    private ElevatorGoal goal;
    @Nullable
    private ArfforniaApiDtos.MilestoneDetails details;
    @Nullable
    private StageModule module;
    @Nullable
    private String goalBeforeModule;
    private final Player viewer;

    public SpaceElevatorMenu(int pContainerId, Inventory inv, FriendlyByteBuf extraData) {
        this(pContainerId, inv, inv.player.level().getBlockEntity(extraData.readBlockPos()), ElevatorGoal.STREAM_CODEC.decode(extraData));
    }

    public SpaceElevatorMenu(int pContainerId, Inventory inv, BlockEntity entity) {
        this(pContainerId, inv, entity, ElevatorGoal.target(entity instanceof SpaceElevatorBlockEntity be ? be.getCachedMilestoneDetails() : null));
    }

    private SpaceElevatorMenu(int pContainerId, Inventory inv, BlockEntity entity, ElevatorGoal goal) {
        super(ModMenuTypes.SPACE_ELEVATOR_MENU.get(), pContainerId);
        if (!(entity instanceof SpaceElevatorBlockEntity be)) {
            throw new IllegalStateException("Incorrect BlockEntity type provided to SpaceElevatorMenu!");
        }
        this.blockEntity = be;
        this.viewer = inv.player;
        for (int slot = 0; slot < STORAGE_SLOTS; slot++) {
            addSlot(new StoredSlot(be, slot));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inv, column + row * 9 + 9, SIDE_X + 8 + column * 18, PLAYER_INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inv, column, SIDE_X + 8 + column * 18, PLAYER_INVENTORY_Y + 58));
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

    /** What the Launch button says now. */
    public LaunchState launchState() {
        return blockEntity.launchState(details);
    }

    public void showGoal(ElevatorGoal shown) {
        this.goal = shown;
        this.details = shown.details();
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

    /** The title of the goal to finish before the module's parts can be made, or null when nothing stands in the way. */
    @Nullable
    public String goalBeforeModule() {
        return goalBeforeModule;
    }

    public void showModule(@Nullable StageModule shown, @Nullable String goalBefore) {
        this.module = shown;
        this.goalBeforeModule = goalBefore;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        StageModule current = blockEntity.acceptsModules() ? blockEntity.noyauHandler().module().orElse(null) : null;
        if (!(viewer instanceof ServerPlayer player)) {
            return;
        }
        String goalBefore = current == null ? null : titleOfGoalBefore(current, player);
        if (!Objects.equals(current, module) || !Objects.equals(goalBefore, goalBeforeModule)) {
            showModule(current, goalBefore);
            PacketDistributor.sendToPlayer(player, new ClientboundElevatorModulePacket(containerId, Optional.ofNullable(current), Optional.ofNullable(goalBefore)));
        }
    }

    @Nullable
    private String titleOfGoalBefore(StageModule current, ServerPlayer player) {
        ProgressionModel model = ProgressionModels.current(player.server);
        return Progressions.find(player.server, blockEntity.getLinkedProgressionId()).flatMap(team -> current.goalBefore(model, team))
                .map(goal -> model.titleOf(goal, player.clientInformation().language())).orElse(null);
    }

    /** A left click on a stack the quay waits for delivers it. The server alone decides, so nothing is moved ahead of it. */
    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        boolean isPlain = type == ClickType.PICKUP && button == 0 && getCarried().isEmpty() && slotId >= STORAGE_SLOTS && slotId < slots.size();
        if (isPlain && isWanted(slots.get(slotId).getItem())) {
            deliver(player, slots.get(slotId));
        } else {
            super.clicked(slotId, button, type, player);
        }
    }

    private void deliver(Player player, Slot slot) {
        if (!(player instanceof ServerPlayer server) || !mayUse(server)) {
            return;
        }
        ItemStack stack = slot.getItem();
        int taken = blockEntity.intake().deliver(stack);
        if (taken > 0) {
            stack.shrink(taken);
            slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
            landed(server);
        }
    }

    private boolean mayUse(ServerPlayer player) {
        return ServerPayloadChecks.isInteractingWith(player, this, blockEntity, blockEntity.getBlockPos())
                && MachineProgressions.checkUse(player, blockEntity.getLinkedProgressionId());
    }

    private void landed(ServerPlayer player) {
        player.level().playSound(null, blockEntity.getBlockPos(), ModSounds.get(ArfSound.DELIVERY_CLUNK), SoundSource.BLOCKS, 1, 1);
    }

    /** What the quay waits for: the server's own list, or on the client the same worked out from what this screen was told. */
    public List<Want> wants() {
        return viewer instanceof ServerPlayer ? blockEntity.wants() : Want.of(blockEntity, details == null ? Map.of() : Want.asked(details.requirements()));
    }

    /** Whether the quay would take some of {@code stack} now. */
    public boolean isWanted(ItemStack stack) {
        return !stack.isEmpty() && Want.missing(wants(), stack.getItem()) > 0;
    }

    /** Whether the quay holds something nobody asks for, left by a goal the team dropped. */
    public boolean hasSurplus() {
        return blockEntity.hasSurplus(wants());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer server) || !mayUse(server) || !ServerPayloadChecks.allowRequest(server, "elevator_button", BUTTON_COOLDOWN_MS)) {
            return false;
        }
        int moved = switch (id) {
            case DEPOSIT_ALL -> blockEntity.intake().deliverAll(player);
            case TAKE_BACK -> blockEntity.giveSurplusBack(player);
            default -> 0;
        };
        if (moved > 0) {
            landed(server);
        }
        return moved > 0;
    }

    /** Shift-click means the same as a click on a wanted stack; anything else stays where it is. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= STORAGE_SLOTS) {
            deliver(player, slots.get(index));
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player pPlayer) {
        return stillValid(ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()), pPlayer, ModBlocks.SPACE_ELEVATOR.get())
                && (!(pPlayer instanceof ServerPlayer serverPlayer) || MachineProgressions.isOwner(serverPlayer, blockEntity.getLinkedProgressionId()));
    }

    private static final class StoredSlot extends SlotItemHandler {
        private final SpaceElevatorBlockEntity elevator;

        StoredSlot(SpaceElevatorBlockEntity elevator, int slot) {
            super(elevator.itemHandler, slot, 0, 0);
            this.elevator = elevator;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            elevator.setChanged();
        }

        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
