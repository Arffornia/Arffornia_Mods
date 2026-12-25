package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.network.ServerboundDeliverModulePacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import org.apache.commons.io.FileUtils;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static fr.thegostsniperfr.arffornia.gametest.SpaceElevatorBuildGameTests.PLATFORM;
import static fr.thegostsniperfr.arffornia.gametest.SpaceElevatorBuildGameTests.builder;
import static fr.thegostsniperfr.arffornia.gametest.SpaceElevatorBuildGameTests.forget;
import static fr.thegostsniperfr.arffornia.gametest.SpaceElevatorBuildGameTests.placed;
import static fr.thegostsniperfr.arffornia.gametest.SpaceElevatorBuildGameTests.stock;
import static fr.thegostsniperfr.arffornia.gametest.SpaceElevatorBuildGameTests.world;

/**
 * The Noyau port (spec 025) against a website that counts: what it takes, that each item counts once whatever fails,
 * and that the delivered module opens the next stage. The capsule port's limit is here too.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class NoyauPortGameTests {
    private static final String BATCH = "noyau_port";
    /** The test server ticks as fast as it can, while a delivery waits for real disk writes, retries and answers. */
    private static final int DISK_AND_NETWORK_TICKS = 200_000;
    private static final Item CORE = Items.HEART_OF_THE_SEA;
    private static final String CORE_ID = "minecraft:heart_of_the_sea";

    private NoyauPortGameTests() {
    }

    private static InMemoryProgressionBackend website() {
        return ProgressionBackends.fake();
    }

    /** A team at stage 1, 4 of 5 milestones done, whose module asks {@code count} cores; its Elevator is finished. */
    private static SpaceElevatorBlockEntity finishedElevator(GameTestHelper helper, FakePlayer player, long team, int count, double threshold) {
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);
        elevator.assumeBuilt(ElevatorPhases.LAST);
        website().setStage(team, 1, 4, 5, threshold, CORE_ID, count);
        Progressions.refreshProgression(helper.getLevel().getServer(), team);
        return elevator;
    }

    private static BlockPos port(GameTestHelper helper, SpaceElevatorBlockEntity elevator) {
        return elevator.itemPorts().getFirst();
    }

    private static Direction outward(SpaceElevatorBlockEntity elevator) {
        return elevator.portFront(elevator.itemPorts().getFirst()).orElseThrow();
    }

    private static IItemHandler handler(GameTestHelper helper, BlockPos port) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, port, Direction.NORTH);
    }

    private static int openStage(GameTestHelper helper, long team) {
        return Progressions.find(helper.getLevel().getServer(), team).orElseThrow().openStage();
    }

    private static int eventCount(long team) {
        return website().receivedEvents(team).stream().mapToInt(ArfforniaApiDtos.ProgressionEvent::count).sum();
    }

    private static String key(net.minecraft.network.chat.Component message) {
        return message.getContents() instanceof TranslatableContents contents ? contents.getKey() : message.getString();
    }

    /** The bar tells whether the module can be completed: cores waiting in the storage count, up to what is asked. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theScreensModuleCountsTheCoresInTheStorageWithoutDeliveringThem(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 0.8);
        SpaceElevatorMenu menu = new SpaceElevatorMenu(1, player.getInventory(), elevator);
        elevator.itemHandler.setStackInSlot(0, new ItemStack(CORE, 3));
        menu.showModule(elevator.noyauHandler().module().orElseThrow(), null);

        int three = menu.moduleWithStorage().part(CORE_ID).orElseThrow().delivered();
        elevator.itemHandler.setStackInSlot(1, new ItemStack(CORE, 9));
        int full = menu.moduleWithStorage().part(CORE_ID).orElseThrow().delivered();

        int delivered = menu.module().part(CORE_ID).orElseThrow().delivered();
        helper.assertTrue(three == 3 && full == 4 && delivered == 0, "Shown " + three + " then " + full + " of 4, delivered " + delivered);
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = DISK_AND_NETWORK_TICKS, batch = BATCH)
    public static void aHopperDeliversOnlyWhatTheModuleMissesAndTheNextStageOpens(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 0.8);
        Direction out = outward(elevator);
        BlockPos hopperPos = port(helper, elevator).relative(out);

        helper.runAfterDelay(2, () -> {
            helper.getLevel().setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, out.getOpposite()));
            HopperBlockEntity hopper = (HopperBlockEntity) helper.getLevel().getBlockEntity(hopperPos);
            hopper.setItem(0, new ItemStack(Items.DIRT, 5));
            hopper.setItem(1, new ItemStack(CORE, 10));
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(openStage(helper, team) == 2, "stage 2 opens in game, got " + openStage(helper, team));
            HopperBlockEntity hopper = (HopperBlockEntity) helper.getLevel().getBlockEntity(hopperPos);
            helper.assertTrue(website().moduleDelivered(team) == 4 && eventCount(team) == 4, "the website counts 4, got " + eventCount(team));
            helper.assertTrue(hopper.countItem(CORE) == 6 && hopper.countItem(Items.DIRT) == 5, "the rest stays in the hopper, got " + hopper.countItem(CORE));
            helper.assertTrue(elevator.noyau().isEmpty(), "nothing is left to send");
            forget(helper, elevator);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = DISK_AND_NETWORK_TICKS, batch = BATCH)
    public static void anAe2ExportBusDeliversOnlyWhatTheModuleMisses(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 0.8);
        BlockPos port = port(helper, elevator);

        helper.runAfterDelay(2, () -> NoyauAe2Scenarios.exportInto(helper.getLevel(), port, outward(elevator), CORE, 10));

        helper.succeedWhen(() -> {
            helper.assertTrue(openStage(helper, team) == 2, "stage 2 opens in game, got " + openStage(helper, team));
            long left = NoyauAe2Scenarios.stored(helper.getLevel(), port, outward(elevator), CORE);
            helper.assertTrue(website().moduleDelivered(team) == 4 && left == 6, "4 delivered, 6 kept in the network, got " + left);
            forget(helper, elevator);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = DISK_AND_NETWORK_TICKS, batch = BATCH)
    public static void aWebsiteOutageDelaysTheDeliveryAndCountsItOnce(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 0.8);
        website().setUnreachable(team, true);

        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> handler(helper, port(helper, elevator)).insertItem(0, new ItemStack(CORE, 3), false))
                .thenIdle(130)
                .thenExecute(() -> {
                    ItemStack left = handler(helper, port(helper, elevator)).insertItem(0, new ItemStack(CORE, 5), false);
                    helper.assertTrue(left.getCount() == 4, "during the outage the port still knows only 1 is missing, left " + left.getCount());
                    helper.assertTrue(website().moduleDelivered(team) == 0 && openStage(helper, team) == 1, "nothing counted yet");
                    website().setUnreachable(team, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(openStage(helper, team) == 2, "stage 2 opens after the outage"))
                .thenExecute(() -> {
                    helper.assertTrue(website().moduleDelivered(team) == 4 && eventCount(team) == 4, "counted once, got " + website().moduleDelivered(team));
                    forget(helper, elevator);
                })
                .thenSucceed();
    }

    /** The crash: the website counted, and the world comes back as the disk had it before the answer. */
    @GameTest(template = PLATFORM, timeoutTicks = DISK_AND_NETWORK_TICKS, batch = BATCH)
    public static void anElevatorReadBackFromBeforeTheAnswerSendsTheSameDeliveryWhichCountsOnce(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 8, 0.8);
        ServerLevel level = helper.getLevel();
        CompoundTag[] onDisk = new CompoundTag[1];
        List<Integer> writtenWhenSent = new CopyOnWriteArrayList<>();
        website().whenEventsLeave(team, () -> {
            writtenWhenSent.add(coresInRegionFile(level, elevator.getBlockPos()));
            // read now: once the answer is in, the game may save the settled chunk before the test looks
            if (onDisk[0] == null) {
                onDisk[0] = level.getChunkSource().chunkMap.read(new ChunkPos(elevator.getBlockPos())).join().orElseThrow().getList("block_entities", Tag.TAG_COMPOUND).stream()
                        .map(CompoundTag.class::cast).filter(tag -> new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z")).equals(elevator.getBlockPos()))
                        .findFirst().orElseThrow();
            }
        });

        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> handler(helper, port(helper, elevator)).insertItem(0, new ItemStack(CORE, 3), false))
                .thenWaitUntil(() -> helper.assertTrue(website().moduleDelivered(team) == 3, "the website counts 3"))
                .thenExecute(() -> helper.assertTrue(writtenWhenSent.getFirst() == 3, "the region file held the 3 cores when they were sent, got " + writtenWhenSent))
                .thenWaitUntil(() -> helper.assertTrue(elevator.noyau().isEmpty(), "the answer settles it"))
                .thenExecute(() -> {
                    elevator.loadWithComponents(onDisk[0], level.registryAccess());
                    elevator.onLoad();
                    helper.assertTrue(!elevator.noyau().isEmpty(), "the crash brings the delivery back");
                })
                .thenWaitUntil(() -> helper.assertTrue(elevator.noyau().isEmpty(), "sent again and settled"))
                .thenExecute(() -> {
                    helper.assertTrue(website().receivedEvents(team).size() == 2, "it was really sent twice, got " + website().receivedEvents(team).size());
                    helper.assertTrue(website().moduleDelivered(team) == 3, "and counted once, got " + website().moduleDelivered(team));
                    forget(helper, elevator);
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = DISK_AND_NETWORK_TICKS, batch = BATCH)
    public static void aDeliveryTheWebsiteRefusesComesBackToTheStorage(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 0.8);

        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    handler(helper, port(helper, elevator)).insertItem(0, new ItemStack(CORE, 3), false);
                    website().setStage(team, 1, 4, 5, 0.8, "minecraft:nether_star", 4);
                })
                .thenWaitUntil(() -> helper.assertTrue(elevator.countItems(CORE) == 3 && elevator.noyau().isEmpty(), "the cores come back, got " + elevator.countItems(CORE)))
                .thenExecute(() -> forget(helper, elevator))
                .thenSucceed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = DISK_AND_NETWORK_TICKS, batch = BATCH)
    public static void aPlayerFeedsThePortByHandAndLearnsWhyItRefuses(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 1.0);
        BlockPos port = port(helper, elevator);
        ItemStack held = new ItemStack(CORE, 6);

        helper.runAfterDelay(2, () -> {
            String wrongItem = key(elevator.noyauHandler().refusal(new ItemStack(Items.DIRT)));
            ItemInteractionResult used = helper.getLevel().getBlockState(port).useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(port), Direction.UP, port, false));
            String full = key(elevator.noyauHandler().refusal(held));

            helper.assertTrue(used.consumesAction() && held.getCount() == 2, "4 of the 6 cores are taken, left " + held.getCount());
            helper.assertTrue(wrongItem.equals("chat.arffornia.noyau.needs"), "another item: says what it takes, got " + wrongItem);
            helper.assertTrue(full.equals("chat.arffornia.noyau.milestones_left"), "full below the threshold: says milestones are left, got " + full);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(website().moduleDelivered(team) == 4, "the website counts 4");
            helper.assertTrue(player.getUUID().toString().replace("-", "").equals(website().receivedEvents(team).getFirst().actor()), "and knows who");
            helper.assertTrue(openStage(helper, team) == 1, "the stage waits for its milestones");
            forget(helper, elevator);
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aHalfFilledModuleSaysHowManyPartsAreMissing(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, builder(helper, team), team, 4, 1.0);

        helper.runAfterDelay(2, () -> {
            elevator.noyauHandler().insertItem(0, new ItemStack(CORE, 3), false);

            String needs = elevator.noyauHandler().refusal(ItemStack.EMPTY).getString();

            helper.assertTrue(needs.contains("needs: 1 "), "3 of 4 are in: 1 is missing, got " + needs);
            forget(helper, elevator);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPlayerOfAnotherTeamCannotFeedThePort(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 0.8);
        BlockPos port = port(helper, elevator);
        ItemStack held = new ItemStack(CORE, 6);

        helper.runAfterDelay(2, () -> {
            player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) GameTestIds.next());
            helper.getLevel().getBlockState(port).useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(port), Direction.UP, port, false));
            helper.assertTrue(held.getCount() == 6 && elevator.noyau().isEmpty(), "nothing is taken");
            forget(helper, elevator);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aQuayPortTakesOnlyWhatTheGoalStillMisses(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 4, 0.8);
        String goal = "gametest/capsule_" + team;
        elevator.setCachedMilestoneDetails(new ArfforniaApiDtos.MilestoneDetails((int) team, goal, "Goal", "", 1, 1, 0, List.of(),
                List.of(new ArfforniaApiDtos.MilestoneRequirement("minecraft:gold_ingot", "Gold", 100))));
        IItemHandler port = handler(helper, world(helper, elevator, ElevatorLayout.itemPorts(0).getFirst()));

        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), null, false, Set.of(), 1));
        int withoutGoal = left(port, Items.GOLD_INGOT, 64);
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), (int) team, false, Set.of(), 1, goal));
        int first = left(port, Items.GOLD_INGOT, 64);
        int second = left(port, Items.GOLD_INGOT, 64);
        int other = left(port, Items.DIRT, 64);

        helper.assertTrue(withoutGoal == 64, "without a goal it takes nothing, left " + withoutGoal);
        helper.assertTrue(first == 0 && second == 28 && elevator.countItems(Items.GOLD_INGOT) == 100, "100 are taken and no more, left " + first + " then " + second);
        helper.assertTrue(other == 64, "an item the goal does not ask for is refused, left " + other);
        forget(helper, elevator);
        helper.succeed();
    }

    /** The cores in the ledger of the Elevator at {@code pos} as the file holds them, past every write still queued. */
    private static int coresInRegionFile(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos);
        Path folder = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
        try {
            Path copy = Files.createTempDirectory("noyau-region");
            Path file = Files.copy(folder.resolve("r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca"), copy.resolve("r.0.0.mca"));
            try (RegionFile region = new RegionFile(new RegionStorageInfo("gametest", level.dimension(), "chunk"), file, copy, false);
                 DataInputStream data = region.getChunkDataInputStream(chunk)) {
                return data == null ? 0 : coresIn(NbtIo.read(data), pos);
            } finally {
                FileUtils.deleteDirectory(copy.toFile());
            }
        } catch (IOException e) {
            // Not written yet, or being written: the next look tells.
            return 0;
        }
    }

    private static int coresIn(CompoundTag chunk, BlockPos pos) {
        return chunk.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                .flatMap(tag -> tag.getList("noyau", Tag.TAG_COMPOUND).stream()).map(CompoundTag.class::cast)
                .mapToInt(batch -> batch.getCompound("delivery").getInt("count")).sum();
    }

    /** The website is down, so nothing is sent: only what the click itself wrote protects these cores. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void coresGivenByHandLeaveThePlayersFileAtOnce(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, builder(helper, team), team, 4, 0.8);
        ServerPlayer player = AccountResetGameTests.joined(helper, "giver" + team);
        BlockPos port = port(helper, elevator);
        player.moveTo(port.getX() + 0.5, port.getY() + 1, port.getZ() + 0.5);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, team);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CORE, 6));
        website().setUnreachable(team, true);

        helper.runAfterDelay(2, () -> {
            helper.getLevel().getBlockState(port).useItemOn(player.getMainHandItem(), helper.getLevel(), player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(port), Direction.UP, port, false));
        });
        helper.runAfterDelay(4, () -> {
            int inFile = coresInPlayerFile(server, player);
            server.getPlayerList().remove(player);
            int written = helper.getLevel().getChunkSource().chunkMap.read(new ChunkPos(elevator.getBlockPos())).join()
                    .map(chunk -> coresIn(chunk, elevator.getBlockPos())).orElse(0);
            helper.assertTrue(inFile == 2 && written == 4, "the player's file keeps 2 cores and the Elevator's chunk has 4, got " + inFile + " and " + written);
            website().setUnreachable(team, false);
            forget(helper, elevator);
            helper.succeed();
        });
    }

    private static int coresInPlayerFile(MinecraftServer server, ServerPlayer player) {
        try {
            return NbtIo.readCompressed(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID() + ".dat"), NbtAccounter.unlimitedHeap())
                    .getList("Inventory", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                    .filter(tag -> tag.getString("id").equals(CORE_ID)).mapToInt(tag -> tag.getInt("count")).sum();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theDeliverButtonTakesFromTheStorageThenTheInventoryAndOnlyFromTheOpenMenu(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, player, team, 8, 0.8);
        elevator.itemHandler.insertItem(0, new ItemStack(CORE, 5), false);
        player.getInventory().clearContent();
        player.getInventory().add(new ItemStack(CORE, 5));
        ServerboundDeliverModulePacket packet = new ServerboundDeliverModulePacket(elevator.getBlockPos());

        boolean withoutMenu = ServerboundDeliverModulePacket.processOnServer(player, packet);
        int takenWithoutMenu = 10 - elevator.countItems(CORE) - player.getInventory().countItem(CORE);
        player.containerMenu = new SpaceElevatorMenu(1, player.getInventory(), elevator);
        ServerPayloadChecks.forget(player.getUUID());
        boolean withMenu = ServerboundDeliverModulePacket.processOnServer(player, packet);
        boolean rightAfter = ServerboundDeliverModulePacket.processOnServer(player, packet);

        helper.assertTrue(!withoutMenu && takenWithoutMenu == 0, "refused without the open menu, took " + takenWithoutMenu);
        helper.assertFalse(rightAfter, "a second request at once is refused");
        helper.assertTrue(withMenu && elevator.countItems(CORE) == 0 && player.getInventory().countItem(CORE) == 2,
                "5 from the storage and 3 from the inventory, left " + elevator.countItems(CORE) + " and " + player.getInventory().countItem(CORE));
        forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void theCapsulePortReadsTheGoalFromTheModelUntilSomeoneOpensTheElevator(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = finishedElevator(helper, builder(helper, team), team, 4, 0.8);
        String goal = "gametest/model_goal_" + team;
        ProgressionModel before = ProgressionModels.current(server);
        ProgressionModels.apply(server, new ProgressionModel(before.version(), before.etag(),
                Map.of(goal, new ProgressionModel.Rule(1, List.of(), Map.of("en", "Goal"), "", Map.of("minecraft:gold_ingot", 10), List.of()))));
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), (int) team, false, Set.of(), 1, goal));

        int left = left(handler(helper, world(helper, elevator, ElevatorLayout.itemPorts(0).getFirst())), Items.GOLD_INGOT, 64);

        ProgressionModels.apply(server, before);
        helper.assertTrue(left == 54, "10 are taken, left " + left);
        forget(helper, elevator);
        helper.succeed();
    }

    /** A pipe laid before the Elevator is raised must find the port once it stands. */
    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPipeAlreadyThereFindsThePortOnceTheElevatorIsBuilt(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = builder(helper, team);
        SpaceElevatorBlockEntity elevator = placed(helper, player);
        BlockCapabilityCache<IItemHandler, Direction> pipe = BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, helper.getLevel(),
                world(helper, elevator, ElevatorLayout.itemPorts(0).getFirst()), Direction.NORTH);
        boolean absentBefore = pipe.getCapability() == null;
        stock(elevator, ElevatorPhases.FOUNDATION);
        elevator.buildNextPhase(player);

        helper.assertTrue(absentBefore && pipe.getCapability() != null, "the port is seen once built");
        forget(helper, elevator);
        helper.succeed();
    }

    private static int left(IItemHandler port, Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        for (int slot = 0; slot < port.getSlots() && !stack.isEmpty(); slot++) {
            stack = port.insertItem(slot, stack, false);
        }
        return stack.getCount();
    }
}
