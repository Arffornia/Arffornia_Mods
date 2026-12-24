package fr.thegostsniperfr.arffornia.mixin.compat.ae2;

import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.FakeSlot;
import appeng.menu.slot.PatternTermSlot;
import appeng.parts.encoding.EncodingMode;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingPlayer;
import fr.thegostsniperfr.arffornia.recipe.staged.LockedRecipes;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Arrays;
import java.util.Optional;

/**
 * AE2 encodes a crafting pattern only for a team that has unlocked the recipe (owner decision 2026-12-23). Patterns that
 * already exist keep working: the machines that craft them pass the lock (D8). The refusal comes before AE2's own code,
 * which would wipe the pattern waiting in the encoded slot.
 */
@Mixin(PatternEncodingTermMenu.class)
abstract class PatternEncodingTermMenuMixin {
    @Shadow
    private RecipeHolder<CraftingRecipe> currentRecipe;

    @Shadow
    @Final
    private PatternTermSlot craftOutputSlot;

    @Shadow
    @Final
    private FakeSlot[] craftingGridSlots;

    @Shadow
    public EncodingMode mode;

    @Shadow
    private ItemStack getAndUpdateOutput() {
        throw new AssertionError();
    }

    @WrapMethod(method = "getAndUpdateOutput")
    private ItemStack arffornia$withCraftingPlayer(Operation<ItemStack> original) {
        Player player = ((PatternEncodingTermMenu) (Object) this).getPlayer();
        ItemStack output = CraftingPlayer.call(player, original::call);
        if (player.level().isClientSide() && StagedCraftingRecipe.hiddenOnClient(currentRecipe, SyncedProgressionState.get())) {
            currentRecipe = null;
            craftOutputSlot.setResultItem(ItemStack.EMPTY);
            return ItemStack.EMPTY;
        }
        return output;
    }

    @WrapMethod(method = "encode")
    private void arffornia$refuseLockedRecipe(Operation<Void> original) {
        if (((PatternEncodingTermMenu) (Object) this).getPlayer() instanceof ServerPlayer player && mode == EncodingMode.CRAFTING
                && getAndUpdateOutput().isEmpty()) {
            CraftingInput grid = CraftingInput.of(3, 3, Arrays.stream(craftingGridSlots).map(FakeSlot::getItem).toList());
            Optional<StagedCraftingRecipe> locked = LockedRecipes.lockedFor(player, grid, player.level());
            if (locked.isPresent()) {
                player.sendSystemMessage(Component.translatable("chat.arffornia.ae2.pattern_locked",
                                locked.get().inner().assemble(grid, player.registryAccess()).getHoverName(),
                                locked.get().lockReason(player.clientInformation().language()))
                        .withStyle(ChatFormatting.RED));
                return;
            }
        }
        original.call();
    }
}
