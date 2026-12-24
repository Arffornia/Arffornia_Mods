package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.Optional;

/**
 * The Space Elevator kit. Placing it needs room for the whole finished Elevator and a team without one; a refusal says
 * why in the action bar. In a tutorial plot the compact tour Elevator stands on its pad, so neither rule applies there.
 */
public class SpaceElevatorItem extends BlockItem {
    public SpaceElevatorItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        Optional<Component> refusal = refusal(context);
        if (refusal.isPresent()) {
            if (context.getPlayer() != null && !context.getLevel().isClientSide()) {
                context.getPlayer().displayClientMessage(refusal.get().copy().withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }

    /** Why the kit cannot go where {@code context} aims, or empty when it can. The client only knows the site rules. */
    public static Optional<Component> refusal(BlockPlaceContext context) {
        Level level = context.getLevel();
        if (isTourPlot(level)) {
            return Optional.empty();
        }
        if (!level.isClientSide()) {
            if (!(context.getPlayer() instanceof ServerPlayer player)) {
                return Optional.of(Component.translatable("chat.arffornia.machine.no_progression"));
            }
            long progressionId = Progressions.activeProgressionOf(player);
            if (TutorialSandbox.isSandboxId(progressionId)) {
                return Optional.empty();
            }
            if (progressionId == ModAttachments.NO_PROGRESSION) {
                return Optional.of(Component.translatable("chat.arffornia.machine.no_progression"));
            }
            Optional<GlobalPos> existing = PlacedElevators.get(player.server).first(progressionId);
            if (existing.isPresent()) {
                BlockPos pos = existing.get().pos();
                return Optional.of(Component.translatable("chat.arffornia.space_elevator.team_has_one", pos.getX(), pos.getY(), pos.getZ()));
            }
        }
        Optional<Component> problem = ElevatorSite.check(level, context.getClickedPos(), facingFor(context)).problem();
        if (problem.isEmpty() && level instanceof ServerLevel server && context.getPlayer() instanceof ServerPlayer player) {
            return SiteLand.problem(server, Progressions.activeProgressionOf(player), player,
                    ElevatorLayout.all().stream().map(cell -> ElevatorLayout.toWorld(context.getClickedPos(), facingFor(context), cell.local())).toList());
        }
        return problem;
    }

    /** The controller faces the player who places it; the Elevator stands behind it. */
    public static Direction facingFor(BlockPlaceContext context) {
        return context.getHorizontalDirection().getOpposite();
    }

    public static boolean isTourPlot(Level level) {
        return level.dimension().equals(TutorialDimension.LEVEL);
    }
}
