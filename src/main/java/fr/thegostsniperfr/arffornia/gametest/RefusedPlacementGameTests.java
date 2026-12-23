package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** A client places the block before the server answers: when the server refuses, the item has to come back at once (R49). */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class RefusedPlacementGameTests {
    private static final String PLATFORM = "platform";
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);

    private RefusedPlacementGameTests() {
    }

    /** Uses three planks on a stone block, and returns how many planks each full inventory the client got shows. */
    private static List<Integer> placePlanks(GameTestHelper helper) {
        helper.setBlock(FLOOR, Blocks.STONE);
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "refused"));
        player.moveTo(Vec3.atCenterOf(helper.absolutePos(FLOOR.above(2))));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_PLANKS, 3));
        List<Integer> sent = new ArrayList<>();
        player.inventoryMenu.setSynchronizer(new ContainerSynchronizer() {
            @Override
            public void sendInitialData(AbstractContainerMenu menu, NonNullList<ItemStack> items, ItemStack carried, int[] data) {
                sent.add(items.stream().filter(stack -> stack.is(Items.OAK_PLANKS)).mapToInt(ItemStack::getCount).sum());
            }

            @Override
            public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
            }

            @Override
            public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {
            }

            @Override
            public void sendDataChange(AbstractContainerMenu menu, int id, int value) {
            }
        });
        sent.clear();
        BlockPos floor = helper.absolutePos(FLOOR);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
        return sent;
    }

    private static <E extends net.neoforged.bus.api.Event> List<Integer> placePlanksRefusedBy(GameTestHelper helper, Class<E> type, Consumer<E> refusal) {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, false, type, refusal);
        try {
            return placePlanks(helper);
        } finally {
            NeoForge.EVENT_BUS.unregister(refusal);
        }
    }

    @GameTest(template = PLATFORM)
    public static void aPlayerGetsTheItemBackWhenTheServerCancelsThePlacement(GameTestHelper helper) {
        BlockPos above = helper.absolutePos(FLOOR.above());

        List<Integer> sent = placePlanksRefusedBy(helper, BlockEvent.EntityPlaceEvent.class, event -> {
            if (event.getPos().equals(above)) {
                event.setCanceled(true);
            }
        });

        helper.assertTrue(helper.getBlockState(FLOOR.above()).isAir() && sent.equals(List.of(3)), "Inventories sent: " + sent);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aPlayerGetsTheItemBackWhenTheServerRefusesToUseIt(GameTestHelper helper) {
        BlockPos floor = helper.absolutePos(FLOOR);

        List<Integer> sent = placePlanksRefusedBy(helper, PlayerInteractEvent.RightClickBlock.class, event -> {
            if (event.getPos().equals(floor)) {
                event.setUseItem(TriState.FALSE);
            }
        });

        helper.assertTrue(helper.getBlockState(FLOOR.above()).isAir() && sent.equals(List.of(3)), "Inventories sent: " + sent);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anAllowedPlacementSendsNoFullInventory(GameTestHelper helper) {
        List<Integer> sent = placePlanks(helper);

        helper.assertTrue(helper.getBlockState(FLOOR.above()).is(Blocks.OAK_PLANKS) && sent.isEmpty(), "Inventories sent: " + sent);
        helper.succeed();
    }
}
