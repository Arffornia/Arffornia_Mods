package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModDataComponents;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.accelerator.AcceleratorLinks;
import fr.thegostsniperfr.arffornia.machine.accelerator.AcceleratorRings;
import fr.thegostsniperfr.arffornia.machine.accelerator.DetectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.LinkOutcome;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.LinkResult;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlock;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonConfig;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Problem;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Pylon;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.RingState;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Segment;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.SegmentCheck;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStats;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Particle Accelerator's ring (spec 022, items 5 and 6) on a 72x8x40 flat platform: an Injector whose beam runs at
 * y = 2, pylons whose heads stand at y = 2 (their base replaces the floor). The reference ring is an octagon of eight
 * Mk1 pylons with 45 degree corners around the Injector, 55 blocks long.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class AcceleratorRingGameTests {
    private static final String PLATFORM = "platform_ring";
    private static final AtomicInteger IDS = new AtomicInteger(70_000);
    private static final int BEAM_Y = 2;
    private static final BlockPos INJECTOR = new BlockPos(20, BEAM_Y, 4);
    private static final String[][] INJECTOR_LAYERS = {
            {"CCC", "CCC", "CCC"},
            {"CKC", "ICE", "CCC"},
            {"CCC", "CCC", "CCC"},
    };
    private static final String[][] DETECTOR_LAYERS = {
            {"CCCCC", "CCCCC", "CCCCC", "CCCCC", "CCCCC"},
            {"CCCCC", "C   C", "C   C", "C   C", "CCCCC"},
            {"CC CC", "C   C", "O K E", "C   C", "CC CC"},
            {"CCCCC", "C   C", "C   C", "C   C", "CCCCC"},
            {"CCCCC", "CCCCC", "CCCCC", "CCCCC", "CCCCC"},
    };
    private static final int[][] OCTAGON = {{24, 4}, {28, 8}, {28, 16}, {24, 20}, {16, 20}, {12, 16}, {12, 8}, {16, 4}};

    private AcceleratorRingGameTests() {
    }

    // ---- fixtures --------------------------------------------------------------------------------------------------

    private static FakePlayer player(GameTestHelper helper, int stage) {
        int id = IDS.getAndIncrement();
        ProgressionBackends.fake().createProgression(id);
        ProgressionSnapshot snapshot = new ProgressionSnapshot(id, Set.of(), null, false);
        for (int open = 1; open <= stage; open++) {
            snapshot = snapshot.withOpenStage(open);
        }
        Progressions.store(helper.getLevel().getServer(), snapshot);
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "ring" + id));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WRENCH.get()));
        Vec3 centre = Vec3.atCenterOf(helper.absolutePos(INJECTOR.south(8)));
        player.moveTo(centre.x, centre.y, centre.z);
        return player;
    }

    private static Block injectorBlock(char key) {
        return switch (key) {
            case 'C' -> ModBlocks.MACHINE_CASING.get();
            case 'K' -> ModBlocks.INJECTOR_CONTROLLER.get();
            case 'I' -> ModBlocks.ITEM_INPUT_PORT.get();
            case 'E' -> ModBlocks.ENERGY_INPUT_PORT.get();
            default -> throw new IllegalArgumentException("unknown key " + key);
        };
    }

    /** Builds an Injector whose controller is at {@code controller}, front facing north, and forms it for {@code player}. */
    private static InjectorBlockEntity injector(GameTestHelper helper, BlockPos controller, FakePlayer player) {
        for (int y = 0; y < 3; y++) {
            for (int z = 0; z < 3; z++) {
                for (int x = 0; x < 3; x++) {
                    helper.setBlock(controller.offset(x - 1, y - 1, z), injectorBlock(INJECTOR_LAYERS[y][z].charAt(x)));
                }
            }
        }
        Multiblocks.Result result = Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(controller), player).orElseThrow();
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The Injector should form, got " + result);
        return (InjectorBlockEntity) helper.getBlockEntity(controller);
    }

    private static InjectorBlockEntity injector(GameTestHelper helper, FakePlayer player) {
        return injector(helper, INJECTOR, player);
    }

    /** Places a pylon whose head is at ({@code x}, {@code headY}, {@code z}) for {@code player}'s progression; returns the head. */
    private static BlockPos pylon(GameTestHelper helper, Block tier, int x, int headY, int z, FakePlayer player) {
        BlockPos head = new BlockPos(x, headY, z);
        helper.setBlock(head.below(2), tier.defaultBlockState().setValue(PylonBlock.PART, PylonBlock.Part.BASE));
        helper.setBlock(head.below(), tier.defaultBlockState().setValue(PylonBlock.PART, PylonBlock.Part.MAST));
        helper.setBlock(head, tier.defaultBlockState().setValue(PylonBlock.PART, PylonBlock.Part.HEAD));
        ((PylonBlockEntity) helper.getBlockEntity(head)).linkToProgression(player.getData(ModAttachments.ACTIVE_PROGRESSION));
        return head;
    }

    private static BlockPos pylon(GameTestHelper helper, Block tier, int x, int z, FakePlayer player) {
        return pylon(helper, tier, x, BEAM_Y, z, player);
    }

    private static LinkOutcome link(GameTestHelper helper, InjectorBlockEntity injector, BlockPos from, BlockPos to) {
        return injector.link(helper.getLevel(), helper.absolutePos(from), helper.absolutePos(to));
    }

    private static List<BlockPos> octagon(GameTestHelper helper, FakePlayer player) {
        List<BlockPos> heads = new ArrayList<>();
        for (int[] corner : OCTAGON) {
            heads.add(pylon(helper, ModBlocks.PYLON_MK1.get(), corner[0], corner[1], player));
        }
        return heads;
    }

    /** Links the Injector, then each head in turn, then the Injector again. */
    private static LinkOutcome closeRing(GameTestHelper helper, InjectorBlockEntity injector, List<BlockPos> heads) {
        BlockPos from = INJECTOR;
        for (BlockPos head : heads) {
            LinkOutcome outcome = link(helper, injector, from, head);
            helper.assertTrue(outcome.result() == LinkResult.LINKED, "Linking " + head + " should work, got " + outcome);
            from = head;
        }
        return link(helper, injector, from, INJECTOR);
    }

    private static void useWrench(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        UseOnContext context = new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, player.getMainHandItem(),
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        player.getMainHandItem().onItemUseFirst(context);
    }

    private static void assertRefused(GameTestHelper helper, LinkOutcome outcome, Problem expected) {
        helper.assertTrue(outcome.result() == LinkResult.REFUSED && outcome.issue() != null && outcome.issue().problem() == expected,
                "Expected a refusal for " + expected + ", got " + outcome);
    }

    private static boolean hasProblem(RingState state, Problem problem) {
        return state.issues().stream().anyMatch(issue -> issue.problem() == problem);
    }

    // ---- linking with the Wrench -----------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void wrenchOnTheInjectorThenEachPylonThenTheInjectorClosesAValidRing(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);

        useWrench(helper, player, INJECTOR);
        for (BlockPos head : heads) {
            useWrench(helper, player, head.below(2));
        }
        useWrench(helper, player, INJECTOR.east());

        RingState state = injector.ringState();
        helper.assertTrue(state.valid(), "The octagon of Mk1 pylons should be a valid ring, problems: " + state.issues());
        helper.assertTrue(state.pylons() == 8 && Math.round(state.length()) == 55, "Expected 8 pylons and 55 blocks, got " + state);
        helper.assertTrue(player.getMainHandItem().get(ModDataComponents.WRENCH_LINK.get()) == null, "Closing the ring ends link mode");
        for (BlockPos head : heads) {
            PylonBlockEntity pylon = (PylonBlockEntity) helper.getBlockEntity(head);
            helper.assertTrue(pylon.servesRing(helper.absolutePos(INJECTOR), injector.ringId()), "Pylon " + head + " should know its ring");
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void guideBeamOfEveryLinkedSegmentIsSentToTheClient(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        link(helper, injector, INJECTOR, heads.get(0));
        link(helper, injector, heads.get(0), heads.get(1));

        CompoundTag update = injector.getUpdateTag(helper.getLevel().registryAccess());
        InjectorBlockEntity client = new InjectorBlockEntity(injector.getBlockPos(), injector.getBlockState());
        client.loadWithComponents(update, helper.getLevel().registryAccess());

        helper.assertTrue(client.guides().size() == 2 && client.guides().stream().allMatch(InjectorBlockEntity.GuideView::valid),
                "The client should draw two white guides, got " + client.guides());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void refusedLinkShowsARedGuideAndTheReason(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos far = pylon(helper, ModBlocks.PYLON_MK1.get(), 45, 4, player);

        useWrench(helper, player, INJECTOR);
        useWrench(helper, player, far);

        InjectorBlockEntity client = new InjectorBlockEntity(injector.getBlockPos(), injector.getBlockState());
        client.loadWithComponents(injector.getUpdateTag(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        InjectorBlockEntity.GuideView red = client.refusedGuide(helper.getLevel().getGameTime());
        helper.assertTrue(red != null && !red.valid() && red.to().equals(helper.absolutePos(far)), "A refused link should be drawn in red, got " + red);
        helper.assertTrue(injector.pylons().isEmpty(), "A refused pylon must not join the ring");
        helper.assertTrue(helper.absolutePos(INJECTOR).equals(player.getMainHandItem().get(ModDataComponents.WRENCH_LINK.get()).pos()),
                "Link mode stays on the Injector after a refusal");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void wrenchOnAPylonOfTheRingThenANewPylonReroutesTheRingInOneStep(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);
        BlockPos outward = pylon(helper, ModBlocks.PYLON_MK2.get(), 30, 12, player);

        useWrench(helper, player, heads.get(1));
        useWrench(helper, player, outward);

        RingState state = injector.ringState();
        helper.assertTrue(injector.pylons().size() == 9 && injector.pylons().get(2).equals(helper.absolutePos(outward)),
                "The new pylon should sit between the second and the third, got " + injector.pylons());
        helper.assertTrue(state.valid() && state.closed(), "A re-route keeps the ring closed and valid, problems: " + state.issues());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void rerouteThatWouldBreakARuleChangesNothing(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);
        BlockPos outward = pylon(helper, ModBlocks.PYLON_MK1.get(), 30, 12, player);
        int generation = injector.generation();

        LinkOutcome outcome = link(helper, injector, heads.get(1), outward);

        assertRefused(helper, outcome, Problem.BEND_TOO_SHARP);
        helper.assertTrue(injector.pylons().size() == 8 && injector.ringState().valid(), "The ring must be left as it was");
        helper.assertTrue(injector.generation() == generation, "A refused link changes no generation");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void wrenchOnTwoNeighboursOfALinkedSegmentUnlinksIt(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);

        LinkOutcome outcome = link(helper, injector, heads.get(3), heads.get(2));

        helper.assertTrue(outcome.result() == LinkResult.UNLINKED, "Expected UNLINKED, got " + outcome);
        helper.assertTrue(!injector.ringState().closed() && hasProblem(injector.ringState(), Problem.NOT_CLOSED), "The ring should be open");
        helper.assertTrue(link(helper, injector, heads.get(2), heads.get(3)).result() == LinkResult.CLOSED, "Linking it again closes the ring");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void pylonCannotJoinTwoRings(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity first = injector(helper, player);
        BlockPos secondController = new BlockPos(50, BEAM_Y, 4);
        InjectorBlockEntity second = injector(helper, secondController, player);
        BlockPos shared = pylon(helper, ModBlocks.PYLON_MK1.get(), 36, 4, player);

        LinkOutcome toFirst = link(helper, first, INJECTOR, shared);
        LinkOutcome toSecond = second.link(helper.getLevel(), helper.absolutePos(secondController), helper.absolutePos(shared));

        helper.assertTrue(toFirst.result() == LinkResult.LINKED, "The first Injector should take the pylon, got " + toFirst);
        assertRefused(helper, toSecond, Problem.IN_ANOTHER_RING);
        helper.assertTrue(second.pylons().isEmpty(), "The second ring must not list the pylon");
        helper.assertTrue(AcceleratorRings.get(helper.getLevel()).ownerOf(helper.absolutePos(shared)).orElseThrow()
                .equals(helper.absolutePos(INJECTOR)), "The index should name the first Injector");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void pylonOfAnotherTeamCannotBeLinked(GameTestHelper helper) {
        FakePlayer owner = player(helper, 8);
        FakePlayer stranger = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, owner);
        BlockPos theirs = pylon(helper, ModBlocks.PYLON_MK1.get(), 28, 4, stranger);

        assertRefused(helper, link(helper, injector, INJECTOR, theirs), Problem.NOT_YOURS);
        helper.succeed();
    }

    // ---- ring rules, one GameTest each -----------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void ringIsOnlyValidOnceClosed(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        BlockPos from = INJECTOR;
        for (BlockPos head : heads) {
            link(helper, injector, from, head);
            from = head;
        }

        helper.assertTrue(!injector.ringState().valid() && hasProblem(injector.ringState(), Problem.NOT_CLOSED), "An open ring is not valid");
        helper.assertTrue(link(helper, injector, from, INJECTOR).result() == LinkResult.CLOSED, "The last link closes it");
        helper.assertTrue(injector.ringState().valid(), "The closed ring is valid, problems: " + injector.ringState().issues());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void segmentOfTwentyFourBlocksLinksAndTwentyFiveIsRefused(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos atCap = pylon(helper, ModBlocks.PYLON_MK1.get(), 20 + 24, 4, player);
        BlockPos pastCap = pylon(helper, ModBlocks.PYLON_MK1.get(), 20 - 25, 4, player);

        assertRefused(helper, link(helper, injector, INJECTOR, pastCap), Problem.TOO_LONG);
        helper.assertTrue(link(helper, injector, INJECTOR, atCap).result() == LinkResult.LINKED, "24 blocks is within the cap");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void segmentOfFourBlocksLinksAndThreeIsRefused(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos four = pylon(helper, ModBlocks.PYLON_MK1.get(), 24, 4, player);
        BlockPos three = pylon(helper, ModBlocks.PYLON_MK1.get(), 17, 4, player);

        assertRefused(helper, link(helper, injector, INJECTOR, three), Problem.TOO_SHORT);
        helper.assertTrue(link(helper, injector, INJECTOR, four).result() == LinkResult.LINKED, "4 blocks is the shortest segment");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void segmentThroughASolidBlockIsRefusedButATorchLetsTheBeamPass(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos east = pylon(helper, ModBlocks.PYLON_MK1.get(), 30, 4, player);
        BlockPos west = pylon(helper, ModBlocks.PYLON_MK1.get(), 10, 4, player);
        helper.setBlock(new BlockPos(26, BEAM_Y, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(14, 1, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(14, BEAM_Y, 4), Blocks.TORCH);

        LinkOutcome blocked = link(helper, injector, INJECTOR, east);
        LinkOutcome torch = link(helper, injector, INJECTOR, west);

        assertRefused(helper, blocked, Problem.BLOCKED);
        helper.assertTrue(blocked.issue().at().equals(helper.absolutePos(new BlockPos(26, BEAM_Y, 4))), "The reason names the block in the way");
        helper.assertTrue(torch.result() == LinkResult.LINKED, "A torch has no collision and lets the beam through, got " + torch);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void blockPlacedOnALinkedSegmentBreaksTheRingUntilRemoved(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);
        BlockPos onTheLine = new BlockPos(28, BEAM_Y, 12);

        helper.setBlock(onTheLine, Blocks.IRON_BLOCK);

        helper.runAfterDelay(2, () -> {
            helper.assertTrue(hasProblem(injector.ringState(), Problem.BLOCKED), "The blocked segment should be found on the next tick, got "
                    + injector.ringState().issues());
            helper.setBlock(onTheLine, Blocks.AIR);
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(injector.ringState().valid(), "Clearing the line makes the ring valid again: " + injector.ringState().issues());
                helper.succeed();
            });
        });
    }

    @GameTest(template = PLATFORM)
    public static void pylonTwoBlocksOffTheBeamLinksAndThreeIsRefused(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos twoUp = pylon(helper, ModBlocks.PYLON_MK1.get(), 30, BEAM_Y + 2, 4, player);
        BlockPos threeUp = pylon(helper, ModBlocks.PYLON_MK1.get(), 10, BEAM_Y + 3, 4, player);

        assertRefused(helper, link(helper, injector, INJECTOR, threeUp), Problem.NOT_LEVEL);
        helper.assertTrue(link(helper, injector, INJECTOR, twoUp).result() == LinkResult.LINKED, "Two blocks off the beam is allowed");
        helper.succeed();
    }

    /** The beam leaves the Injector east to a pylon 6 blocks away, then turns by the angle of ({@code dx}, {@code dz}). */
    private static LinkOutcome bendAt(GameTestHelper helper, Block tier, int dx, int dz) {
        FakePlayer player = player(helper, 10);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos corner = pylon(helper, tier, 26, 4, player);
        BlockPos next = pylon(helper, ModBlocks.PYLON_MK3.get(), 26 + dx, 4 + dz, player);
        helper.assertTrue(link(helper, injector, INJECTOR, corner).result() == LinkResult.LINKED, "fixture: first segment");
        return link(helper, injector, corner, next);
    }

    @GameTest(template = PLATFORM)
    public static void mk1PylonBendsFortyFiveDegrees(GameTestHelper helper) {
        helper.assertTrue(bendAt(helper, ModBlocks.PYLON_MK1.get(), 4, 4).result() == LinkResult.LINKED, "Mk1 takes 45 degrees");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void mk1PylonRefusesFiftyNineDegrees(GameTestHelper helper) {
        assertRefused(helper, bendAt(helper, ModBlocks.PYLON_MK1.get(), 3, 5), Problem.BEND_TOO_SHARP);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void mk2PylonBendsFiftyNineDegrees(GameTestHelper helper) {
        helper.assertTrue(bendAt(helper, ModBlocks.PYLON_MK2.get(), 3, 5).result() == LinkResult.LINKED, "Mk2 takes up to 60 degrees");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void mk2PylonRefusesSeventySixDegrees(GameTestHelper helper) {
        assertRefused(helper, bendAt(helper, ModBlocks.PYLON_MK2.get(), 1, 4), Problem.BEND_TOO_SHARP);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void mk3PylonBendsNinetyDegrees(GameTestHelper helper) {
        helper.assertTrue(bendAt(helper, ModBlocks.PYLON_MK3.get(), 0, 6).result() == LinkResult.LINKED, "Mk3 takes 90 degrees");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void mk3PylonRefusesAHundredAndFourDegrees(GameTestHelper helper) {
        assertRefused(helper, bendAt(helper, ModBlocks.PYLON_MK3.get(), -1, 4), Problem.BEND_TOO_SHARP);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void injectorTakesNoSharperBendThanAMk1Pylon(GameTestHelper helper) {
        FakePlayer player = player(helper, 10);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos[] square = {
                pylon(helper, ModBlocks.PYLON_MK3.get(), 27, 4, player), pylon(helper, ModBlocks.PYLON_MK3.get(), 27, 17, player),
                pylon(helper, ModBlocks.PYLON_MK3.get(), 20, 17, player)};
        link(helper, injector, INJECTOR, square[0]);
        link(helper, injector, square[0], square[1]);
        link(helper, injector, square[1], square[2]);

        assertRefused(helper, link(helper, injector, square[2], INJECTOR), Problem.BEND_TOO_SHARP);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void closedRingShorterThanFortyEightBlocksIsNotValid(GameTestHelper helper) {
        FakePlayer player = player(helper, 10);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> square = List.of(pylon(helper, ModBlocks.PYLON_MK3.get(), 24, 4, player), pylon(helper, ModBlocks.PYLON_MK3.get(), 24, 12, player),
                pylon(helper, ModBlocks.PYLON_MK3.get(), 16, 12, player), pylon(helper, ModBlocks.PYLON_MK3.get(), 16, 4, player));

        LinkOutcome closed = closeRing(helper, injector, square);

        helper.assertTrue(closed.result() == LinkResult.CLOSED, "A short ring still closes, got " + closed);
        helper.assertTrue(hasProblem(injector.ringState(), Problem.RING_TOO_SHORT) && !injector.ringState().valid(),
                "A 32-block ring is under the 48-block minimum: " + injector.ringState().issues());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void squareOfFourMk3PylonsIsTheSmallestValidRing(GameTestHelper helper) {
        FakePlayer player = player(helper, 10);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> square = List.of(pylon(helper, ModBlocks.PYLON_MK3.get(), 27, 4, player), pylon(helper, ModBlocks.PYLON_MK3.get(), 27, 17, player),
                pylon(helper, ModBlocks.PYLON_MK3.get(), 13, 17, player), pylon(helper, ModBlocks.PYLON_MK3.get(), 13, 4, player));

        closeRing(helper, injector, square);

        helper.assertTrue(injector.ringState().valid() && injector.ringState().pylons() == 4,
                "Four Mk3 pylons, 54 blocks, should be valid: " + injector.ringState().issues());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void ringTakesSixtyFourPylonsAndRefusesTheNext(GameTestHelper helper) {
        FakePlayer player = player(helper, 10);
        BlockPos controller = new BlockPos(2, BEAM_Y, 1);
        InjectorBlockEntity injector = injector(helper, controller, player);
        List<BlockPos> path = new ArrayList<>();
        for (int row = 0; path.size() < RingValidator.MAX_PYLONS + 1; row++) {
            List<BlockPos> line = new ArrayList<>();
            for (int x = 6; x <= 66; x += 4) {
                line.add(new BlockPos(x, BEAM_Y, 1 + row * 4));
            }
            if (row % 2 == 1) {
                Collections.reverse(line);
            }
            path.addAll(line);
        }
        BlockPos from = controller;
        for (int i = 0; i < RingValidator.MAX_PYLONS; i++) {
            BlockPos head = pylon(helper, ModBlocks.PYLON_MK3.get(), path.get(i).getX(), path.get(i).getZ(), player);
            LinkOutcome outcome = link(helper, injector, from, head);
            helper.assertTrue(outcome.result() == LinkResult.LINKED, "Pylon " + (i + 1) + " is within the cap, got " + outcome);
            from = head;
        }
        BlockPos extra = pylon(helper, ModBlocks.PYLON_MK3.get(), path.get(64).getX(), path.get(64).getZ(), player);

        assertRefused(helper, link(helper, injector, from, extra), Problem.TOO_MANY_PYLONS);
        helper.assertTrue(injector.pylons().size() == RingValidator.MAX_PYLONS, "The ring stays at 64 pylons");
        helper.succeed();
    }

    // ---- rules judged on the cached checks (no geometry on a 72-block platform reaches them) -----------------------

    private static final BlockPos ORIGIN = new BlockPos(0, 64, 0);

    private static List<Pylon> line(int count, int step) {
        List<Pylon> pylons = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            pylons.add(new Pylon(ORIGIN.east(i * step), 90, PylonRole.GUIDE, 1));
        }
        return pylons;
    }

    private static List<Segment> segments(int count, double length, List<List<BlockPos>> detectors) {
        List<Segment> segments = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            segments.add(new Segment(true, new SegmentCheck(null, length, i < detectors.size() ? detectors.get(i) : List.of(), 0)));
        }
        return segments;
    }

    @GameTest(template = PLATFORM)
    public static void ringWithFewerThanFourPylonsIsNotValid(GameTestHelper helper) {
        RingState three = RingValidator.evaluate(ORIGIN, line(3, 5), segments(4, 20, List.of()), MachineStats.DEFAULTS);
        RingState four = RingValidator.evaluate(ORIGIN, line(4, 5), segments(5, 20, List.of()), MachineStats.DEFAULTS);

        helper.assertTrue(hasProblem(three, Problem.TOO_FEW_PYLONS), "Three pylons are too few: " + three.issues());
        helper.assertTrue(!hasProblem(four, Problem.TOO_FEW_PYLONS), "Four pylons are enough: " + four.issues());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void ringOneHundredAndTwentyEightBlocksWideIsAllowedAndOneMoreIsNot(GameTestHelper helper) {
        List<Pylon> atCap = line(4, 127 / 4);
        atCap.set(3, new Pylon(ORIGIN.east(127), 90, PylonRole.GUIDE, 1));
        List<Pylon> pastCap = new ArrayList<>(atCap);
        pastCap.set(3, new Pylon(ORIGIN.east(128), 90, PylonRole.GUIDE, 1));

        RingState allowed = RingValidator.evaluate(ORIGIN, atCap, segments(5, 20, List.of()), MachineStats.DEFAULTS);
        RingState refused = RingValidator.evaluate(ORIGIN, pastCap, segments(5, 20, List.of()), MachineStats.DEFAULTS);

        helper.assertTrue(!hasProblem(allowed, Problem.TOO_WIDE), "128 blocks (8 chunks) is the cap: " + allowed.issues());
        helper.assertTrue(hasProblem(refused, Problem.TOO_WIDE), "129 blocks is past the cap: " + refused.issues());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void ringTakesSixteenBoostersAndNotSeventeen(GameTestHelper helper) {
        List<Pylon> sixteen = line(20, 4);
        for (int i = 0; i < 16; i++) {
            sixteen.set(i, new Pylon(sixteen.get(i).pos(), 90, PylonRole.BOOSTER, 1));
        }
        List<Pylon> seventeen = new ArrayList<>(sixteen);
        seventeen.set(16, new Pylon(seventeen.get(16).pos(), 90, PylonRole.BOOSTER, 1));

        RingState atCap = RingValidator.evaluate(ORIGIN, sixteen, segments(21, 20, List.of()), MachineStats.DEFAULTS);
        RingState pastCap = RingValidator.evaluate(ORIGIN, seventeen, segments(21, 20, List.of()), MachineStats.DEFAULTS);

        helper.assertTrue(atCap.boosters() == 16 && !hasProblem(atCap, Problem.TOO_MANY_BOOSTERS), "16 boosters is the cap");
        helper.assertTrue(hasProblem(pastCap, Problem.TOO_MANY_BOOSTERS), "17 boosters is past the cap");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void detectorsAreLimitedToOnePerFortyBlocksAndOnePerSegment(GameTestHelper helper) {
        List<List<BlockPos>> three = List.of(List.of(ORIGIN.north()), List.of(ORIGIN.north(2)), List.of(ORIGIN.north(3)));
        List<List<BlockPos>> four = List.of(List.of(ORIGIN.north()), List.of(ORIGIN.north(2)), List.of(ORIGIN.north(3)), List.of(ORIGIN.north(4)));
        List<List<BlockPos>> shared = List.of(List.of(ORIGIN.north(), ORIGIN.north(2)));

        RingState threeOn120 = RingValidator.evaluate(ORIGIN, line(5, 4), segments(6, 20, three), MachineStats.DEFAULTS);
        RingState fourOn120 = RingValidator.evaluate(ORIGIN, line(5, 4), segments(6, 20, four), MachineStats.DEFAULTS);
        RingState twoOnOne = RingValidator.evaluate(ORIGIN, line(5, 4), segments(6, 20, shared), MachineStats.DEFAULTS);

        helper.assertTrue(RingValidator.detectorAllowance(120) == 3 && RingValidator.detectorAllowance(480) == 12
                && RingValidator.detectorAllowance(2000) == 12, "1 per 40 blocks, 12 at most");
        helper.assertTrue(!hasProblem(threeOn120, Problem.TOO_MANY_DETECTORS), "A 120-block ring takes 3 detectors: " + threeOn120.issues());
        helper.assertTrue(hasProblem(fourOn120, Problem.TOO_MANY_DETECTORS), "A 120-block ring refuses a 4th detector");
        helper.assertTrue(hasProblem(twoOnOne, Problem.DETECTORS_SHARE_SEGMENT), "Two detectors cannot share a segment");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void energyCeilingGrowsWithBoostersAndLengthAndStopsAtTheCap(GameTestHelper helper) {
        MachineStats stats = MachineStats.of(ModBlocks.PARTICLE_INJECTOR.get());

        double shortRing = RingValidator.energyCeiling(stats, 2, 120, 8);
        double longRing = RingValidator.energyCeiling(stats, 2, 480, 8);
        double overbuilt = RingValidator.energyCeiling(stats, 48, 2000, 0);

        helper.assertTrue(shortRing < longRing, "A longer ring raises the ceiling: " + shortRing + " vs " + longRing);
        helper.assertTrue(overbuilt == stats.get(fr.thegostsniperfr.arffornia.machine.stats.MachineStat.ENERGY_CAP),
                "Overbuilding stops at E_cap, got " + overbuilt);
        helper.succeed();
    }

    // ---- detectors on the beam -------------------------------------------------------------------------------------

    private static Block detectorBlock(char key) {
        return switch (key) {
            case 'C' -> ModBlocks.MACHINE_CASING.get();
            case 'K' -> ModBlocks.SPECTROMETER_CORE.get();
            case 'O' -> ModBlocks.ITEM_OUTPUT_PORT.get();
            case 'E' -> ModBlocks.ENERGY_INPUT_PORT.get();
            default -> throw new IllegalArgumentException("unknown key " + key);
        };
    }

    /** Builds a Spectrometer whose core is at {@code core}, its beam hole along x, and forms it. */
    static DetectorBlockEntity detector(GameTestHelper helper, BlockPos core, FakePlayer player) {
        for (int y = 0; y < 5; y++) {
            for (int z = 0; z < 5; z++) {
                for (int x = 0; x < 5; x++) {
                    char key = DETECTOR_LAYERS[y][z].charAt(x);
                    if (key != ' ') {
                        helper.setBlock(core.offset(z - 2, y - 2, x - 2), detectorBlock(key));
                    }
                }
            }
        }
        Multiblocks.Result result = Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(core), player).orElseThrow();
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The Spectrometer should form, got " + result);
        return (DetectorBlockEntity) helper.getBlockEntity(core);
    }

    @GameTest(template = PLATFORM)
    public static void segmentThroughAFormedDetectorCarriesIt(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos core = new BlockPos(32, BEAM_Y + 2, 4);
        detector(helper, core, player);
        BlockPos far = pylon(helper, ModBlocks.PYLON_MK1.get(), 40, BEAM_Y + 2, 4, player);

        SegmentCheck check = RingValidator.checkSegment(helper.getLevel(), helper.getLevel()::isLoaded, helper.absolutePos(INJECTOR),
                helper.absolutePos(new BlockPos(26, BEAM_Y + 2, 4)), helper.absolutePos(far));

        helper.assertTrue(check.valid() && check.detectors().equals(List.of(helper.absolutePos(core))),
                "The beam should pass through the detector's hole and core, got " + check);
        helper.succeed();
    }

    // ---- breaks, unloads, generations, saves -----------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void brokenPylonOpensTheRingAndDropsOnce(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);
        BlockPos broken = heads.get(4);

        helper.getLevel().destroyBlock(helper.absolutePos(broken.below()), true);

        helper.runAfterDelay(1, () -> {
            List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(broken)).inflate(3));
            int pylons = drops.stream().mapToInt(item -> item.getItem().is(ModBlocks.PYLON_MK1.get().asItem()) ? item.getItem().getCount() : 0).sum();
            helper.assertTrue(pylons == 1, "Breaking a pylon drops one pylon, got " + pylons);
            for (int up = 0; up <= 2; up++) {
                helper.assertBlockNotPresent(ModBlocks.PYLON_MK1.get(), broken.below(up));
            }
            helper.assertTrue(injector.pylons().size() == 7 && !injector.pylons().contains(helper.absolutePos(broken)), "The ring forgets the pylon");
            helper.assertTrue(!injector.ringState().closed(), "The ring is open where the pylon stood");
            helper.assertTrue(AcceleratorRings.get(helper.getLevel()).ownerOf(helper.absolutePos(broken)).isEmpty(), "The index forgets it too");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void pistonCannotMoveAPylon(GameTestHelper helper) {
        helper.assertTrue(ModBlocks.PYLON_MK1.get().defaultBlockState().getPistonPushReaction() == PushReaction.BLOCK, "Pylons refuse pistons (R7)");
        helper.assertTrue(ModBlocks.PARTICLE_INJECTOR.get().defaultBlockState().getPistonPushReaction() == PushReaction.BLOCK, "So does the Injector");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void brokenInjectorFreesItsPylonsAndHoldsNoChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Set<Long> forcedBefore = Set.copyOf(level.getForcedChunks());
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);

        level.destroyBlock(helper.absolutePos(INJECTOR.east()), true);

        helper.runAfterDelay(1, () -> {
            helper.assertBlockNotPresent(ModBlocks.PARTICLE_INJECTOR.get(), INJECTOR);
            for (BlockPos head : heads) {
                helper.assertTrue(((PylonBlockEntity) helper.getBlockEntity(head)).injector().isEmpty(), "Pylon " + head + " should be free");
            }
            helper.assertTrue(!AcceleratorRings.get(level).has(helper.absolutePos(INJECTOR)), "The ring index should forget the Injector");
            helper.assertTrue(Set.copyOf(level.getForcedChunks()).equals(forcedBefore), "No chunk may stay force-loaded: " + level.getForcedChunks());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void pylonBrokenWhileItsInjectorIsUnloadedLeavesTheRingWhenTheInjectorLoads(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);
        CompoundTag saved = injector.saveWithFullMetadata(helper.getLevel().registryAccess());
        BlockPos injectorPos = helper.absolutePos(INJECTOR);
        helper.getLevel().removeBlockEntity(injectorPos);
        helper.getLevel().setBlock(injectorPos, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS);

        helper.getLevel().destroyBlock(helper.absolutePos(heads.get(2)), false);
        helper.getLevel().setBlock(injectorPos, ModBlocks.PARTICLE_INJECTOR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        InjectorBlockEntity reloaded = reload(helper, saved);
        helper.getLevel().setBlockEntity(reloaded);
        reloaded.serverTick(helper.getLevel());

        helper.assertTrue(reloaded.pylons().size() == 7 && !reloaded.ringState().closed(),
                "The Injector should read the notice and open the ring, has " + reloaded.pylons().size());
        helper.succeed();
    }

    /** A fresh Injector block entity loaded from {@code saved}, standing at the same place, as after a server restart. */
    private static InjectorBlockEntity reload(GameTestHelper helper, CompoundTag saved) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        InjectorBlockEntity fresh = new InjectorBlockEntity(BlockPos.of(BlockPos.asLong(saved.getInt("x"), saved.getInt("y"), saved.getInt("z"))),
                ModBlocks.PARTICLE_INJECTOR.get().defaultBlockState());
        fresh.setLevel(helper.getLevel());
        fresh.loadWithComponents(saved, registries);
        return fresh;
    }

    @GameTest(template = PLATFORM)
    public static void savedInjectorComesBackWithTheSameRing(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        closeRing(helper, injector, octagon(helper, player));

        InjectorBlockEntity reloaded = reload(helper, injector.saveWithFullMetadata(helper.getLevel().registryAccess()));

        RingState before = injector.ringState();
        RingState after = reloaded.ringState();
        helper.assertTrue(after.valid() && after.pylons() == before.pylons() && after.length() == before.length()
                        && reloaded.generation() == injector.generation() && reloaded.ringId() == injector.ringId(),
                "A restart must bring the ring back unchanged: " + before + " vs " + after);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void pylonLoadedWithAStaleGenerationGetsItsSegmentsCheckedAgain(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);
        PylonBlockEntity pylon = (PylonBlockEntity) helper.getBlockEntity(heads.get(5));
        CompoundTag stale = pylon.saveWithoutMetadata(helper.getLevel().registryAccess());
        stale.putInt("generation", injector.generation() - 3);
        pylon.loadWithComponents(stale, helper.getLevel().registryAccess());
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(14, BEAM_Y, 18)), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);

        pylon.onLoad();

        helper.runAfterDelay(3, () -> {
            helper.assertTrue(pylon.generation() == injector.generation(), "The pylon should catch up with the ring generation");
            helper.assertTrue(hasProblem(injector.ringState(), Problem.BLOCKED), "Its segments are checked again: " + injector.ringState().issues());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void pylonWhoseRingNoLongerListsItLeavesItOnLoad(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        BlockPos head = pylon(helper, ModBlocks.PYLON_MK1.get(), 26, 4, player);
        link(helper, injector, INJECTOR, head);
        PylonBlockEntity pylon = (PylonBlockEntity) helper.getBlockEntity(head);
        CompoundTag stale = pylon.saveWithoutMetadata(helper.getLevel().registryAccess());
        BlockPos pos = helper.absolutePos(head);
        player.moveTo(pos.getX() + 2, pos.getY(), pos.getZ());
        helper.assertTrue(PylonConfig.apply(player, pos, PylonRole.GUIDE, 1, 0, true) == PylonConfig.Result.UNLINKED, "fixture: unlink");
        pylon.loadWithComponents(stale, helper.getLevel().registryAccess());

        pylon.onLoad();

        helper.runAfterDelay(2, () -> {
            helper.assertTrue(pylon.injector().isEmpty(), "A pylon its ring no longer lists must free itself, never half-join it");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void unloadedCellIsNeverReadAndMakesTheSegmentUnknown(GameTestHelper helper) {
        BlockPos from = helper.absolutePos(new BlockPos(10, BEAM_Y, 4));
        BlockPos to = helper.absolutePos(new BlockPos(30, BEAM_Y, 4));
        BlockPos gap = helper.absolutePos(new BlockPos(20, BEAM_Y, 4));
        int[] reads = {0};

        SegmentCheck check = RingValidator.checkSegment(helper.getLevel(), pos -> {
            if (pos.equals(gap)) {
                return false;
            }
            reads[0]++;
            return true;
        }, from, from, to);

        helper.assertTrue(check.issue() != null && check.issue().problem() == Problem.UNLOADED && check.issue().at().equals(gap),
                "An unloaded cell makes the segment unknown, got " + check);
        helper.assertTrue(check.reads() == 9, "Only the 9 loaded cells before the gap are read, got " + check.reads());
        helper.succeed();
    }

    // ---- pylon screen payloads -------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void pylonScreenChangesAreCheckedOnTheServer(GameTestHelper helper) {
        FakePlayer owner = player(helper, 8);
        FakePlayer stranger = player(helper, 10);
        InjectorBlockEntity injector = injector(helper, owner);
        List<BlockPos> heads = octagon(helper, owner);
        closeRing(helper, injector, heads);
        BlockPos pos = helper.absolutePos(heads.get(0));
        owner.moveTo(pos.getX() + 2, pos.getY(), pos.getZ());
        stranger.moveTo(pos.getX() + 2, pos.getY(), pos.getZ());

        PylonConfig.Result notYours = PylonConfig.apply(stranger, pos, PylonRole.BOOSTER, 1, 0, false);
        PylonConfig.Result locked = PylonConfig.apply(owner, pos, PylonRole.FOCUS, 1, 0, false);
        PylonConfig.Result badBoost = PylonConfig.apply(owner, pos, PylonRole.BOOSTER, 4, 0, false);
        PylonConfig.Result badColour = PylonConfig.apply(owner, pos, PylonRole.BOOSTER, 1, 16, false);
        PylonConfig.Result notAPylon = PylonConfig.apply(owner, helper.absolutePos(INJECTOR), PylonRole.BOOSTER, 1, 0, false);
        owner.moveTo(pos.getX() + 20, pos.getY(), pos.getZ());
        PylonConfig.Result tooFar = PylonConfig.apply(owner, pos, PylonRole.BOOSTER, 1, 0, false);
        owner.moveTo(pos.getX() + 2, pos.getY(), pos.getZ());
        PylonConfig.Result booster = PylonConfig.apply(owner, pos, PylonRole.BOOSTER, 3, 4, false);

        helper.assertTrue(notYours == PylonConfig.Result.NOT_YOURS, "Another team's player is refused, got " + notYours);
        helper.assertTrue(locked == PylonConfig.Result.ROLE_LOCKED, "Focus opens at stage 9, got " + locked);
        helper.assertTrue(badBoost == PylonConfig.Result.BAD_VALUE && badColour == PylonConfig.Result.BAD_VALUE, "Out of range values are refused");
        helper.assertTrue(notAPylon == PylonConfig.Result.NOT_A_PYLON, "Only a pylon can be configured, got " + notAPylon);
        helper.assertTrue(tooFar == PylonConfig.Result.TOO_FAR, "A player 20 blocks away is refused, got " + tooFar);
        helper.assertTrue(booster == PylonConfig.Result.APPLIED && injector.ringState().boosters() == 1,
                "A booster at stage 8 is accepted and counted, got " + booster + ", " + injector.ringState().boosters());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void pylonScreenTakesAPylonOutOfItsRing(GameTestHelper helper) {
        FakePlayer owner = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, owner);
        List<BlockPos> heads = octagon(helper, owner);
        closeRing(helper, injector, heads);
        BlockPos pos = helper.absolutePos(heads.get(3));
        owner.moveTo(pos.getX() + 2, pos.getY(), pos.getZ());

        PylonConfig.Result result = PylonConfig.apply(owner, pos, PylonRole.GUIDE, 1, 0, true);

        helper.assertTrue(result == PylonConfig.Result.UNLINKED, "Expected UNLINKED, got " + result);
        helper.assertTrue(injector.pylons().size() == 7 && ((PylonBlockEntity) helper.getBlockEntity(heads.get(3))).injector().isEmpty(),
                "The pylon leaves the ring and the ring forgets it");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void sneakWrenchOnTheInjectorListsEveryProblem(GameTestHelper helper) {
        FakePlayer player = player(helper, 8);
        InjectorBlockEntity injector = injector(helper, player);
        List<BlockPos> heads = octagon(helper, player);
        closeRing(helper, injector, heads);
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(28, BEAM_Y, 12)), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(20, BEAM_Y, 20)), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        helper.assertTrue(injector.ringState().valid(), "fixture: blocks placed without updates are not seen until checked");

        AcceleratorLinks.checkRing(player, injector);

        long blocked = injector.ringState().issues().stream().filter(issue -> issue.problem() == Problem.BLOCKED).count();
        helper.assertTrue(blocked == 2, "The ring check should find both blocked segments, got " + injector.ringState().issues());
        helper.succeed();
    }

    // ---- server budget ---------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void validatingSixtyFourPylonsOfTwentyFourBlocksCostsUnderOneMillisecond(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos injector = helper.absolutePos(new BlockPos(3, BEAM_Y, 1));
        List<BlockPos> nodes = new ArrayList<>();
        nodes.add(injector);
        for (int i = 0; i < RingValidator.MAX_PYLONS; i++) {
            nodes.add(helper.absolutePos(new BlockPos(4 + i, BEAM_Y, i % 2 == 0 ? 39 - 15 : 1)));
        }
        List<Pylon> pylons = nodes.subList(1, nodes.size()).stream().map(pos -> new Pylon(pos, 90, PylonRole.GUIDE, 1)).toList();
        Runnable validate = () -> {
            List<Segment> segments = new ArrayList<>(nodes.size());
            for (int i = 0; i < nodes.size(); i++) {
                segments.add(new Segment(true, RingValidator.checkSegment(level, injector, nodes.get(i), nodes.get((i + 1) % nodes.size()))));
            }
            RingValidator.evaluate(injector, pylons, segments, MachineStats.DEFAULTS);
        };
        int reads = 0;
        for (int i = 0; i < nodes.size(); i++) {
            reads += RingValidator.checkSegment(level, injector, nodes.get(i), nodes.get((i + 1) % nodes.size())).reads();
        }
        for (int warm = 0; warm < 20; warm++) {
            validate.run();
        }
        int runs = 50;
        long started = System.nanoTime();
        for (int run = 0; run < runs; run++) {
            validate.run();
        }
        double nanos = (System.nanoTime() - started) / (double) runs;
        Arffornia.LOGGER.info("Accelerator budget: full validation of 64 pylons, {} block reads, {} us", reads, String.format("%.1f", nanos / 1_000));

        helper.assertTrue(reads >= 1_300, "The fixture should read about 64 x 23 cells, read " + reads);
        helper.assertTrue(nanos < 1_000_000, "Validating 64 pylons x 24 blocks must cost under 1 ms, took " + nanos / 1_000 + " us");
        helper.succeed();
    }
}
