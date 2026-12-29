package fr.thegostsniperfr.arffornia.recipe.choice;

import java.util.ArrayList;
import java.util.List;

/**
 * What another way of making an item spends less and more than the usual one, for the same number made. Only counted from
 * the two recipes: an ingot and its dust are two things, and nothing is given a price.
 */
public record RecipeSaving(int made, List<RecipePart> less, List<RecipePart> more) {
    public static RecipeSaving between(RecipeWay usual, RecipeWay other) {
        int made = usual.made() / gcd(usual.made(), other.made()) * other.made();
        List<RecipePart> less = spent(usual, made);
        List<RecipePart> more = spent(other, made);
        // The exact same parts first: a tag must not use up what a plain item of the other recipe matches better.
        cancel(less, more, true);
        cancel(less, more, false);
        return new RecipeSaving(made, List.copyOf(less), List.copyOf(more));
    }

    public boolean isSameCost() {
        return less.isEmpty() && more.isEmpty();
    }

    private static List<RecipePart> spent(RecipeWay way, int made) {
        return new ArrayList<>(way.partsFor(made).stream().filter(part -> !part.isKept()).toList());
    }

    private static void cancel(List<RecipePart> less, List<RecipePart> more, boolean isExact) {
        for (int i = 0; i < less.size(); i++) {
            for (int j = 0; j < more.size() && i < less.size(); j++) {
                RecipePart left = less.get(i);
                RecipePart right = more.get(j);
                if (isExact ? left.isFluid() != right.isFluid() || !left.accepts().equals(right.accepts()) : !left.overlaps(right)) {
                    continue;
                }
                long common = Math.min(left.amount(), right.amount());
                if (right.amount() == common) {
                    more.remove(j--);
                } else {
                    more.set(j, right.withAmount(right.amount() - common));
                }
                if (left.amount() == common) {
                    less.remove(i);
                    j = -1;
                } else {
                    less.set(i, left.withAmount(left.amount() - common));
                }
            }
        }
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }
}
