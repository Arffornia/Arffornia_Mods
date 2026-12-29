package fr.thegostsniperfr.arffornia.recipe.choice;

import java.util.List;

/**
 * One thing a recipe asks for, whatever mod runs it.
 *
 * @param isFluid counted in mB, not in items
 * @param accepts the ids that will do, the one to show first; several for a tag
 * @param isKept  a tool the player gets back: shown, never counted as spent
 */
public record RecipePart(boolean isFluid, List<String> accepts, long amount, boolean isKept) {
    public RecipePart {
        accepts = List.copyOf(accepts);
        if (accepts.isEmpty() || amount <= 0) {
            throw new IllegalArgumentException("A part needs something to accept and an amount: " + accepts + " x" + amount);
        }
    }

    public static RecipePart item(List<String> accepts, long amount) {
        return new RecipePart(false, accepts, amount, false);
    }

    RecipePart withAmount(long other) {
        return new RecipePart(isFluid, accepts, other, isKept);
    }

    /** Whether one same item or fluid can serve both. */
    boolean overlaps(RecipePart other) {
        return isFluid == other.isFluid && accepts.stream().anyMatch(other.accepts::contains);
    }
}
