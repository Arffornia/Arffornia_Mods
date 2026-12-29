package fr.thegostsniperfr.arffornia.recipe.choice;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** An item made in the usual way, or in another that spends something else. */
public record RecipeChoice(Item item, RecipeWay usual, RecipeWay other, RecipeSaving saving) {
    /** The usual way asks for the least: made by hand, else in a machine of ours, and from the fewest other mods. */
    static final Comparator<RecipeWay> USUAL_FIRST = Comparator
            .comparingInt((RecipeWay way) -> way.isByHand() ? 0 : isOurs(way.runBy()) ? 1 : 2)
            .thenComparingLong(way -> way.parts().stream().filter(RecipeChoice::isFromAnotherMod).count())
            .thenComparing(way -> way.recipe().toString());
    private static final Set<String> HOME = Set.of(Arffornia.MODID, ResourceLocation.DEFAULT_NAMESPACE);

    /** Each other way against the usual one, without those that only cost more or change nothing; those that save something first. */
    static List<RecipeChoice> among(Item item, List<RecipeWay> ways) {
        List<RecipeWay> sorted = ways.stream().sorted(USUAL_FIRST).toList();
        List<RecipeChoice> choices = new ArrayList<>();
        for (RecipeWay other : sorted.subList(Math.min(1, sorted.size()), sorted.size())) {
            RecipeWay usual = sorted.getFirst();
            RecipeSaving saving = RecipeSaving.between(usual, other);
            boolean changesMachine = !usual.runBy().equals(other.runBy());
            if (!saving.less().isEmpty() || saving.isSameCost() && changesMachine) {
                choices.add(new RecipeChoice(item, usual, other, saving));
            }
        }
        choices.sort(Comparator.comparing(choice -> choice.saving().isSameCost()));
        return List.copyOf(choices);
    }

    private static boolean isOurs(ResourceLocation id) {
        return id.getNamespace().equals(Arffornia.MODID);
    }

    private static boolean isFromAnotherMod(RecipePart part) {
        return part.accepts().stream().noneMatch(id -> HOME.contains(ResourceLocation.parse(id).getNamespace()));
    }
}
