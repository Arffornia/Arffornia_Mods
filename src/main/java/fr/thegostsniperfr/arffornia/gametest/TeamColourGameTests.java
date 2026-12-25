package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.network.ServerboundTeamColourPacket;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The colour a team wears on its rocket: who may change it, what is refused, and that it is saved and seen by the others. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TeamColourGameTests {
    private static final String PLATFORM = SpaceElevatorBuildGameTests.PLATFORM, BATCH = "team_colour";

    private TeamColourGameTests() {
    }

    private static void open(FakePlayer player, SpaceElevatorBlockEntity elevator) {
        Vec3 beside = Vec3.atCenterOf(elevator.getBlockPos());
        player.moveTo(beside.x, beside.y, beside.z);
        player.containerMenu = new SpaceElevatorMenu(1, player.getInventory(), elevator);
    }

    private static TeamColour otherThan(TeamColour colour) {
        return colour == TeamColour.WHITE ? TeamColour.BLACK : TeamColour.WHITE;
    }

    private static boolean ask(FakePlayer player, SpaceElevatorBlockEntity elevator, int colour) {
        // Each request here stands for a click of its own, not for a burst.
        ServerPayloadChecks.forget(player.getUUID());
        return ServerboundTeamColourPacket.processOnServer(player, new ServerboundTeamColourPacket(elevator.getBlockPos(), colour));
    }

    private static void done(GameTestHelper helper, SpaceElevatorBlockEntity elevator, FakePlayer... players) {
        for (FakePlayer player : players) {
            player.containerMenu = player.inventoryMenu;
        }
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void anyMemberOfTheTeamChangesTheColour(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer builder = SpaceElevatorBuildGameTests.builder(helper, team), teammate = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, builder);
        TeamColour wanted = otherThan(elevator.colour());
        open(teammate, elevator);

        boolean isAccepted = ask(teammate, elevator, wanted.ordinal());

        helper.assertTrue(isAccepted && elevator.colour() == wanted, "painted " + wanted + ", got " + elevator.colour());
        done(helper, elevator, builder, teammate);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void anotherTeamCannotChangeTheColour(GameTestHelper helper) {
        FakePlayer builder = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next()), stranger = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, builder);
        TeamColour before = elevator.colour();
        open(stranger, elevator);

        boolean isAccepted = ask(stranger, elevator, otherThan(before).ordinal());

        helper.assertTrue(!isAccepted && elevator.colour() == before, "still " + before + ", got " + elevator.colour());
        done(helper, elevator, builder, stranger);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aColourIsRefusedFromAfarWithoutTheScreenOrOutsideTheList(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        TeamColour before = elevator.colour();
        int wanted = otherThan(before).ordinal();

        boolean withoutScreen = ask(player, elevator, wanted);
        open(player, elevator);
        boolean tooHigh = ask(player, elevator, TeamColour.values().length), negative = ask(player, elevator, -1);
        player.moveTo(player.getX() + ServerPayloadChecks.MAX_INTERACTION_DISTANCE + 2, player.getY(), player.getZ());
        boolean fromAfar = ask(player, elevator, wanted);

        helper.assertTrue(!withoutScreen, "refused without the screen");
        helper.assertTrue(!tooHigh && !negative, "refused outside the list");
        helper.assertTrue(!fromAfar, "refused from afar");
        helper.assertTrue(elevator.colour() == before, "still " + before + ", got " + elevator.colour());
        done(helper, elevator, player);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theColourIsSavedWithTheSite(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        TeamColour wanted = otherThan(elevator.colour());
        HolderLookup.Provider registries = helper.getLevel().registryAccess();

        elevator.paint(wanted);
        CompoundTag saved = elevator.saveWithoutMetadata(registries);
        SpaceElevatorBlockEntity again = new SpaceElevatorBlockEntity(elevator.getBlockPos(), elevator.getBlockState());
        again.loadWithComponents(saved, registries);

        helper.assertTrue(again.colour() == wanted, "loaded " + wanted + ", got " + again.colour());
        done(helper, elevator, player);
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPlayerNearbySeesTheNewColourAtOnce(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        ServerPlayer watcher = TeamGoalGameTests.join(helper, GameTestIds.next());
        TeamColour wanted = otherThan(elevator.colour());

        helper.startSequence()
                // A test player has no client to say that it got its first chunks, and would never be sent the others.
                .thenExecuteFor(20, () -> watcher.connection.chunkSender.onChunkBatchReceivedByClient(64))
                .thenExecute(() -> elevator.paint(wanted))
                .thenWaitUntil(() -> helper.assertTrue(ClientPackets.vanillaSentTo(watcher, ClientboundBlockEntityDataPacket.class)
                        .anyMatch(packet -> packet.getPos().equals(elevator.getBlockPos()) && wanted.getSerializedName().equals(packet.getTag().getString("colour"))), "the watcher is told"))
                .thenExecute(() -> {
                    watcher.server.getPlayerList().remove(watcher);
                    SpaceElevatorBuildGameTests.forget(helper, elevator);
                })
                .thenSucceed();
    }

    /** Alone in its batch: the sites of tests that run beside it wear colours too. */
    @GameTest(template = PLATFORM, batch = "team_colour_first")
    public static void aNewSiteStartsWithAColourNoOtherTeamWears(GameTestHelper helper) {
        long team = GameTestIds.next(), rival = GameTestIds.next();
        PlacedElevators placed = PlacedElevators.get(helper.getLevel().getServer());
        GlobalPos rivalSite = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(5000, 1, 5000)));
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        TeamColour first = placed.freeColour(team);
        placed.add(rival, rivalSite);
        placed.setColour(rivalSite, first);

        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        placed.remove(rivalSite);

        helper.assertTrue(elevator.colour() != first, "the rival already wears " + first);
        done(helper, elevator, player);
    }
}
