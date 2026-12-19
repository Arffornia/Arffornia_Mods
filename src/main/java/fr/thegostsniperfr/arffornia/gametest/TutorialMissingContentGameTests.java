package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDef;
import fr.thegostsniperfr.arffornia.tutorial.TutorialHooks;
import fr.thegostsniperfr.arffornia.tutorial.TutorialRegistry;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSession;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * A tutorial whose sandbox milestone or items did not load (the mod alone, without Create) is refused at load: it is
 * counted as refused, not offered in the menu and cannot start, so no player is left in a plot with a goal that does
 * not exist.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TutorialMissingContentGameTests {
    private static final ResourceLocation ID = ResourceLocation.parse("arffornia_test:missing_content");

    private TutorialMissingContentGameTests() {
    }

    private static String plotTutorial(String steps) {
        return """
                {"format": "arffornia.tutorial/1", "id": "arffornia_test:missing_content", "version": 1, "title": {"en": "Plot"}, "minutes": 1,
                 "space": {"type": "instanced", "template": "arffornia:platform", "party_max": 4},
                 "rewards": [], "steps": STEPS}
                """.replace("STEPS", steps);
    }

    /**
     * Loads {@code json} as if it were the only tutorial file, runs {@code check} and puts the registry back. All of it
     * runs in one server tick, so the tests that run beside this one never see the swapped registry.
     */
    private static <T> T withOnlyFile(String json, Supplier<T> check) {
        List<TutorialDef> before = new ArrayList<>(TutorialRegistry.all());
        try {
            Map<ResourceLocation, Either<JsonElement, String>> files = Map.of(ID, Either.left(JsonParser.parseString(json)));
            TutorialRegistry.apply(files);
            return check.get();
        } finally {
            TutorialRegistry.remove(Set.copyOf(TutorialRegistry.all().stream().map(TutorialDef::id).toList()));
            before.forEach(TutorialRegistry::put);
            Tutorials.onReload();
        }
    }

    private record Seen(boolean refused, boolean loaded, boolean offered, Tutorials.Outcome begin) {
    }

    private static Seen load(GameTestHelper helper, String json) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "stranded");
        return withOnlyFile(json, () -> new Seen(
                TutorialRegistry.lastErrors().stream().anyMatch(e -> e.path().equals(TutorialRegistry.path(ID))),
                TutorialRegistry.get(ID).isPresent(),
                TutorialUi.menuPacket(player, "tutorials").tutorials().stream().anyMatch(r -> r.id().equals(ID.toString())),
                // Begun only when refused: a loaded plot tutorial would start a real plot session for the fake player.
                TutorialRegistry.get(ID).isPresent() ? null : Tutorials.begin(player, ID, "command").outcome()));
    }

    private static void assertUnavailable(GameTestHelper helper, Seen seen) {
        helper.assertTrue(seen.refused(), "counted as refused");
        helper.assertFalse(seen.loaded(), "not in the registry");
        helper.assertFalse(seen.offered(), "not offered in the menu");
        helper.assertTrue(seen.begin() == Tutorials.Outcome.UNKNOWN, "cannot start, got " + seen.begin());
    }

    @GameTest(template = "platform")
    public static void aPlotTutorialWhoseSandboxMilestoneDidNotLoadIsRefused(GameTestHelper helper) {
        String json = plotTutorial("""
                [{"id": "pick_goal", "objective": {"en": "Target"},
                  "complete_when": {"trigger": "milestone_targeted", "milestone": "tutorial/never_loaded"},
                  "solution": [{"type": "target_milestone", "milestone": "tutorial/never_loaded"}]}]
                """);

        Seen seen = load(helper, json);

        assertUnavailable(helper, seen);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aTutorialNeedingAnItemOfAModThatIsNotLoadedIsRefused(GameTestHelper helper) {
        String json = plotTutorial("""
                [{"id": "craft", "objective": {"en": "Craft"},
                  "complete_when": {"trigger": "item_crafted", "item": "absentmod:hand_crank"},
                  "solution": [{"type": "craft_item", "item": "absentmod:hand_crank"}]}]
                """);

        Seen seen = load(helper, json);

        assertUnavailable(helper, seen);
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void aTutorialWhoseContentAllLoadedIsOffered(GameTestHelper helper) {
        String json = plotTutorial("""
                [{"id": "pick_goal", "objective": {"en": "Target"},
                  "complete_when": {"trigger": "milestone_targeted", "milestone": "tutorial/first_power"},
                  "solution": [{"type": "target_milestone", "milestone": "tutorial/first_power"}]},
                 {"id": "place", "objective": {"en": "Place"}, "complete_when": {"trigger": "place_block", "block": "#minecraft:logs"},
                  "solution": [{"type": "place_block", "pos": [0, 1, 0], "block": "minecraft:oak_log"}]}]
                """);
        FakePlayer player = TutorialEngineGameTests.player(helper, "offered");

        boolean[] seen = withOnlyFile(json, () -> new boolean[]{
                TutorialRegistry.get(ID).isPresent(),
                TutorialUi.menuPacket(player, "tutorials").tutorials().stream().anyMatch(r -> r.id().equals(ID.toString()))});

        helper.assertTrue(seen[0] && seen[1], "loaded and offered");
        helper.succeed();
    }

    @GameTest(template = "platform")
    public static void choosingTheTourWhenItIsUnavailableStartsFirstSteps(GameTestHelper helper) {
        FakePlayer player = TutorialEngineGameTests.player(helper, "no_tour");
        TutorialUi.onLogin(player, Optional.empty());
        Optional<TutorialDef> tour = TutorialRegistry.get(TutorialUi.NEW_PLAYER);
        Optional<ResourceLocation> started;
        try {
            TutorialRegistry.remove(Set.of(TutorialUi.NEW_PLAYER));

            TutorialUi.request(player, Request.WELCOME, "tour");

            started = Tutorials.sessionOf(player.getUUID()).map(TutorialSession::def).map(TutorialDef::id);
        } finally {
            Tutorials.leave(player, TutorialHooks.LeaveReason.LEAVE);
            tour.ifPresent(TutorialRegistry::put);
        }

        helper.assertTrue(started.equals(Optional.of(TutorialUi.FIRST_STEPS)), "first_steps started, got " + started);
        helper.succeed();
    }
}
