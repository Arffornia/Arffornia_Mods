package fr.thegostsniperfr.arffornia.compat.ftbchunks;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * A wrench rotates and dismantles blocks, so in a claim it needs FTB Chunks' break right ("edit"), not only its
 * right-click right ("interact"). Without this, mods that dismantle without a break event (Mekanism, AE2, Refined
 * Storage and others) hand another team's machines to anyone the claim lets interact: a team with public interaction, or a block
 * in {@code ftbchunks:interact_whitelist}.
 */
public final class WrenchClaims {
    private static final boolean CLAIMS_LOADED = ModList.get().isLoaded("ftbchunks");

    private WrenchClaims() {
    }

    public static void register() {
        // Before AE2's and Refined Storage's wrench hooks, which dismantle and cancel the event at NORMAL.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, WrenchClaims::onRightClickBlock);
    }

    /** Whether FTB Chunks lets this player break the block at {@code pos}; true without FTB Chunks. */
    public static boolean mayEdit(ServerPlayer player, BlockPos pos) {
        return !CLAIMS_LOADED || ClaimCheck.mayEdit(player, pos);
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getItemStack().is(Tags.Items.TOOLS_WRENCH)
                && !mayEdit(player, event.getPos())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    /** Holds the FTB Chunks references so this class loads only when the mod is present. */
    private static final class ClaimCheck {
        static boolean mayEdit(ServerPlayer player, BlockPos pos) {
            return !FTBChunksAPI.api().isManagerLoaded() || !FTBChunksAPI.api().getManager()
                    .shouldPreventInteraction(player, InteractionHand.MAIN_HAND, pos, Protection.EDIT_BLOCK, null);
        }
    }
}
