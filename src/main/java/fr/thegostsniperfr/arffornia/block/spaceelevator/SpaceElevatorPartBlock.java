package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.EventHooks;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * A block of a built Space Elevator other than its controller: the console above the controller, and every block a
 * build phase adds. Phase blocks cannot be broken while their controller stands (the Elevator is taken down from the
 * controller, which refunds it).
 * <p>
 * The block's hardness is -1, the unbreakable value Create drills, digital miners and other block breakers check, so
 * machines never break any state of it, the console and parts left without a controller included. Players mine those
 * by hand at {@link #MINING_HARDNESS} through {@link #getDestroyProgress}; {@link ElevatorPartGuard} stops creative
 * players on the parts of a standing Elevator.
 */
public class SpaceElevatorPartBlock extends Block implements SimpleWaterloggedBlock {

    /** Under the four ticks between two uses of a held right click. */
    private static final long FEED_COOLDOWN_MS = 150;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final EnumProperty<PartLook> LOOK = EnumProperty.create("look", PartLook.class);
    private static final VoxelShape CONSOLE_SHAPE = Stream.of(
            Block.box(2, 0, 7, 4, 2, 9),
            Block.box(12, 0, 7, 14, 2, 9),
            Block.box(1, 2, 7, 15, 4, 9),
            Block.box(0, 2, 2, 16, 4, 7),
            Block.box(0, 2, 9, 16, 4, 14)
    ).reduce(Shapes::or).get();
    /** How hard the console and orphan parts are to mine by hand. */
    public static final float MINING_HARDNESS = 3.5F;
    private static final VoxelShape THIN_SHAPE = Block.box(6, 0, 6, 10, 16, 10);

    public SpaceElevatorPartBlock() {
        super(Properties.of()
                .mapColor(MapColor.STONE)
                .sound(SoundType.STONE)
                .strength(-1.0F, 1200.0F)
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK)
                .requiresCorrectToolForDrops());
        this.registerDefaultState(this.stateDefinition.any().setValue(WATERLOGGED, false).setValue(LOOK, PartLook.CONSOLE));
    }

    public static BlockState of(PartLook look) {
        return ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState().setValue(LOOK, look);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        FluidState fluidState = ctx.getLevel().getFluidState(ctx.getClickedPos());
        return this.defaultBlockState().setValue(WATERLOGGED, fluidState.getType() == Fluids.WATER);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                  LevelAccessor level, BlockPos currentPos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(currentPos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, direction, neighborState, level, currentPos, neighborPos);
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return false;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        PartLook look = state.getValue(LOOK);
        if (look == PartLook.CONSOLE) {
            return CONSOLE_SHAPE;
        }
        return look.isThin() ? THIN_SHAPE : Shapes.block();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (level instanceof Level world && isHeld(world, pos, state)) {
            return 0.0F;
        }
        int toolFactor = EventHooks.doPlayerHarvestCheck(player, state, level, pos) ? 30 : 100;
        return player.getDigSpeed(state, pos) / MINING_HARDNESS / toolFactor;
    }

    /** True for a phase part whose controller stands: only taking the controller down removes it. */
    public static boolean isHeld(Level level, BlockPos pos, BlockState state) {
        return state.is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get()) && state.getValue(LOOK) != PartLook.CONSOLE
                && controllerOf(level, pos).isPresent();
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide() && !state.is(newState.getBlock()) && state.getValue(LOOK) == PartLook.CONSOLE) {
            BlockPos masterPos = pos.below();
            if (level.getBlockState(masterPos).is(ModBlocks.SPACE_ELEVATOR.get())) {
                level.destroyBlock(masterPos, true);
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(LOOK) == PartLook.CONSOLE) {
            BlockPos masterPos = pos.below();
            return level.getBlockState(masterPos).useItemOn(stack, level, player, hand, hit.withPosition(masterPos));
        }
        Optional<SpaceElevatorBlockEntity> elevator = state.getValue(LOOK) == PartLook.PORT ? controllerOf(level, pos) : Optional.empty();
        if (elevator.isPresent() && pos.equals(elevator.get().noyauPort())) {
            if (player instanceof ServerPlayer serverPlayer && MachineProgressions.checkUse(serverPlayer, elevator.get().getLinkedProgressionId())
                    && ServerPayloadChecks.allowRequest(serverPlayer, "feed_noyau", FEED_COOLDOWN_MS)) {
                elevator.get().noyauHandler().feed(serverPlayer, stack);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos masterPos = state.getValue(LOOK) == PartLook.CONSOLE ? pos.below()
                : controllerOf(level, pos).map(BlockEntity::getBlockPos).orElse(null);
        if (masterPos == null) {
            return InteractionResult.PASS;
        }
        if (player.distanceToSqr(Vec3.atCenterOf(masterPos)) > reach()) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("chat.arffornia.space_elevator.use_console",
                        masterPos.getX(), masterPos.getY(), masterPos.getZ()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return level.getBlockState(masterPos).useWithoutItem(level, player, hit.withPosition(masterPos));
    }

    private static double reach() {
        double distance = ServerPayloadChecks.MAX_INTERACTION_DISTANCE - 1;
        return distance * distance;
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (state.getValue(LOOK) == PartLook.CONSOLE) {
            BlockPos masterPos = pos.below();
            level.getBlockState(masterPos).attack(level, masterPos, player);
        }
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(ModBlocks.SPACE_ELEVATOR.get());
    }

    @Override
    public String getDescriptionId() {
        return ModBlocks.SPACE_ELEVATOR.get().getDescriptionId();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED, LOOK);
    }

    /**
     * The controller whose Elevator covers {@code pos}, found among the block entities of the loaded chunks within an
     * Elevator's reach, on either side.
     */
    public static Optional<SpaceElevatorBlockEntity> controllerOf(Level level, BlockPos pos) {
        return ElevatorSite.elevatorsNear(level, pos, ElevatorLayout.DEPTH).stream().filter(elevator -> elevator.covers(pos)).findFirst();
    }
}
