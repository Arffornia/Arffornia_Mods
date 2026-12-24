package fr.thegostsniperfr.arffornia.block.spaceelevator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * One item the quay waits for: the goal's, or the next build step's.
 *
 * @param given how many are there, never more than asked
 */
public record Want(Item item, int asked, int given, boolean isGoal) {
    public static final Codec<Want> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Want::item),
            Codec.INT.fieldOf("asked").forGetter(Want::asked),
            Codec.INT.fieldOf("given").forGetter(Want::given),
            Codec.BOOL.fieldOf("goal").forGetter(Want::isGoal)
    ).apply(instance, Want::new));

    public int missing() {
        return asked - given;
    }

    public static int missing(List<Want> wants, Item item) {
        return wants.stream().filter(want -> want.item() == item).mapToInt(Want::missing).sum();
    }

    /** Everything asked on the quay that is the goal's, or false without a goal. */
    public static boolean isGoalComplete(List<Want> wants) {
        return wants.stream().anyMatch(Want::isGoal) && wants.stream().allMatch(want -> !want.isGoal() || want.missing() == 0);
    }

    /**
     * What {@code elevator} waits for now. The goal comes first and is sorted by item, so a want keeps its stand whether
     * the goal was read from the model or from the website. An item both ask for counts for the goal first.
     */
    public static List<Want> of(SpaceElevatorBlockEntity elevator) {
        MinecraftServer server = elevator.getLevel() == null ? null : elevator.getLevel().getServer();
        if (server == null) {
            return List.of();
        }
        return of(elevator, goal(elevator, server));
    }

    /** The same from a goal already known, as the open screen has it. */
    public static List<Want> of(SpaceElevatorBlockEntity elevator, Map<String, Integer> goal) {
        List<Want> wants = new ArrayList<>();
        if (elevator.deliveriesOpen()) {
            new TreeMap<>(goal).forEach((id, asked) -> {
                Item item = SpaceElevatorBlockEntity.requiredItem(id);
                if (item != null && asked > 0) {
                    wants.add(new Want(item, asked, Math.min(asked, elevator.countItems(item)), true));
                }
            });
        }
        if (elevator.phase() < ElevatorPhases.LAST) {
            for (ElevatorPhases.Cost cost : ElevatorPhases.cost(elevator.phase() + 1)) {
                int spoken = wants.stream().filter(want -> want.item() == cost.item()).mapToInt(Want::asked).sum();
                wants.add(new Want(cost.item(), cost.count(), Math.clamp(elevator.countItems(cost.item()) - spoken, 0, cost.count()), false));
            }
        }
        return List.copyOf(wants);
    }

    private static Map<String, Integer> goal(SpaceElevatorBlockEntity elevator, MinecraftServer server) {
        long progressionId = elevator.getLinkedProgressionId();
        if (TutorialSandbox.isSandboxId(progressionId)) {
            return TutorialSandbox.sessionOf(progressionId).flatMap(TutorialSandbox::openTarget)
                    .map(milestone -> asked(milestone.details(null).requirements())).orElse(Map.of());
        }
        ProgressionSnapshot progression = Progressions.find(server, progressionId).filter(known -> !known.retired() && known.hasOpenTarget()).orElse(null);
        if (progression == null) {
            return Map.of();
        }
        // The launch checks these details. They are only read once someone uses the Elevator; until then the model tells.
        ArfforniaApiDtos.MilestoneDetails details = elevator.getCachedMilestoneDetails();
        if (details != null && (progression.targetKey() != null ? progression.targetKey().equals(details.key()) : progression.currentMilestoneId() == details.id())) {
            return asked(details.requirements());
        }
        ProgressionModel.Rule rule = progression.targetKey() == null ? null : ProgressionModels.current(server).milestones().get(progression.targetKey());
        return rule == null ? Map.of() : rule.deliver();
    }

    public static Map<String, Integer> asked(@Nullable List<ArfforniaApiDtos.MilestoneRequirement> requirements) {
        Map<String, Integer> asked = new TreeMap<>();
        if (requirements != null) {
            requirements.forEach(requirement -> asked.merge(requirement.itemId(), requirement.amount(), Integer::sum));
        }
        return asked;
    }
}
