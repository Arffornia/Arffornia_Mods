package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import fr.thegostsniperfr.arffornia.Arffornia;

import java.util.List;
import java.util.Optional;

/** A player's hand on a port of the quay. Everything is decided on the server from what it knows is wanted. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class QuayHand {
    /** Under the four ticks between two uses of a held right click. */
    private static final long COOLDOWN_MS = 150;

    private QuayHand() {
    }

    /** The port a click means: the one clicked, or that of the stand clicked when something wanted, or nothing, is in hand. */
    static Optional<BlockPos> portFor(SpaceElevatorBlockEntity elevator, BlockPos pos, BlockState state, ItemStack held) {
        if (state.getValue(SpaceElevatorPartBlock.LOOK) == PartLook.PORT) {
            return Optional.of(pos);
        }
        if (elevator.phase() < ElevatorPhases.FOUNDATION || elevator.isPost(pos) || !held.isEmpty() && !elevator.intake().isItemValid(0, held)) {
            return Optional.empty();
        }
        return ElevatorLayout.standPort(elevator.level(), ElevatorLayout.toLocal(elevator.getBlockPos(), elevator.facing(), pos))
                .map(port -> ElevatorLayout.toWorld(elevator.getBlockPos(), elevator.facing(), port));
    }

    static ItemInteractionResult use(Player player, SpaceElevatorBlockEntity elevator, BlockPos port, ItemStack held) {
        BlockPos local = ElevatorLayout.toLocal(elevator.getBlockPos(), elevator.facing(), port);
        boolean isStand = ElevatorLayout.isItemPort(elevator.level(), local);
        // A hopper or a pipe in hand is there to be plugged in, not to be refused.
        if (held.getItem() instanceof BlockItem && !elevator.intake().isItemValid(0, held)) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer server && MachineProgressions.checkUse(server, elevator.getLinkedProgressionId())
                && ServerPayloadChecks.allowRequest(server, "quay_port", COOLDOWN_MS)) {
            if (isStand) {
                deliver(server, elevator, port, held);
            } else {
                server.displayClientMessage(Component.translatable("chat.arffornia.quay.port_idle").withStyle(ChatFormatting.YELLOW), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(player.level().isClientSide());
    }

    private static void deliver(ServerPlayer player, SpaceElevatorBlockEntity elevator, BlockPos port, ItemStack held) {
        Component name = held.getHoverName();
        ItemStack kind = held.copy();
        int taken;
        if (player.isShiftKeyDown()) {
            taken = elevator.intake().deliverAll(player);
        } else {
            taken = elevator.intake().deliver(held);
            held.shrink(taken);
        }
        if (taken == 0 && elevator.noyauHandler().isItemValid(0, held)) {
            elevator.noyauHandler().feed(player, held);
            return;
        }
        if (taken == 0) {
            player.displayClientMessage(refusal(elevator.wants(), held).copy().withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        player.level().playSound(null, port, ModSounds.get(ArfSound.DELIVERY_CLUNK), SoundSource.BLOCKS, 1, 1);
        List<Want> wants = elevator.wants();
        Component line = player.isShiftKeyDown() ? Component.translatable("chat.arffornia.quay.delivered_all", taken)
                : wants.stream().filter(want -> kind.is(want.item())).findFirst()
                .map(want -> Component.translatable("chat.arffornia.quay.delivered", taken, name, want.given(), want.asked()))
                .orElseGet(() -> Component.translatable("chat.arffornia.quay.delivered_all", taken));
        player.displayClientMessage(line.copy().withStyle(ChatFormatting.GREEN), true);
    }

    private static Component refusal(List<Want> wants, ItemStack held) {
        if (wants.isEmpty()) {
            return Component.translatable("chat.arffornia.quay.no_goal");
        }
        List<Want> missing = wants.stream().filter(want -> want.missing() > 0).toList();
        if (missing.isEmpty()) {
            return Component.translatable("chat.arffornia.quay.complete");
        }
        if (wants.stream().anyMatch(want -> held.is(want.item()))) {
            return Component.translatable("chat.arffornia.quay.enough", held.getHoverName());
        }
        return Component.translatable("chat.arffornia.quay.wanted", ComponentUtils.formatList(missing,
                want -> Component.translatable("chat.arffornia.quay.part", want.missing(), want.item().getDescription())));
    }

    /** Sneaking skips a block for the item in hand; on a port, with something wanted in hand, it means "give everything". */
    @SubscribeEvent
    public static void onSneakClick(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (player.isShiftKeyDown() && state.getBlock() instanceof SpaceElevatorPartBlock
                && SpaceElevatorPartBlock.controllerOf(event.getLevel(), event.getPos())
                .filter(elevator -> elevator.intake().isItemValid(0, event.getItemStack()))
                .flatMap(elevator -> QuayHand.portFor(elevator, event.getPos(), state, event.getItemStack())).isPresent()) {
            event.setUseBlock(TriState.TRUE);
        }
    }
}
