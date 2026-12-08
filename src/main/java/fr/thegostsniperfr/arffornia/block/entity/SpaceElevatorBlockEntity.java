package fr.thegostsniperfr.arffornia.block.entity;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.MilestoneAnnouncement;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.server.MinecraftServer;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class SpaceElevatorBlockEntity extends BlockEntity implements MenuProvider {
    public final ItemStackHandler itemHandler = new ItemStackHandler(70);
    private final IItemHandler automationHandler;
    @Nullable
    public ArfforniaApiDtos.MilestoneDetails cachedMilestoneDetails;
    private long linkedProgressionId = ModAttachments.NO_PROGRESSION;
    private static final long PLACE_CLICK_ECHO_TICKS = 10;
    @Nullable
    private UUID placedBy;
    private long placedAt = Long.MIN_VALUE;

    public SpaceElevatorBlockEntity(BlockPos pPos, BlockState pBlockState) {
        super(ModBlockEntities.SPACE_ELEVATOR_BE.get(), pPos, pBlockState);

        this.automationHandler = new IItemHandler() {
            @Override
            public int getSlots() {
                return itemHandler.getSlots();
            }

            @NotNull
            @Override
            public ItemStack getStackInSlot(int slot) {
                return itemHandler.getStackInSlot(slot);
            }

            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return itemHandler.insertItem(slot, stack, simulate);
            }

            @NotNull
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return itemHandler.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return itemHandler.isItemValid(slot, stack);
            }
        };
    }

    public IItemHandler getAutomationItemHandler() {
        return this.automationHandler;
    }

    public int countItems(Item item) {
        int count = 0;

        for (int i = 0; i < itemHandler.getSlots(); i++) {
            if (itemHandler.getStackInSlot(i).is(item)) {
                count += itemHandler.getStackInSlot(i).getCount();
            }
        }

        return count;
    }

    public boolean areRequirementsMet(@Nullable ArfforniaApiDtos.MilestoneDetails details) {
        if (details == null || details.requirements() == null || details.requirements().isEmpty()) {
            return false;
        }

        for (ArfforniaApiDtos.MilestoneRequirement requirement : details.requirements()) {
            Item requiredItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(requirement.itemId()));
            if (countItems(requiredItem) < requirement.amount()) {
                return false;
            }
        }

        return true;
    }

    public void consumeRequirements() {
        if (cachedMilestoneDetails == null) return;

        for (ArfforniaApiDtos.MilestoneRequirement requirement : cachedMilestoneDetails.requirements()) {
            Item requiredItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(requirement.itemId()));
            int amountToConsume = requirement.amount();

            for (int i = 0; i < itemHandler.getSlots(); i++) {
                if (amountToConsume <= 0) break;
                if (itemHandler.getStackInSlot(i).is(requiredItem)) {
                    amountToConsume -= itemHandler.extractItem(i, amountToConsume, false).getCount();
                }
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.arffornia.space_elevator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int pContainerId, Inventory pPlayerInventory, Player pPlayer) {
        return new SpaceElevatorMenu(pContainerId, pPlayerInventory, this);
    }

    /** @return what the launch did, or null when nothing was attempted (requirements not met, no milestone, not serving) */
    @Nullable
    public MilestoneResult launch(ServerPlayer player) {
        if (level == null || level.isClientSide() || !areRequirementsMet(this.cachedMilestoneDetails))
            return null;

        final ArfforniaApiDtos.MilestoneDetails details = this.cachedMilestoneDetails;
        if (details == null) {
            Arffornia.LOGGER.error("Launch triggered at {} but milestone details were not cached.", getBlockPos());
            return null;
        }

        final long progressionId = this.linkedProgressionId;
        final String milestoneKey = details.key();
        MinecraftServer server = player.server;
        if (milestoneKey == null || !MachineProgressions.checkServing(player, progressionId)) {
            return null;
        }
        if (TutorialSandbox.isSandboxId(progressionId)) {
            return launchInSandbox(player, milestoneKey);
        }
        boolean doneByRowId = Progressions.find(server, progressionId).map(snapshot -> snapshot.isCompleted(details.id())).orElse(false);
        MilestoneResult result = doneByRowId
                ? MilestoneResult.ALREADY_DONE
                : ProgressionEventSender.refusal(server, progressionId, milestoneKey).orElse(MilestoneResult.COMPLETED);
        if (result.isCompleted()) {
            consumeRequirements();
            result = ProgressionEventSender.milestoneCompleted(server, progressionId, milestoneKey, player.getUUID());
        }
        if (!result.isCompleted()) {
            ProgressionModel model = ProgressionModels.current(server);
            String language = player.clientInformation().language();
            player.sendSystemMessage(result.message(details.name(), key -> model.titleOf(key, language)));
            return result;
        }
        Progressions.recordCompleted(server, progressionId, details.id());
        setChanged();

        MilestoneAnnouncement.broadcast(server, player.getDisplayName(), milestoneKey, details.name());

        int stageNumber = details.stageNumber() != null ? details.stageNumber() : 1;
        for (int i = 0; i < stageNumber; i++) {
            spawnFirework();
        }
        return result;
    }

    private MilestoneResult launchInSandbox(ServerPlayer player, String milestoneKey) {
        consumeRequirements();
        MilestoneResult result = TutorialSandbox.deliver(player, milestoneKey);
        cachedMilestoneDetails = null;
        setChanged();
        for (int i = 0; i < 3; i++) {
            spawnFirework();
        }
        return result;
    }

    private void spawnFirework() {
        if (this.level == null || this.level.isClientSide()) return;

        ItemStack fireworkStack = new ItemStack(Items.FIREWORK_ROCKET);
        RandomSource random = this.level.random;

        FireworkExplosion.Shape shape = FireworkExplosion.Shape.values()[random.nextInt(FireworkExplosion.Shape.values().length)];
        IntArrayList colors = new IntArrayList();
        for (int i = 0; i < 1 + random.nextInt(4); i++) {
            colors.add(DyeColor.byId(random.nextInt(16)).getFireworkColor());
        }

        IntArrayList fadeColors = new IntArrayList();
        if (random.nextBoolean()) {
            for (int i = 0; i < 1 + random.nextInt(3); i++) {
                fadeColors.add(DyeColor.byId(random.nextInt(16)).getFireworkColor());
            }
        }

        FireworkExplosion explosion = new FireworkExplosion(shape, colors, fadeColors, true, true);

        Fireworks fireworks = new Fireworks((byte) (1 + random.nextInt(3)), List.of(explosion));

        fireworkStack.set(DataComponents.FIREWORKS, fireworks);

        FireworkRocketEntity fireworkEntity = new FireworkRocketEntity(this.level,
                this.worldPosition.getX() + 0.5,
                this.worldPosition.getY() + 2.5,
                this.worldPosition.getZ() + 0.5,
                fireworkStack);

        this.level.addFreshEntity(fireworkEntity);
    }


    @Override
    protected void saveAdditional(CompoundTag pTag, HolderLookup.Provider pRegistries) {
        super.saveAdditional(pTag, pRegistries);

        pTag.put("inventory", itemHandler.serializeNBT(pRegistries));
        pTag.putLong("linkedProgressionId", linkedProgressionId);
    }

    @Override
    protected void loadAdditional(CompoundTag pTag, HolderLookup.Provider pRegistries) {
        super.loadAdditional(pTag, pRegistries);

        if (pTag.contains("inventory")) {
            // Create a temporary handler to load the potentially outdated saved data.
            ItemStackHandler savedHandler = new ItemStackHandler();
            savedHandler.deserializeNBT(pRegistries, pTag.getCompound("inventory"));

            // Copy items from the loaded data into our correctly-sized handler.
            // This prevents an out-of-bounds error if the saved inventory was smaller.
            int limit = Math.min(savedHandler.getSlots(), this.itemHandler.getSlots());
            for (int i = 0; i < limit; i++) {
                this.itemHandler.setStackInSlot(i, savedHandler.getStackInSlot(i));
            }
        }

        if (pTag.contains("linkedProgressionId")) {
            this.linkedProgressionId = pTag.getLong("linkedProgressionId");
        }

    }

    public void markPlaced(UUID placer, long gameTime) {
        this.placedBy = placer;
        this.placedAt = gameTime;
    }

    /**
     * The click that placed the block can repeat onto it once the hand is empty (a held or lagging right click), which
     * opened the Elevator over whatever the tutorial asked next.
     */
    public boolean isPlacementClickEcho(UUID user, long gameTime) {
        return user.equals(placedBy) && gameTime - placedAt < PLACE_CLICK_ECHO_TICKS;
    }

    public void linkToProgression(long progressionId) {
        this.linkedProgressionId = progressionId;
        setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            Progressions.ensureKnown(serverLevel.getServer(), linkedProgressionId);
        }
    }

    public long getLinkedProgressionId() {
        return this.linkedProgressionId;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider pRegistries) {
        return saveWithoutMetadata(pRegistries);
    }

    @Nullable
    public ArfforniaApiDtos.MilestoneDetails getCachedMilestoneDetails() {
        return cachedMilestoneDetails;
    }

    public void setCachedMilestoneDetails(@Nullable ArfforniaApiDtos.MilestoneDetails d) {
        this.cachedMilestoneDetails = d;
    }
}