package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.network.ClientboundSiteNoticePacket;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.sound.ArfSound;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** What the launch post's screen lets a player move, and who hears that the site was built or grew. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class LaunchPostGameTests {
    private static final String PLATFORM = SpaceElevatorBuildGameTests.PLATFORM, BATCH = "launch_post";

    private LaunchPostGameTests() {
    }

    /** A finished site asking for 10 iron, its screen open in front of {@code player}, who holds what {@code held} says. */
    private static SpaceElevatorMenu open(GameTestHelper helper, FakePlayer player, long team, ItemStack... held) {
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, player, team, new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron", 10));
        player.getInventory().clearContent();
        for (int i = 0; i < held.length; i++) {
            player.getInventory().setItem(i, held[i]);
        }
        Vec3 beside = Vec3.atCenterOf(elevator.getBlockPos());
        player.moveTo(beside.x, beside.y, beside.z);
        player.containerMenu = new SpaceElevatorMenu(1, player.getInventory(), elevator);
        return (SpaceElevatorMenu) player.containerMenu;
    }

    private static int slotOf(SpaceElevatorMenu menu, FakePlayer player, int inventoryIndex) {
        return menu.slots.stream().filter(slot -> slot.container == player.getInventory() && slot.getContainerSlot() == inventoryIndex).map(slot -> slot.index)
                .findFirst().orElseThrow();
    }

    private static int stored(SpaceElevatorMenu menu, Item item) {
        return menu.blockEntity.countItems(item);
    }

    private static void close(GameTestHelper helper, FakePlayer player, SpaceElevatorMenu menu) {
        player.containerMenu = player.inventoryMenu;
        SpaceElevatorBuildGameTests.forget(helper, menu.blockEntity);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void thePlacedBlockIsNamedLaunchPostAndItsItemSpaceElevator(GameTestHelper helper) {
        Component block = ModBlocks.SPACE_ELEVATOR.get().getName(), item = new ItemStack(ModBlocks.SPACE_ELEVATOR.get()).getHoverName();

        helper.assertTrue(block.equals(Component.translatable("gui.arffornia.space_elevator.title")), "the block is the launch post, got " + block);
        helper.assertTrue(item.equals(Component.translatable("block.arffornia.space_elevator")), "the item keeps its name, got " + item);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aClickOnAWantedStackDeliversWhatIsAskedAndLeavesTheRest(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team, new ItemStack(Items.IRON_INGOT, 64));

        menu.clicked(slotOf(menu, player, 0), 0, ClickType.PICKUP, player);

        helper.assertTrue(stored(menu, Items.IRON_INGOT) == 10 && player.getInventory().countItem(Items.IRON_INGOT) == 54,
                "10 of 64 go in, got " + stored(menu, Items.IRON_INGOT) + " in and " + player.getInventory().countItem(Items.IRON_INGOT) + " left");
        helper.assertTrue(menu.getCarried().isEmpty(), "nothing stays on the cursor");
        close(helper, player, menu);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aClickOnAnythingElseStillPicksItUp(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team, new ItemStack(Items.STICK, 5));

        menu.clicked(slotOf(menu, player, 0), 0, ClickType.PICKUP, player);

        helper.assertTrue(menu.getCarried().is(Items.STICK) && stored(menu, Items.STICK) == 0, "the sticks are in hand, got " + menu.getCarried());
        close(helper, player, menu);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void depositAllTakesOnlyWhatTheQuayWaitsFor(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team, new ItemStack(Items.STICK, 5), new ItemStack(Items.IRON_INGOT, 6), new ItemStack(Items.IRON_INGOT, 6));

        boolean isMoved = menu.clickMenuButton(player, SpaceElevatorMenu.DEPOSIT_ALL);

        helper.assertTrue(isMoved && stored(menu, Items.IRON_INGOT) == 10 && player.getInventory().countItem(Items.IRON_INGOT) == 2, "10 of the 12 ingots go in");
        helper.assertTrue(player.getInventory().countItem(Items.STICK) == 5, "the sticks stay");
        close(helper, player, menu);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void whatLandsOnTheQuayIsHeardByWhoeverStandsThere(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team, new ItemStack(Items.IRON_INGOT, 6));
        ServerPlayer near = TeamGoalGameTests.join(helper, GameTestIds.next()), far = TeamGoalGameTests.join(helper, GameTestIds.next());
        Vec3 post = Vec3.atCenterOf(menu.blockEntity.getBlockPos());
        near.moveTo(post.add(20, 0, 0));
        far.moveTo(post.add(60, 0, 0));

        menu.clickMenuButton(player, SpaceElevatorMenu.DEPOSIT_ALL);
        boolean nearHears = hearsTheClunk(near), farHears = hearsTheClunk(far);

        near.server.getPlayerList().remove(near);
        far.server.getPlayerList().remove(far);
        helper.assertTrue(nearHears && !farHears, "20 blocks away: " + nearHears + ", 60 blocks away: " + farHears);
        close(helper, player, menu);
    }

    private static boolean hearsTheClunk(ServerPlayer player) {
        return ClientPackets.vanillaSentTo(player, ClientboundSoundPacket.class)
                .anyMatch(packet -> packet.getSound().value() == ModSounds.get(ArfSound.DELIVERY_CLUNK) && packet.getSource() == SoundSource.BLOCKS);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void takingLeftoversBackNeverTakesWhatIsAsked(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team);
        menu.blockEntity.itemHandler.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 7));
        menu.blockEntity.itemHandler.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 25));

        boolean hadSurplus = menu.hasSurplus();
        menu.clickMenuButton(player, SpaceElevatorMenu.TAKE_BACK);

        helper.assertTrue(hadSurplus && !menu.hasSurplus(), "the surplus is seen, then gone");
        helper.assertTrue(stored(menu, Items.IRON_INGOT) == 10 && stored(menu, Items.GOLD_INGOT) == 0, "the 10 asked stay, got " + stored(menu, Items.IRON_INGOT));
        helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 15 && player.getInventory().countItem(Items.GOLD_INGOT) == 7, "the rest comes back");
        close(helper, player, menu);
    }

    /** A full inventory must neither lose nor double the leftovers. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void leftoversWithoutRoomStayOnTheQuay(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team);
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            player.getInventory().items.set(i, new ItemStack(Items.STICK, 64));
        }
        player.getInventory().items.set(3, new ItemStack(Items.GOLD_INGOT, 60));
        menu.blockEntity.itemHandler.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 7));

        menu.clickMenuButton(player, SpaceElevatorMenu.TAKE_BACK);

        helper.assertTrue(player.getInventory().countItem(Items.GOLD_INGOT) == 64 && stored(menu, Items.GOLD_INGOT) == 3,
                "4 fit and 3 stay, got " + player.getInventory().countItem(Items.GOLD_INGOT) + " and " + stored(menu, Items.GOLD_INGOT));
        close(helper, player, menu);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void whatIsOnTheQuayCannotBeTakenThroughTheScreen(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team);
        menu.blockEntity.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));

        for (ClickType type : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW)) {
            menu.clicked(0, 0, type, player);
        }

        helper.assertTrue(stored(menu, Items.IRON_INGOT) == 10 && menu.getCarried().isEmpty() && player.getInventory().countItem(Items.IRON_INGOT) == 0, "the ingots stay");
        close(helper, player, menu);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theScreenMovesNothingForAStrangerOrFromAfar(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorMenu menu = open(helper, player, team, new ItemStack(Items.IRON_INGOT, 64));
        Slot iron = menu.slots.get(slotOf(menu, player, 0));

        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) GameTestIds.next());
        menu.clickMenuButton(player, SpaceElevatorMenu.DEPOSIT_ALL);
        menu.clicked(iron.index, 0, ClickType.PICKUP, player);
        int byStranger = stored(menu, Items.IRON_INGOT);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, team);
        player.moveTo(player.getX() + 40, player.getY(), player.getZ());
        menu.clickMenuButton(player, SpaceElevatorMenu.DEPOSIT_ALL);
        menu.clicked(iron.index, 0, ClickType.QUICK_MOVE, player);

        helper.assertTrue(byStranger == 0, "a stranger puts nothing in, got " + byStranger);
        helper.assertTrue(stored(menu, Items.IRON_INGOT) == 0, "nor does a member 40 blocks away, got " + stored(menu, Items.IRON_INGOT));
        close(helper, player, menu);
    }

    private static long chatLines(ServerPlayer player) {
        return ClientPackets.vanillaSentTo(player, ClientboundSystemChatPacket.class)
                .filter(line -> line.content().getString().contains("space_elevator.built") || line.content().getString().contains("built your Space Elevator")).count();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBuildStepIsOneNoticeOnSiteAndOneChatLineForATeammateFarAway(GameTestHelper helper) {
        int team = GameTestIds.next();
        FakePlayer placer = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, placer);
        ServerPlayer near = TeamGoalGameTests.join(helper, team), far = TeamGoalGameTests.join(helper, team), stranger = TeamGoalGameTests.join(helper, GameTestIds.next());
        Vec3 site = Vec3.atCenterOf(elevator.getBlockPos());
        near.teleportTo(helper.getLevel(), site.x, site.y, site.z - 3, 0, 0);
        far.teleportTo(helper.getLevel(), site.x + 900, site.y, site.z, 0, 0);
        SpaceElevatorBuildGameTests.stock(elevator, ElevatorPhases.FOUNDATION);

        elevator.buildNextPhase(near);

        List<ClientboundSiteNoticePacket> seen = ClientPackets.sentTo(near, ClientboundSiteNoticePacket.class).toList();
        helper.assertTrue(seen.size() == 1 && seen.getFirst().phase() == ElevatorPhases.FOUNDATION, "one notice on site, got " + seen);
        helper.assertTrue(chatLines(near) == 0, "and no chat line on site, got " + chatLines(near));
        helper.assertTrue(ClientPackets.sentTo(far, ClientboundSiteNoticePacket.class).findAny().isEmpty() && chatLines(far) == 1, "one chat line far away, got " + chatLines(far));
        helper.assertTrue(ClientPackets.sentTo(stranger, ClientboundSiteNoticePacket.class).findAny().isEmpty() && chatLines(stranger) == 0, "nothing for another team");
        List.of(near, far, stranger).forEach(player -> player.server.getPlayerList().remove(player));
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }
}
