package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The storage as hoppers, pipes and export buses see it: it takes what the team's goal and the next build phase still
 * miss, up to the asked count, and gives nothing back, so an automated base backs up instead of filling it for nothing.
 * The Elevator's screen is not limited.
 */
public record CapsuleIntake(SpaceElevatorBlockEntity elevator) implements IItemHandler {
    private int missing(Item item) {
        if (elevator.getLevel() == null || elevator.getLevel().getServer() == null) {
            return 0;
        }
        int asked = goal(elevator.getLevel().getServer()).getOrDefault(BuiltInRegistries.ITEM.getKey(item).toString(), 0);
        if (elevator.phase() < ElevatorPhases.LAST) {
            asked += ElevatorPhases.cost(elevator.phase() + 1).stream().filter(cost -> cost.item() == item).mapToInt(ElevatorPhases.Cost::count).sum();
        }
        return Math.max(0, asked - elevator.countItems(item));
    }

    private Map<String, Integer> goal(MinecraftServer server) {
        long progressionId = elevator.getLinkedProgressionId();
        if (TutorialSandbox.isSandboxId(progressionId)) {
            return TutorialSandbox.sessionOf(progressionId).flatMap(TutorialSandbox::openTarget)
                    .map(milestone -> asked(milestone.details(null).requirements())).orElse(Map.of());
        }
        ProgressionSnapshot progression = Progressions.find(server, progressionId).filter(known -> !known.retired() && known.hasOpenTarget()).orElse(null);
        if (progression == null) {
            return Map.of();
        }
        // The launch checks these details. They are only read once someone opens the Elevator; until then the model tells.
        ArfforniaApiDtos.MilestoneDetails details = elevator.getCachedMilestoneDetails();
        if (details != null && (progression.targetKey() != null ? progression.targetKey().equals(details.key()) : progression.currentMilestoneId() == details.id())) {
            return asked(details.requirements());
        }
        ProgressionModel.Rule rule = progression.targetKey() == null ? null : ProgressionModels.current(server).milestones().get(progression.targetKey());
        return rule == null ? Map.of() : rule.deliver();
    }

    private static Map<String, Integer> asked(List<ArfforniaApiDtos.MilestoneRequirement> requirements) {
        return requirements == null ? Map.of()
                : requirements.stream().collect(Collectors.toMap(ArfforniaApiDtos.MilestoneRequirement::itemId, ArfforniaApiDtos.MilestoneRequirement::amount, Integer::sum));
    }

    @Override
    public int getSlots() {
        return elevator.itemHandler.getSlots();
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return elevator.itemHandler.getStackInSlot(slot);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        int offered = stack.isEmpty() ? 0 : Math.min(stack.getCount(), missing(stack.getItem()));
        if (offered == 0) {
            return stack;
        }
        int taken = offered - elevator.itemHandler.insertItem(slot, stack.copyWithCount(offered), simulate).getCount();
        if (taken > 0 && !simulate) {
            elevator.setChanged();
        }
        return taken == 0 ? stack : stack.copyWithCount(stack.getCount() - taken);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return elevator.itemHandler.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return missing(stack.getItem()) > 0;
    }
}
