package fr.thegostsniperfr.arffornia.help;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.paths.PlayerPath;
import fr.thegostsniperfr.arffornia.paths.Quests;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoices;
import fr.thegostsniperfr.arffornia.tutorial.TutorialProgress;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialState;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * "What now?": the three most useful things a player can do, from what they carry and what their team works on. The most
 * pressing first; the last resorts are always there, so the answer is never empty. Call on the server thread.
 */
public final class NextSteps {
    public static final int SHOWN = 3;
    private static final int HUNGRY = 8;
    private static final int MISSING_ITEMS_SHOWN = 2;

    private NextSteps() {
    }

    public static List<NextStep> of(ServerPlayer player) {
        List<NextStep> steps = new ArrayList<>();
        tutorialUnderWay(player).ifPresent(steps::add);
        hunger(player).ifPresent(steps::add);
        Optional<NextStep> tour = tour(player);
        boolean declinedTour = TutorialUi.declinedTour(player);
        tour.filter(step -> !declinedTour).ifPresent(steps::add);
        firstLine(player).ifPresent(steps::add);
        List<NextStep> goal = teamGoal(player);
        // First steps already has the player craft and place the Elevator: do not say it twice.
        if (tutorialUnderWay(player).isEmpty() || goal.stream().noneMatch(step -> step.icon().is(ModBlocks.SPACE_ELEVATOR.get().asItem()))) {
            // Its step on the first goal is that same choice.
            steps.addAll(isChoosingInTutorial(player) ? goal.stream().filter(step -> step.show() != Show.GOALS).toList() : goal);
        }
        path(player).ifPresent(steps::add);
        tour.filter(step -> declinedTour).ifPresent(steps::add);
        boolean areGoalsSaid = isChoosingInTutorial(player) || steps.stream().anyMatch(step -> step.show() == Show.GOALS);
        steps.addAll(lastResorts().stream().filter(step -> !areGoalsSaid || step.show() != Show.GOALS).toList());
        return List.copyOf(steps.subList(0, SHOWN));
    }

    /** The one thing to do first back from the tour: a quest of the player's path, or else what the team's goal needs. */
    public static NextStep afterTour(ServerPlayer player) {
        return PathMeeting.known(player).isPresent() ? path(player).orElseGet(() -> teamGoal(player).getFirst()) : teamGoal(player).getFirst();
    }

    /** The title of every goal of the season, by key, in the player's language. */
    public static Map<String, String> goalTitles(ServerPlayer player) {
        ProgressionModel model = ProgressionModels.current(player.server);
        String language = player.clientInformation().language();
        return model.milestones().keySet().stream().sorted().collect(Collectors.toMap(key -> key, key -> model.titleOf(key, language), (a, b) -> a, LinkedHashMap::new));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.arffornia.next." + key, args);
    }

