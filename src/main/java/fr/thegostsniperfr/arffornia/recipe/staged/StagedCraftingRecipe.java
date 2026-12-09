package fr.thegostsniperfr.arffornia.recipe.staged;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.Stages;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * {@code arffornia:staged}: a crafting recipe a player crafts only once their team has passed {@link #gate()} (the
 * milestone lock, L2 of machines plan v2). A craft with no player behind it (Create mechanical crafter, AE2, the vanilla
 * Crafter, a fake player) always matches: the stage gate on Arffornia materials (L1) is what holds those back.
 * <pre>{"type": "arffornia:staged", "gate": "arffornia:milestone/tutorial/first_power",
 *  "title": {"en": "First power", "fr": "Première énergie"}, "recipe": {"type": "minecraft:crafting_shaped", ...}}</pre>
 */
public interface StagedCraftingRecipe extends CraftingRecipe {
    String gate();

    /** The milestone's display name by language ({@code en}, {@code fr}), as the website model gives it. */
    Map<String, String> title();

    CraftingRecipe inner();

    static StagedCraftingRecipe of(String gate, Map<String, String> title, CraftingRecipe inner) {
        return inner instanceof ShapedRecipe shaped ? new StagedShapedRecipe(gate, title, shaped) : new StagedDelegatingRecipe(gate, title, inner);
    }

    static boolean allowsCurrentCrafter(String gate) {
        ServerPlayer player = CraftingPlayer.current();
        return player == null || Stages.isUnlocked(player.server, Progressions.activeProgressionOf(player), Optional.of(gate));
    }

    /**
     * What a client shows for an output it matched without a player (other mods' grids match on both sides): a staged
     * recipe that the synced progression has not unlocked is hidden, as the server, which matches for the player, sends
     * nothing to correct it.
     */
    static boolean hiddenOnClient(@Nullable RecipeHolder<?> recipe, ProgressionSnapshot syncedProgression) {
        return recipe != null && recipe.value() instanceof StagedCraftingRecipe staged && !staged.isUnlockedFor(syncedProgression);
    }

    default boolean isUnlockedFor(ProgressionSnapshot progression) {
        return !progression.retired() && Stages.isUnlocked(progression, gate());
    }

    /** "Deliver the milestone X in the Space Elevator" or "Opens with stage N", in {@code language}. */
    default Component lockReason(String language) {
        return switch (Stages.requirement(gate()).orElse(new Stages.Requirement.Milestone(gate()))) {
            case Stages.Requirement.Stage stage -> Component.translatable("gui.arffornia.staged.locked_stage", stage.number());
            case Stages.Requirement.Milestone milestone -> Component.translatable("gui.arffornia.staged.locked_milestone",
                    milestoneName(milestone.key(), language));
        };
    }

    /** "Unlocked by the milestone X" or "Unlocked at stage N", in {@code language}. */
    default Component requirement(String language) {
        return switch (Stages.requirement(gate()).orElse(new Stages.Requirement.Milestone(gate()))) {
            case Stages.Requirement.Stage stage -> Component.translatable("gui.arffornia.staged.requires_stage", stage.number());
            case Stages.Requirement.Milestone milestone -> Component.translatable("gui.arffornia.staged.requires_milestone",
                    milestoneName(milestone.key(), language));
        };
    }

    private Component milestoneName(String key, String language) {
        String shortLanguage = language.length() >= 2 ? language.substring(0, 2) : language;
        return WebsiteText.of(title().getOrDefault(shortLanguage, title().getOrDefault("en", key)));
    }
}
