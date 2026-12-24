package fr.thegostsniperfr.arffornia.compat.mekanism;

import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * A port for gases (spec 035). The machine screens have no gauge for gas, so a right-click on the port says what the tank
 * holds; it also says that no recipe uses gas yet, as placing the port does.
 */
public class GasPortBlock extends PortBlock {
    private static final String NO_RECIPE = "chat.arffornia.gas_port.no_recipe";

    public GasPortBlock(PortKind kind, Properties properties) {
        super(kind, properties);
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return simpleCodec(properties -> new GasPortBlock(kind(), properties));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable(NO_RECIPE), true);
        }
    }

    /** A held block is placed against the port as usual. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.getMainHandItem().getItem() instanceof BlockItem || player.getOffhandItem().getItem() instanceof BlockItem
                || player.getMainHandItem().is(ModItems.WRENCH.get()) || player.getOffhandItem().is(ModItems.WRENCH.get())) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            tell(serverPlayer, Component.translatable("chat.arffornia.gas_port.loose", MekanismCompat.GAS_CAPACITY));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** By hand, a container of gas empties into the tank, and an empty one fills from it, whatever the port's direction: no recipe would use up a gas put in by mistake. */
    @Override
    public ItemInteractionResult useFormed(ItemStack stack, MultiblockPartBlockEntity part, Player player, Direction face) {
        if (stack.is(ModItems.WRENCH.get())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.SUCCESS;
        }
        MultiblockMachineBlockEntity machine = part.machine();
        if (machine == null || !Multiblocks.mayConfigure(serverPlayer, part)) {
            return ItemInteractionResult.CONSUME_PARTIAL;
        }
        IChemicalTank tank = machine.getData(MekanismCompat.GAS_TANK);
        if (part.side(face) != SideMode.NONE) {
            exchangeOne(stack, tank, player);
        }
        ChemicalStack gas = tank.getStack();
        tell(serverPlayer, gas.isEmpty() ? Component.translatable("chat.arffornia.gas_port.empty", tank.getCapacity())
                : Component.translatable("chat.arffornia.gas_port.holds", gas.getTextComponent(), gas.getAmount(), tank.getCapacity()));
        if (machine.lacksFluidInputPort()) {
            serverPlayer.sendSystemMessage(Component.translatable("chat.arffornia.gas_port.no_fluid_port"));
        }
        return ItemInteractionResult.CONSUME;
    }

    /** One container of the stack, as with buckets: a creative player's does not change. */
    private static void exchangeOne(ItemStack stack, IChemicalTank tank, Player player) {
        boolean creative = player.getAbilities().instabuild;
        ItemStack container = creative || stack.getCount() > 1 ? stack.copyWithCount(1) : stack;
        IChemicalHandler held = container.getCapability(MekanismCompat.CHEMICAL_ITEM);
        if (held == null) {
            return;
        }
        exchange(held, tank);
        if (!creative && !ItemStack.isSameItemSameComponents(container, stack)) {
            stack.shrink(1);
            ItemHandlerHelper.giveItemToPlayer(player, container);
        }
    }

    private static void exchange(IChemicalHandler held, IChemicalTank tank) {
        ChemicalStack offered = held.extractChemical(Long.MAX_VALUE, Action.SIMULATE);
        if (!offered.isEmpty()) {
            long taken = offered.getAmount() - tank.insert(offered, Action.SIMULATE, AutomationType.MANUAL).getAmount();
            if (taken > 0) {
                tank.insert(held.extractChemical(offered.copyWithAmount(taken), Action.EXECUTE), Action.EXECUTE, AutomationType.MANUAL);
            }
            return;
        }
        ChemicalStack stored = tank.getStack();
        if (!stored.isEmpty()) {
            long taken = stored.getAmount() - held.insertChemical(stored.copy(), Action.SIMULATE).getAmount();
            held.insertChemical(tank.extract(taken, Action.EXECUTE, AutomationType.MANUAL), Action.EXECUTE);
        }
    }

    private static void tell(ServerPlayer player, Component contents) {
        player.sendSystemMessage(contents);
        player.sendSystemMessage(Component.translatable(NO_RECIPE).withStyle(ChatFormatting.GRAY));
    }
}
