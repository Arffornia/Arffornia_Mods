package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.progression.TargetNameSync;
import net.minecraft.world.MenuProvider;
import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;

import java.util.stream.Stream;

public class SpaceElevator extends BaseEntityBlock implements SimpleWaterloggedBlock {

    /** One pull at a time: the goal may first have to be read from the website. */
    private static final long LEVER_COOLDOWN_MS = 1000, GROW_COOLDOWN_MS = 1000;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final MapCodec<SpaceElevator> CODEC = simpleCodec(SpaceElevator::new);
    /** The first build step stands: the site's model draws the launch post here. */
    public static final BooleanProperty BUILT = BooleanProperty.create("built");
    private static final VoxelShape SHAPE = Stream.of(
            Block.box(0, 1, 0, 16, 16, 16),
            Block.box(0, 0, 0, 2, 1, 2),
            Block.box(0, 0, 14, 2, 1, 16),
            Block.box(14, 0, 14, 16, 1, 16),
            Block.box(14, 0, 0, 16, 1, 2)
    ).reduce(Shapes::or).get();

    public SpaceElevator() {
        super(Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.5F, 6.0F)
                .sound(SoundType.METAL)
                .noOcclusion()
        );
        this.registerDefaultState(this.stateDefinition.any().setValue(WATERLOGGED, false).setValue(FACING, Direction.NORTH).setValue(BUILT, false));
    }

    public SpaceElevator(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(WATERLOGGED, false).setValue(FACING, Direction.NORTH).setValue(BUILT, false));
    }

    // --- Waterlogging ---
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        if (!MachineProgressions.canPlace(ctx)) {
            return null;
        }
        FluidState fluidState = ctx.getLevel().getFluidState(ctx.getClickedPos());
        return this.defaultBlockState().setValue(WATERLOGGED, fluidState.getType() == Fluids.WATER)
                .setValue(FACING, SpaceElevatorItem.facingFor(ctx));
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
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public VoxelShape getShape(BlockState pState, BlockGetter pLevel, BlockPos pPos, CollisionContext pContext) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState pState) {
        return pState.getValue(BUILT) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof SpaceElevatorBlockEntity elevator) {
            elevator.tick();
        }
    }

    /** The post opens its screen itself, with the goal: the game would open it for a spectator without it. */
    @Nullable
    @Override
    protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return null;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pPos, BlockState pState) {
        return new SpaceElevatorBlockEntity(pPos, pState);
    }

    @Override
    public boolean canSurvive(BlockState pState, LevelReader pLevel, BlockPos pPos) {
        BlockPos partPos = pPos.above();
        BlockState stateAbove = pLevel.getBlockState(partPos);
        boolean spaceIsFree = pLevel.isEmptyBlock(partPos) || stateAbove.canBeReplaced();
        return spaceIsFree && super.canSurvive(pState, pLevel, pPos);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED, FACING, BUILT);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState pState, Level pLevel, BlockPos pPos, Player pPlayer, BlockHitResult pHit) {
        if (!pLevel.isClientSide()) {
            if (pLevel.getBlockEntity(pPos) instanceof SpaceElevatorBlockEntity be && pPlayer instanceof ServerPlayer serverPlayer) {
                if (be.isPlacementClickEcho(serverPlayer.getUUID(), pLevel.getGameTime())) {
                    return InteractionResult.CONSUME;
                }
                long progressionId = be.getLinkedProgressionId();
                if (!MachineProgressions.checkUse(serverPlayer, progressionId)) {
                    return MachineProgressions.REFUSED;
                }

                if (be.isReady() && !pPlayer.isShiftKeyDown() && !TutorialSandbox.isSandboxId(progressionId)) {
                    if (ServerPayloadChecks.allowRequest(serverPlayer, "pull_lever", LEVER_COOLDOWN_MS)) {
                        ElevatorGoals.launch(serverPlayer, be);
                    }
                    return InteractionResult.CONSUME;
                }
                if (ServerPayloadChecks.allowRequest(serverPlayer, "grow_site", GROW_COOLDOWN_MS)) {
                    be.grow(serverPlayer);
                }
                ElevatorGoals.open(serverPlayer, be);
            }
        }
        return InteractionResult.sidedSuccess(pLevel.isClientSide());
    }

    @Override
    public void setPlacedBy(Level pLevel, BlockPos pPos, BlockState pState, @Nullable LivingEntity pPlacer, ItemStack pStack) {
        super.setPlacedBy(pLevel, pPos, pState, pPlacer, pStack);
        if (!pLevel.isClientSide) {
            BlockPos partPos = pPos.above();
            pLevel.setBlock(partPos, ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get().defaultBlockState(), 3);

            if (pPlacer instanceof ServerPlayer player && pLevel.getBlockEntity(pPos) instanceof SpaceElevatorBlockEntity be) {
                long progressionId = Progressions.activeProgressionOf(player);
                be.linkToProgression(progressionId);
                be.markPlaced(player.getUUID(), pLevel.getGameTime());
                if (!TutorialSandbox.isSandboxId(progressionId) && pLevel instanceof ServerLevel serverLevel) {
                    PlacedElevators.get(serverLevel.getServer()).add(progressionId, GlobalPos.of(pLevel.dimension(), pPos));
                    TargetNameSync.sendToTeam(serverLevel.getServer(), progressionId);
                }
            }
        }
    }

    @Override
    public void onRemove(BlockState pState, Level pLevel, BlockPos pPos, BlockState pNewState, boolean pIsMoving) {
        if (!pState.is(pNewState.getBlock())) {
            if (pLevel instanceof ServerLevel serverLevel) {
                PlacedElevators.get(serverLevel.getServer()).remove(GlobalPos.of(pLevel.dimension(), pPos));
            }
            if (pLevel.getBlockEntity(pPos) instanceof SpaceElevatorBlockEntity be) {
                if (pLevel instanceof ServerLevel serverLevel) {
                    TargetNameSync.sendToTeam(serverLevel.getServer(), be.getLinkedProgressionId());
                }
                NonNullList<ItemStack> items = NonNullList.create();
                for (int i = 0; i < be.itemHandler.getSlots(); i++) {
                    items.add(be.itemHandler.getStackInSlot(i));
                }
                items.addAll(be.dismantle());

                Containers.dropContents(pLevel, pPos, items);
                pLevel.updateNeighbourForOutputSignal(pPos, this);
            }

            BlockPos partPos = pPos.above();
            if (pLevel.getBlockState(partPos).is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get())) {
                pLevel.setBlock(partPos, pNewState.getFluidState().createLegacyBlock(), 35, 0);
            }
        }

        super.onRemove(pState, pLevel, pPos, pNewState, pIsMoving);
    }
}