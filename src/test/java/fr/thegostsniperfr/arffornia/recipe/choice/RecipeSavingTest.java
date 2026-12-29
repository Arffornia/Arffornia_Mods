package fr.thegostsniperfr.arffornia.recipe.choice;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeSavingTest {
    private static final String HAND = "minecraft:crafting";
    private static final String MIXER = "create:mixing";

    private static RecipePart part(long amount, String... accepts) {
        return RecipePart.item(List.of(accepts), amount);
    }

    private static RecipeWay way(String id, String runBy, int made, RecipePart... parts) {
        return new RecipeWay(ResourceLocation.parse(id), ResourceLocation.parse(runBy), List.of(parts), made);
    }

    @Test
    void comparesTheSameNumberMadeWhenOneRecipeGivesMore() {
        RecipeWay hand = way("a:hand", HAND, 1, part(2, "create:alloy"), part(1, "create:sheet"));
        RecipeWay mixer = way("a:mixer", MIXER, 2, part(3, "create:alloy"), part(2, "create:sheet"));

        RecipeSaving saving = RecipeSaving.between(hand, mixer);

        assertEquals(new RecipeSaving(2, List.of(part(1, "create:alloy")), List.of()), saving);
    }

    @Test
    void comparesTheSmallestCommonNumberWhenNeitherDividesTheOther() {
        RecipeWay two = way("a:two", HAND, 2, part(4, "a:x"));
        RecipeWay three = way("a:three", MIXER, 3, part(5, "a:x"));

        assertEquals(new RecipeSaving(6, List.of(part(2, "a:x")), List.of()), RecipeSaving.between(two, three));
    }

    @Test
    void matchesATagWithOneOfItsItems() {
        RecipeWay tagged = way("a:tagged", HAND, 1, part(2, "a:sheet", "b:plate"));
        RecipeWay plain = way("a:plain", MIXER, 1, part(1, "b:plate"));

        assertEquals(new RecipeSaving(1, List.of(part(1, "a:sheet", "b:plate")), List.of()), RecipeSaving.between(tagged, plain));
    }

    @Test
    void leavesAPlainItemToItsExactMatchBeforeATag() {
        RecipeWay usual = way("a:usual", HAND, 1, part(1, "a:x", "a:y"), part(1, "a:x"));
        RecipeWay other = way("a:other", MIXER, 1, part(1, "a:x"), part(1, "a:y"));

        assertTrue(RecipeSaving.between(usual, other).isSameCost());
    }

    @Test
    void saysWhatIsTakenInsteadWhenAPartIsSwapped() {
        RecipeWay usual = way("a:usual", HAND, 1, part(2, "m:ingot"), part(1, "a:sheet"));
        RecipeWay other = way("a:other", MIXER, 1, part(2, "m:dust"));

        assertEquals(new RecipeSaving(1, List.of(part(2, "m:ingot"), part(1, "a:sheet")), List.of(part(2, "m:dust"))), RecipeSaving.between(usual, other));
    }

    @Test
    void doesNotCountAToolThePlayerGetsBack() {
        RecipeWay hand = way("a:hand", HAND, 1, part(2, "a:iron"), new RecipePart(false, List.of("a:wrench"), 1, true));
        RecipeWay machine = way("a:machine", MIXER, 1, part(2, "a:iron"));

        assertTrue(RecipeSaving.between(hand, machine).isSameCost());
    }

    @Test
    void neverMatchesAFluidWithAnItemOfTheSameName() {
        RecipeWay item = way("a:item", HAND, 1, part(1, "a:tar"));
        RecipeWay fluid = way("a:fluid", MIXER, 1, new RecipePart(true, List.of("a:tar"), 1, false));

        assertEquals(1, RecipeSaving.between(item, fluid).more().size());
    }

    @Test
    void theWayMadeByHandIsTheUsualOneWhateverTheOrder() {
        RecipeWay hand = way("z:hand", HAND, 1, part(2, "a:x"));
        RecipeWay mixer = way("a:mixer", MIXER, 1, part(1, "a:x"));

        assertEquals(List.of(hand), RecipeChoice.among(null, List.of(mixer, hand)).stream().map(RecipeChoice::usual).toList());
    }

    @Test
    void anotherMachineAtTheSameCostIsStillAChoiceButNotTheSameMachine() {
        RecipeWay hand = way("a:hand", HAND, 1, part(2, "a:x"));
        RecipeWay copy = way("a:copy", HAND, 1, part(2, "a:x"));
        RecipeWay mixer = way("a:mixer", MIXER, 1, part(2, "a:x"));

        assertEquals(List.of(mixer), RecipeChoice.among(null, List.of(hand, copy, mixer)).stream().map(RecipeChoice::other).toList());
    }

    @Test
    void aWayThatOnlyCostsMoreIsNotAChoice() {
        RecipeWay hand = way("a:hand", HAND, 1, part(2, "a:x"));
        RecipeWay mixer = way("a:mixer", MIXER, 1, part(3, "a:x"));

        assertTrue(RecipeChoice.among(null, List.of(hand, mixer)).isEmpty());
    }
}
