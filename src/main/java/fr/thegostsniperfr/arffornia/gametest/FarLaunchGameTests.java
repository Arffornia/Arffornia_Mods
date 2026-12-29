package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ClientboundFarLaunchPacket;
import fr.thegostsniperfr.arffornia.rocket.FarView;
import fr.thegostsniperfr.arffornia.rocket.LaunchNews;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.connection.ConnectionType;

import io.netty.buffer.Unpooled;

import java.util.List;

/** Who is told that a rocket leaves, wherever they are. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class FarLaunchGameTests {
    private static final String PLATFORM = SpaceElevatorBuildGameTests.PLATFORM, BATCH = "elevator_far_launch";

    private FarLaunchGameTests() {
    }

    private static SpaceElevatorBlockEntity readySite(GameTestHelper helper, FakePlayer player, long team) {
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, player, team, new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "iron_ingot", 1));
        ItemHandlerHelper.insertItemStacked(elevator.intake(), new ItemStack(Items.IRON_INGOT), false);
        return elevator;
    }

    /** Stands {@code blocks} east of the post, without loading what is there. */
    private static ServerPlayer standing(GameTestHelper helper, SpaceElevatorBlockEntity elevator, double blocks) {
        ServerPlayer player = TeamGoalGameTests.join(helper, GameTestIds.next());
        BlockPos post = elevator.getBlockPos();
        player.setPos(post.getX() + blocks, 80, post.getZ());
        return player;
    }

    private static ServerPlayer inDimension(GameTestHelper helper, SpaceElevatorBlockEntity elevator, ResourceKey<Level> dimension) {
        ServerPlayer player = TeamGoalGameTests.join(helper, GameTestIds.next());
        BlockPos post = elevator.getBlockPos();
        // Only an operator in creative mode gets into the plots without a tutorial.
        player.server.getPlayerList().getOps().add(new ServerOpListEntry(player.getGameProfile(), 4, false));
        player.setGameMode(GameType.CREATIVE);
        player.teleportTo(helper.getLevel().getServer().getLevel(dimension), post.getX(), 100, post.getZ(), 0, 0);
        player.server.getPlayerList().getOps().remove(player.getGameProfile());
        return player;
    }

    private static List<ClientboundFarLaunchPacket> told(ServerPlayer player) {
        List<ClientboundFarLaunchPacket> packets = ClientPackets.sentTo(player, ClientboundFarLaunchPacket.class).toList();
        player.server.getPlayerList().remove(player);
        return packets;
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aLaunchTellsEveryPlayerInRangeOnce(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer near = standing(helper, elevator, 20), far = standing(helper, elevator, FarView.RANGE - 1), beyond = standing(helper, elevator, FarView.RANGE + 2);

        elevator.launch(player);

        RocketShow show = elevator.pad().show();
        List<ClientboundFarLaunchPacket> toNear = told(near), toFar = told(far), toBeyond = told(beyond);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(toFar.size() == 1 && toFar.getFirst().post().equals(elevator.getBlockPos()) && toFar.getFirst().show().equals(show), "one packet with the flight, got " + toFar);
        helper.assertTrue(toNear.size() == 1, "the one beside the site may walk away: one packet, got " + toNear.size());
        helper.assertTrue(toBeyond.isEmpty(), "nothing out of range, got " + toBeyond);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aLaunchIsNotToldInAnotherDimension(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer inTheNether = inDimension(helper, elevator, Level.NETHER);
        boolean isPlaced = inTheNether.level().dimension() == Level.NETHER;

        elevator.launch(player);

        boolean hasLeft = elevator.pad().show() != null;
        List<ClientboundFarLaunchPacket> toNether = told(inTheNether);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(isPlaced && hasLeft, "the player is elsewhere and the rocket left");
        helper.assertTrue(toNether.isEmpty(), "they hear nothing of it, got " + toNether);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theRocketOfATutorialPlotIsToldToNobody(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer inAPlot = inDimension(helper, elevator, TutorialDimension.LEVEL);
        boolean isPlaced = TutorialDimension.isIn(inAPlot);

        LaunchNews.send(inAPlot.serverLevel(), elevator, RocketShow.at(RocketShow.Size.GOAL, 0, inAPlot.level().getGameTime()));

        List<ClientboundFarLaunchPacket> toPlot = told(inAPlot);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(isPlaced, "the player is beside the site of a plot");
        helper.assertTrue(toPlot.isEmpty(), "they hear nothing of it, got " + toPlot);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aSiteLoadedDuringAFlightDoesNotTellItAgain(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer far = standing(helper, elevator, 500);
        elevator.launch(player);

        SpaceElevatorBlockEntity loaded = new SpaceElevatorBlockEntity(elevator.getBlockPos(), elevator.getBlockState());
        loaded.setLevel(helper.getLevel());
        loaded.loadWithComponents(elevator.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        loaded.flightChanged();

        int packets = told(far).size();
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(loaded.pad().show() != null, "the flight was saved");
        helper.assertTrue(packets == 1, "one packet per launch, got " + packets);
        helper.succeed();
    }

    /** Far players would keep a held rocket in the sky for good: they hear of it when it flies again. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aFlightHeldByAnOperatorIsToldOnlyOnceItGoesOn(GameTestHelper helper) {
        long team = GameTestIds.next(), now = helper.getLevel().getGameTime();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer far = standing(helper, elevator, 500);

        elevator.pad().setShow(RocketShow.held(RocketShow.Size.GOAL, elevator.level(), 8));
        elevator.flightChanged();
        elevator.pad().setShow(RocketShow.at(RocketShow.Size.GOAL, elevator.level(), now));
        elevator.flightChanged();

        List<ClientboundFarLaunchPacket> toFar = told(far);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(toFar.size() == 1 && !toFar.getFirst().show().holding(), "one packet, once it goes on, got " + toFar);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPlayerOnTheirOwnIsNamedInTheNews(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer alone = TeamGoalGameTests.join(helper, (int) team);
        String name = alone.getGameProfile().getName();

        elevator.launch(player);

        List<ClientboundFarLaunchPacket> packets = told(alone);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(packets.size() == 1 && packets.getFirst().team().equals(name), "named " + name + ", got " + packets);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aSiteThatSaysTheSameFlightAgainTellsNobodyAgain(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer far = standing(helper, elevator, 500);

        elevator.launch(player);
        elevator.flightChanged();

        int packets = told(far).size();
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(packets == 1, "one packet per launch, got " + packets);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void thePacketCarriesTheFlightWhole(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = readySite(helper, player, team);
        ServerPlayer far = standing(helper, elevator, 500);
        elevator.launch(player);
        ClientboundFarLaunchPacket sent = told(far).getFirst();
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);

        ClientboundFarLaunchPacket.STREAM_CODEC.encode(buffer, sent);
        int bytes = buffer.readableBytes();
        ClientboundFarLaunchPacket read = ClientboundFarLaunchPacket.STREAM_CODEC.decode(buffer);

        helper.assertTrue(read.equals(sent), "the client reads what was sent, got " + read);
        helper.assertTrue(bytes < 200, "it is small, got " + bytes + " bytes");
        helper.succeed();
    }
}