    private static Optional<NextStep> tutorialUnderWay(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).map(TutorialSession::step).map(step -> new NextStep(new ItemStack(Items.TARGET),
                step.objective().render(player.clientInformation().language()), text("tutorial.why"), Show.WORLD, ""));
    }

    private static boolean isChoosingInTutorial(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).filter(session -> session.step().completeWhen().trigger().equals("milestone_targeted")).isPresent();
    }

    private static Optional<NextStep> hunger(ServerPlayer player) {
        boolean hasFood = player.getInventory().contains(stack -> stack.has(DataComponents.FOOD));
        return player.getFoodData().getFoodLevel() > HUNGRY || hasFood ? Optional.empty()
                : Optional.of(new NextStep(new ItemStack(Items.BREAD), text("food"), text("food.why"), Show.RECIPE, "minecraft:bread"));
    }

    private static Optional<NextStep> tour(ServerPlayer player) {
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        TutorialProgress progress = state.progress(TutorialUi.NEW_PLAYER.toString());
        boolean done = progress.status() == TutorialStatus.COMPLETED || progress.status() == TutorialStatus.SKIPPED;
        boolean elsewhere = Tutorials.sessionOf(player.getUUID()).filter(session -> session.def().space().isInstanced()).isPresent();
        return done || elsewhere ? Optional.empty() : Optional.of(new NextStep(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), text("tour"),
                text("tour.why"), Show.TUTORIAL, TutorialUi.NEW_PLAYER.toString()));
    }

    /** Once First power is delivered the next goals ask for parts of two linked machines, which nothing else teaches. */
    private static Optional<NextStep> firstLine(ServerPlayer player) {
        boolean lineRuns = player.getInventory().contains(new ItemStack(ModItems.TARRED_PLANK.get()));
        return lineRuns || TutorialUi.dueLesson(player).isEmpty() ? Optional.empty()
                : Optional.of(new NextStep(new ItemStack(ModItems.TARRED_PLANK.get()), text("first_line"), text("first_line.why"), Show.TUTORIAL,
                TutorialUi.FIRST_LINE.toString()));
    }

    /** The way to the team's next delivery: an Elevator, a goal, its missing items, then the launch. */
    private static List<NextStep> teamGoal(ServerPlayer player) {
        long progressionId = Progressions.activeProgressionOf(player);
        ItemStack elevator = new ItemStack(ModBlocks.SPACE_ELEVATOR.get());
        Optional<GlobalPos> placed = PlacedElevators.get(player.server).first(progressionId);
        if (placed.isEmpty()) {
            return List.of(player.getInventory().contains(elevator)
                    ? new NextStep(elevator, text("place_elevator"), text("place_elevator.why"), Show.GUIDE, "getting-started/rules.md")
                    : new NextStep(elevator, text("craft_elevator"), text("craft_elevator.why"), Show.RECIPE, "arffornia:space_elevator"));
        }
        ProgressionModel model = ProgressionModels.current(player.server);
        Optional<ProgressionSnapshot> progression = Progressions.find(player.server, progressionId);
        String target = progression.filter(ProgressionSnapshot::hasOpenTarget).map(ProgressionSnapshot::targetKey).orElse(null);
        ProgressionModel.Rule rule = target == null ? null : model.milestones().get(target);
        if (rule == null) {
            return List.of(new NextStep(new ItemStack(Items.TARGET), text("choose_goal"), text("choose_goal.why"), Show.GOALS, ""));
        }
        String title = model.titleOf(target, player.clientInformation().language());
        List<NextStep> missing = missing(player, placed.get(), rule.deliver(), target, title);
        return !missing.isEmpty() ? missing : List.of(launch(player, placed.get(), target, title));
    }

    private static List<NextStep> missing(ServerPlayer player, GlobalPos elevator, Map<String, Integer> deliver, String target, String goal) {
        ServerLevel level = player.server.getLevel(elevator.dimension());
        if (level == null || !level.isLoaded(elevator.pos())) {
            return List.of(atElevator(player, elevator, text("check_elevator"), text("check_elevator.why", goal), target));
        }
        SpaceElevatorBlockEntity stock = level.getBlockEntity(elevator.pos()) instanceof SpaceElevatorBlockEntity loaded ? loaded : null;
        return deliver.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()))
                .flatMap(entry -> missing(player, stock, level, entry.getKey(), entry.getValue(), goal).stream())
                .limit(MISSING_ITEMS_SHOWN).toList();
    }

    private static Optional<NextStep> missing(ServerPlayer player, @Nullable SpaceElevatorBlockEntity stock, ServerLevel level, String key, int asked, String goal) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        int have = player.getInventory().countItem(item) + (stock == null ? 0 : stock.countItems(item));
        if (item == Items.AIR || have >= asked) {
            return Optional.empty();
        }
        ItemStack icon = new ItemStack(item);
        return Optional.of(new NextStep(icon, text("get_item", asked - have, icon.getHoverName()), why(level, item, goal, have, asked), Show.RECIPE, key));
    }

    private static Component why(ServerLevel level, Item item, String goal, int have, int asked) {
        int others = RecipeChoices.of(item, level.getRecipeManager(), level.registryAccess()).size();
        return others == 0 ? text("get_item.why", goal, have, asked) : text("get_item.why_ways", goal, have, asked, others + 1);
    }

    private static NextStep launch(ServerPlayer player, GlobalPos elevator, String target, String title) {
        return atElevator(player, elevator, text("launch", title), text("launch.why"), target);
    }

    private static NextStep atElevator(ServerPlayer player, GlobalPos elevator, Component title, Component why, String target) {
        BlockPos pos = elevator.pos();
        boolean here = player.level().dimension().equals(elevator.dimension());
        return new NextStep(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), title, why, here ? Show.PLACE : Show.GOALS,
                here ? pos.getX() + "," + pos.getY() + "," + pos.getZ() : target);
    }

    private static Optional<NextStep> path(ServerPlayer player) {
        Optional<PlayerPath> known = PathMeeting.known(player);
        if (known.isEmpty()) {
            return Optional.of(new NextStep(new ItemStack(Items.COMPASS), text("meet_paths"), text("meet_paths.why"), Show.PATHS, ""));
        }
        return Quests.next(player).stream().filter(quest -> Quests.missing(player, quest).isEmpty()).findFirst().map(quest -> new NextStep(Quests.icon(player.server, quest),
                WebsiteText.of(quest.nameIn(player.clientInformation().language())),
                text("quest.why", known.get().title(), Quests.progress(player, quest), quest.target()), Show.PATHS, quest.id()));
    }

    private static List<NextStep> lastResorts() {
        return List.of(
                new NextStep(new ItemStack(Items.FILLED_MAP), text("see_goals"), text("see_goals.why"), Show.GOALS, ""),
                new NextStep(new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()), text("machines"), text("machines.why"), Show.GUIDE, "multiblocks/index.md"),
                new NextStep(new ItemStack(Items.BRICKS), text("build"), text("build.why"), Show.GUIDE, "getting-started/building.md"));
    }
}
