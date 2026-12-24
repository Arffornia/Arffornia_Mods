package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A block of a formed structure other than its master. It is drawn by the master's renderer, drops the block it
 * replaced and takes the whole structure apart when it goes.
 */
public class MultiblockPartBlock extends BaseEntityBlock {
    public static final MapCodec<MultiblockPartBlock> CODEC = simpleCodec(MultiblockPartBlock::new);

    public MultiblockPartBlock(Properties properties) {
        super(properties);
    }

    public MultiblockPartBlock() {
        this(Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL)
                .noOcclusion().dynamicShape().pushReaction(PushReaction.BLOCK));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        MultiblockMachineBlockEntity machine = level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part ? part.machine() : null;
        return machine != null ? machine.supportShape(pos) : Shapes.block();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MultiblockPartBlockEntity(pos, state);
    }

    /**
     * By hand, a firebox takes the fuel held and a fluid port fills or empties the bucket held (spec 028), for the
     * machine's team only. Anything else goes on to the machine's menu.
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part) || part.machine() == null || part.port().isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (part.original().getBlock() instanceof PortBlock port) {
            ItemInteractionResult own = port.useFormed(stack, part, player, hit.getDirection());
            if (own != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
                return own;
            }
        }
        PortKind kind = part.port().get();
        boolean refuel = kind == PortKind.FIREBOX && MultiblockMachineBlockEntity.isFuel(stack);
        boolean bucket = kind.carriesFluids() && FluidUtil.getFluidHandler(stack).isPresent();
        if (!refuel && !bucket) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer) || !Multiblocks.mayConfigure(serverPlayer, part)) {
            return ItemInteractionResult.CONSUME_PARTIAL;
        }
        if (refuel) {
            IItemHandler fuel = part.items(hit.getDirection());
            if (fuel == null) {
                return ItemInteractionResult.CONSUME_PARTIAL;
            }
            ItemStack rest = ItemHandlerHelper.insertItem(fuel, stack.copy(), false);
            if (!player.getAbilities().instabuild) {
                player.setItemInHand(hand, rest);
            }
            return ItemInteractionResult.CONSUME;
        }
        if (FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) {
            return ItemInteractionResult.CONSUME;
        }
        tellTooLittleForABucket(player, stack, part, hit.getDirection());
        return ItemInteractionResult.CONSUME_PARTIAL;
    }

    /** A bucket takes all or nothing: without a word, a port that holds less looks broken. */
    private static void tellTooLittleForABucket(Player player, ItemStack held, MultiblockPartBlockEntity part, Direction face) {
        IFluidHandler tank = part.fluids(face);
        if (held.is(Items.BUCKET) && part.port().orElseThrow() == PortKind.FLUID_OUTPUT && tank != null && tank.getTanks() > 0
                && tank.getFluidInTank(0).getAmount() < FluidType.BUCKET_VOLUME) {
            player.displayClientMessage(Component.translatable("chat.arffornia.fluid_port.too_little_for_a_bucket", tank.getFluidInTank(0).getAmount(),
                    FluidType.BUCKET_VOLUME).withStyle(ChatFormatting.YELLOW), true);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part && part.machine() != null) {
            BlockPos master = part.master();
            return level.getBlockState(master).useWithoutItem(level, player, hit.withPosition(master));
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part) {
            MultiblockMachineBlockEntity machine = part.owner();
            if (machine != null) {
                machine.disassemble(pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MultiblockPartBlockEntity part) {
            return Multiblocks.dropsOf(part.original(), params);
        }
        return List.of();
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part
                ? part.original().getCloneItemStack(target, level, pos, player) : ItemStack.EMPTY;
    }

    @Override
    public boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part
                ? Multiblocks.canHarvest(part.original(), level, pos, player) : super.canHarvestBlock(state, level, pos, player);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        float own = super.getDestroyProgress(state, player, level, pos);
        return level.getBlockEntity(pos) instanceof MultiblockPartBlockEntity part
                ? Multiblocks.destroyProgress(part.original(), player, level, pos, own) : own;
    }
}
