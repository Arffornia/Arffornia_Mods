package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.item.ModDataComponents;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.LinkOutcome;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Issue;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Problem;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.RingState;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * The Wrench's link mode for the Particle Accelerator (spec 022), on the same pending-link component as the heliostat
 * mirrors: the Wrench remembers the last node used, and the next node used links the segment between them. Starting
 * at the Injector and using each pylon in turn builds the ring; using the Injector again closes it. Using a ring
 * pylon then a free pylon re-routes the ring through the new one; using two neighbours of the ring again unlinks the
 * segment between them.
 */
public final class AcceleratorLinks {
    public enum Use { SELECTED, LINKED, REROUTED, CLOSED, UNLINKED, REFUSED }

    /** At most this many problems are listed in chat by a ring check; the rest are counted. */
    public static final int LISTED_PROBLEMS = 8;

    private AcceleratorLinks() {
    }

    /** {@code node} is the Injector's controller or a pylon head. */
    public static Use use(ItemStack wrench, ServerPlayer player, BlockPos node) {
        ServerLevel level = player.serverLevel();
        GlobalPos pending = wrench.get(ModDataComponents.WRENCH_LINK.get());
        InjectorBlockEntity ring = pending == null || pending.pos().equals(node) ? null : ringOf(level, pending).orElse(null);
        boolean clickedOtherInjector = level.getBlockEntity(node) instanceof InjectorBlockEntity clicked && clicked != ring;
        if (ring == null || clickedOtherInjector) {
            return select(wrench, player, level, node, pending);
        }
        if (!Multiblocks.mayConfigure(player, ring)) {
            return Use.REFUSED;
        }
        ring.claimOwner(player.getUUID());
        LinkOutcome outcome = ring.link(level, pending.pos(), node);
        switch (outcome.result()) {
            case REFUSED -> {
                player.displayClientMessage(refusal(outcome.issue()), true);
                return Use.REFUSED;
            }
            case CLOSED -> {
                wrench.remove(ModDataComponents.WRENCH_LINK.get());
                player.displayClientMessage(summary(ring.ringState()), true);
                return Use.CLOSED;
            }
            case UNLINKED -> {
                wrench.set(ModDataComponents.WRENCH_LINK.get(), GlobalPos.of(level.dimension(), node.immutable()));
                player.displayClientMessage(Component.translatable("chat.arffornia.accelerator.unlinked").withStyle(ChatFormatting.YELLOW), true);
                return Use.UNLINKED;
            }
            case REROUTED -> {
                wrench.set(ModDataComponents.WRENCH_LINK.get(), GlobalPos.of(level.dimension(), node.immutable()));
                player.displayClientMessage(Component.translatable("chat.arffornia.accelerator.rerouted", ring.pylons().size())
                        .withStyle(ChatFormatting.GREEN), true);
                return Use.REROUTED;
            }
            default -> {
                wrench.set(ModDataComponents.WRENCH_LINK.get(), GlobalPos.of(level.dimension(), node.immutable()));
                player.displayClientMessage(Component.translatable("chat.arffornia.accelerator.linked", ring.pylons().size(),
                        Math.round(ring.ringState().length())).withStyle(ChatFormatting.GREEN), true);
                return Use.LINKED;
            }
        }
    }

    private static Use select(ItemStack wrench, ServerPlayer player, ServerLevel level, BlockPos node, @Nullable GlobalPos pending) {
        if (level.getBlockEntity(node) instanceof InjectorBlockEntity injector) {
            if (!Multiblocks.mayConfigure(player, injector)) {
                return Use.REFUSED;
            }
            injector.claimOwner(player.getUUID());
            wrench.set(ModDataComponents.WRENCH_LINK.get(), GlobalPos.of(level.dimension(), node.immutable()));
            player.displayClientMessage(Component.translatable("chat.arffornia.accelerator.injector_selected"), true);
            return Use.SELECTED;
        }
        Optional<BlockPos> owner = AcceleratorRings.get(level).ownerOf(node);
        if (owner.isEmpty()) {
            player.displayClientMessage(Component.translatable("chat.arffornia.accelerator.start_at_injector").withStyle(ChatFormatting.YELLOW), true);
            return Use.REFUSED;
        }
        if (!(level.isLoaded(owner.get()) && level.getBlockEntity(owner.get()) instanceof InjectorBlockEntity)) {
            player.displayClientMessage(refusal(Issue.at(Problem.INJECTOR_UNLOADED, owner.get())), true);
            return Use.REFUSED;
        }
        wrench.set(ModDataComponents.WRENCH_LINK.get(), GlobalPos.of(level.dimension(), node.immutable()));
        player.displayClientMessage(Component.translatable("chat.arffornia.accelerator.pylon_selected"), true);
        return Use.SELECTED;
    }

    /** The loaded, formed Injector whose ring {@code pending} is a node of. */
    private static Optional<InjectorBlockEntity> ringOf(ServerLevel level, GlobalPos pending) {
        if (!pending.dimension().equals(level.dimension()) || !level.isLoaded(pending.pos())) {
            return Optional.empty();
        }
        if (level.getBlockEntity(pending.pos()) instanceof InjectorBlockEntity injector) {
            return injector.isFormed() ? Optional.of(injector) : Optional.empty();
        }
        if (!(level.getBlockEntity(pending.pos()) instanceof PylonBlockEntity)) {
            return Optional.empty();
        }
        return AcceleratorRings.get(level).ownerOf(pending.pos())
                .filter(level::isLoaded)
                .map(level::getBlockEntity)
                .filter(InjectorBlockEntity.class::isInstance)
                .map(InjectorBlockEntity.class::cast);
    }

    /** Sneak with the Wrench on the Injector: every problem of the ring, with its position. */
    public static void checkRing(ServerPlayer player, InjectorBlockEntity injector) {
        RingState state = injector.checkRing(player.serverLevel());
        player.sendSystemMessage(injector.runStatus());
        player.sendSystemMessage(summary(state));
        state.issues().stream().limit(LISTED_PROBLEMS)
                .forEach(issue -> player.sendSystemMessage(Component.translatable("chat.arffornia.accelerator.problem_line", issue.describe()).withStyle(ChatFormatting.RED)));
        if (state.issues().size() > LISTED_PROBLEMS) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.accelerator.more_problems", state.issues().size() - LISTED_PROBLEMS)
                    .withStyle(ChatFormatting.RED));
        }
    }

    public static Component summary(RingState state) {
        if (state.valid()) {
            return Component.translatable("chat.arffornia.accelerator.ring_valid", Math.round(state.length()), state.pylons(), state.bends(),
                    state.boosters(), state.detectors().size(), Math.round(state.energyCeiling())).withStyle(ChatFormatting.GREEN);
        }
        return Component.translatable("chat.arffornia.accelerator.ring_problems", state.issues().size(),
                state.issues().isEmpty() ? Component.empty() : state.issues().getFirst().describe()).withStyle(ChatFormatting.YELLOW);
    }

    public static Component refusal(@Nullable Issue issue) {
        Component reason = issue == null ? Component.empty() : issue.describe();
        return Component.translatable("chat.arffornia.accelerator.refused", reason).withStyle(ChatFormatting.RED);
    }
}
