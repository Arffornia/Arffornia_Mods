package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoice;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoices;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipePart;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeSaving;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeWay;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** The choices of the loaded recipes as JEI shows them, worked out once per recipe reload, and their words. */
final class ChoicePages {
    static final ChoicePages NONE = new ChoicePages(List.of(), Map.of());
    /** Create's stations that turn nothing: everything else of Create is driven by a shaft. */
    private static final Set<String> WITHOUT_ROTATION = Set.of("item_application", "sandpaper_polishing", "emptying", "filling");

    /** What a locked way waits for, in the player's language. */
    record Lock(Component requirement, boolean isOpen) {
    }

    private final List<RecipeChoice> choices;
    private final Map<Item, StagedCraftingRecipe> stagedItems;

    private ChoicePages(List<RecipeChoice> choices, Map<Item, StagedCraftingRecipe> stagedItems) {
        this.choices = choices;
        this.stagedItems = stagedItems;
    }

    static ChoicePages of(ClientLevel level) {
        Map<Item, StagedCraftingRecipe> staged = new HashMap<>();
        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            if (holder.value() instanceof StagedCraftingRecipe recipe) {
                staged.put(recipe.inner().getResultItem(level.registryAccess()).getItem(), recipe);
            }
        }
        return new ChoicePages(RecipeChoices.all(level.getRecipeManager(), level.registryAccess()), staged);
    }

    List<RecipeChoice> all() {
        return choices;
    }

    List<RecipeChoice> withRecipe(ResourceLocation recipe) {
        List<Item> made = choices.stream().filter(choice -> choice.usual().recipe().equals(recipe) || choice.other().recipe().equals(recipe))
                .map(RecipeChoice::item).toList();
        return choices.stream().filter(choice -> made.contains(choice.item())).toList();
    }

    private List<RecipeChoice> of(Item item) {
        return choices.stream().filter(choice -> choice.item() == item).toList();
    }

    /** "Way 2/3: Mechanical Press", the usual way being the first. */
    Component title(RecipeChoice choice, RecipeWay way) {
        List<RecipeChoice> all = of(choice.item());
        int number = way == choice.usual() ? 1 : all.indexOf(choice) + 2;
        return Component.translatable("jei.arffornia.choice.way", number, all.size() + 1, name(way));
    }

    static RecipeType<RecipeHolder<?>> pageOf(RecipeWay way) {
        @SuppressWarnings("unchecked")
        RecipeType<RecipeHolder<?>> type = (RecipeType<RecipeHolder<?>>) (RecipeType<?>) RecipeType.createRecipeHolderType(way.runBy());
        return type;
    }

    /** The first machine JEI lists for this kind of recipe; empty before JEI has started. */
    static ItemStack machine(RecipeWay way) {
        IJeiRuntime jei = ArfforniaJeiPlugin.RUNTIME;
        if (jei == null || jei.getRecipeManager().getRecipeType(way.runBy()).isEmpty()) {
            return ItemStack.EMPTY;
        }
        return jei.getRecipeManager().createRecipeCatalystLookup(pageOf(way)).getItemStack().findFirst().orElse(ItemStack.EMPTY);
    }

    /** The goal that opens the recipe, or else the machine that runs it. */
    Optional<Lock> lock(RecipeWay way) {
        ClientLevel level = Minecraft.getInstance().level;
        Object recipe = level == null ? null : level.getRecipeManager().byKey(way.recipe()).map(RecipeHolder::value).orElse(null);
        if (recipe instanceof MachineRecipe machine && machine.stage().isPresent() && !Stages.isUnlocked(SyncedProgressionState.get(), machine.stage().get())) {
            return Optional.of(new Lock(Component.translatable("gui.arffornia.machine.recipe.not_unlocked"), false));
        }
        StagedCraftingRecipe staged = recipe instanceof StagedCraftingRecipe own ? own : stagedItems.get(machine(way).getItem());
        return Optional.ofNullable(staged).map(found -> new Lock(found.requirement(Minecraft.getInstance().options.languageCode), found.isUnlockedFor(SyncedProgressionState.get())));
    }

    static Component name(RecipeWay way) {
        if (way.runBy().getNamespace().equals(Arffornia.MODID) && ArfforniaJeiPlugin.RUNTIME != null) {
            return ArfforniaJeiPlugin.RUNTIME.getRecipeManager().getRecipeCategory(pageOf(way)).getTitle();
        }
        ItemStack machine = machine(way);
        return machine.isEmpty() ? Component.translatable("jei.arffornia.choice.other_machine") : machine.getHoverName();
    }

    /** What the other way asks for besides its parts and that the usual one does not: its power. */
    static Optional<Component> need(RecipeChoice choice) {
        return power(choice.other()).filter(power -> !power.equals(power(choice.usual()).orElse(null)));
    }

    private static Optional<Component> power(RecipeWay way) {
        ResourceLocation type = way.runBy();
        return switch (type.getNamespace()) {
            case "create" -> WITHOUT_ROTATION.contains(type.getPath()) ? Optional.empty() : Optional.of(Component.translatable("jei.arffornia.choice.rotation"));
            case Arffornia.MODID, "ae2", "mekanism" -> Optional.of(Component.translatable("jei.arffornia.choice.electricity"));
            default -> Optional.empty();
        };
    }

    static List<Component> verdict(RecipeSaving saving) {
        if (saving.isSameCost()) {
            return List.of(Component.translatable("jei.arffornia.choice.same"));
        }
        Component less = Component.translatable("jei.arffornia.choice.less", list(saving.less()));
        return saving.more().isEmpty() ? List.of(less) : List.of(less, Component.translatable("jei.arffornia.choice.more", list(saving.more())));
    }

    private static Component list(List<RecipePart> parts) {
        MutableComponent list = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            RecipePart part = parts.get(i);
            list.append(i == 0 ? "" : ", ").append(Component.translatable(part.isFluid() ? "jei.arffornia.choice.fluid" : "jei.arffornia.choice.part", part.amount(), name(part)));
        }
        return list;
    }

    private static Component name(RecipePart part) {
        return part.isFluid() ? fluids(part).getFirst().getHoverName() : stacks(part).getFirst().getHoverName();
    }

    static List<ItemStack> stacks(RecipePart part) {
        return part.accepts().stream().map(id -> new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), (int) part.amount())).toList();
    }

    static List<FluidStack> fluids(RecipePart part) {
        return part.accepts().stream().map(id -> new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)), (int) part.amount())).toList();
    }
}
