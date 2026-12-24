package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.crate.StageKeys;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** What a launch does to those around the post, and how much it says. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class LaunchEffectsGameTests {
    private static final String PLATFORM = SpaceElevatorBuildGameTests.PLATFORM;

    private LaunchEffectsGameTests() {
    }

    /** The blocks of the site as built so far: {@code assumeBuilt} only records the phase. */
    private static void raise(GameTestHelper helper, SpaceElevatorBlockEntity elevator, int phase) {
        ElevatorLayout.upTo(elevator.level(), phase).stream().filter(ElevatorLayout.Cell::isPart).forEach(cell -> helper.getLevel()
                .setBlock(SpaceElevatorBuildGameTests.world(helper, elevator, cell.local()), SpaceElevatorPartBlock.of(cell, elevator.facing()), Block.UPDATE_CLIENTS));
    }

    /** Villagers wherever one can stand within reach of the post: fake players cannot be hurt. */
    private static List<Villager> around(GameTestHelper helper, SpaceElevatorBlockEntity elevator) {
        ServerLevel level = helper.getLevel();
        BlockPos post = elevator.getBlockPos();
        List<Villager> villagers = BlockPos.betweenClosedStream(post.offset(-4, 0, -4), post.offset(4, 3, 4)).map(BlockPos::immutable).filter(pos -> !pos.equals(post) && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()).map(pos -> {
            Villager villager = EntityType.VILLAGER.create(level);
            villager.setNoAi(true);
            villager.moveTo(Vec3.atBottomCenterOf(pos));
            return villager;
        }).filter(level::noCollision).toList();
        villagers.forEach(level::addFreshEntity);
        return villagers;
    }

    private static void launchesWithoutHurting(GameTestHelper helper, int phase) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, player, team, new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron", 1));
        elevator.assumeBuilt(phase);
        raise(helper, elevator, phase);
        elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        List<Villager> villagers = around(helper, elevator);
        List<Vec3> stood = villagers.stream().map(Villager::position).toList();

        boolean isDelivered = elevator.launch(player) != null;

        helper.runAfterDelay(70, () -> {
            helper.assertTrue(isDelivered, "the goal is handed in");
            helper.assertTrue(villagers.size() > 8, "people stand around the post, got " + villagers.size());
            for (int i = 0; i < villagers.size(); i++) {
                Villager villager = villagers.get(i);
                helper.assertTrue(villager.getHealth() == villager.getMaxHealth(), "nobody is hurt, villager " + i + " has " + villager.getHealth() + " of " + villager.getMaxHealth());
                helper.assertTrue(villager.position().distanceTo(stood.get(i)) < 0.01 && villager.getDeltaMovement().horizontalDistance() < 0.01, "nor pushed, villager " + i);
            }
            villagers.forEach(Villager::discard);
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.succeed();
        });
    }

    /** Several times: which way a firework leaves the post is random. */
    @GameTest(template = PLATFORM, batch = "launch_effects", attempts = 8, requiredSuccesses = 8)
    public static void deliveringBeforeTheRocketStandsHurtsNobodyAtThePost(GameTestHelper helper) {
        launchesWithoutHurting(helper, ElevatorPhases.FOUNDATION);
    }

    @GameTest(template = PLATFORM, batch = "launch_effects")
    public static void aLaunchHurtsNobodyAtThePost(GameTestHelper helper) {
        launchesWithoutHurting(helper, ElevatorPhases.LAST);
    }

    static List<String> chat(ServerPlayer player) {
        return ClientPackets.vanillaSentTo(player, ClientboundSystemChatPacket.class).filter(line -> !line.overlay()).map(ClientboundSystemChatPacket::content).map(Component::getString).toList();
    }

    private static List<String> since(ServerPlayer player, int before) {
        List<String> all = chat(player);
        return all.subList(before, all.size());
    }

    private static void launchIsOneLine(GameTestHelper helper, boolean isBehindAnother) {
        int team = GameTestIds.next();
        FakePlayer builder = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.withGoal(helper, builder, team, new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron", 1));
        elevator.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        if (isBehindAnother) {
            elevator.pad().setShow(RocketShow.at(RocketShow.Size.ORDINARY, 0, helper.getLevel().getGameTime() - 200));
        }
        ServerPlayer near = TeamGoalGameTests.join(helper, team), far = TeamGoalGameTests.join(helper, team);
        Vec3 site = Vec3.atCenterOf(elevator.getBlockPos());
        near.teleportTo(helper.getLevel(), site.x, site.y, site.z - 3, 0, 0);
        far.teleportTo(helper.getLevel(), site.x + 900, site.y, site.z, 0, 0);
        int nearBefore = chat(near).size(), farBefore = chat(far).size();

        elevator.launch(near);
        StageKeys.stagesCompleted(helper.getLevel().getServer(), team, 1, 2);

        List<String> toNear = since(near, nearBefore), toFar = since(far, farBefore);
        List.of(near, far).forEach(player -> player.server.getPlayerList().remove(player));
        elevator.pad().setShow(null);
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.assertTrue(toNear.size() == 1, "one line for who launches, got " + toNear);
        helper.assertTrue(toFar.size() == 1, "one line for a teammate far away, got " + toFar);
        helper.assertTrue(toFar.getFirst().contains("rocket"), "which says what the rocket does, got " + toFar);
        helper.succeed();
    }

    /** Alone in its batch: goals completed by other tests are told to every player online. */
    @GameTest(template = PLATFORM, batch = "launch_chat")
    public static void aLaunchThatOpensAStageIsOneChatLine(GameTestHelper helper) {
        launchIsOneLine(helper, false);
    }

    @GameTest(template = PLATFORM, batch = "launch_chat_queued")
    public static void aLaunchBehindAnotherFlightIsOneChatLine(GameTestHelper helper) {
        launchIsOneLine(helper, true);
    }
}
