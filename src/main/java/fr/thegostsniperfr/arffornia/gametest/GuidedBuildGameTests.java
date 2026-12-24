package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.BuildProgress;
import fr.thegostsniperfr.arffornia.multiblock.GuidedBuild;
import fr.thegostsniperfr.arffornia.multiblock.GuidedBuild.Outcome;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Using an unformed controller builds its machine from the inventory, and never more than the player could do by hand. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class GuidedBuildGameTests {
    private static final String PLATFORM = "platform_wide";
    private static final String BATCH = "guided_build";
    private static final BlockPos CONTROLLER = new BlockPos(6, 3, 6);

    private GuidedBuildGameTests() {
    }

    private static final class Builder extends FakePlayer {
        private final List<Component> answers = new ArrayList<>();

        private Builder(GameTestHelper helper, BlockPos standing) {
            super(helper.getLevel(), new GameProfile(UUID.randomUUID(), "guided_builder"));
            setGameMode(GameType.SURVIVAL);
            moveTo(Vec3.atBottomCenterOf(helper.absolutePos(standing)));
        }

        @Override
        public void displayClientMessage(Component message, boolean isAboveHotbar) {
            answers.add(message);
        }

        private void carry(Map<Block, Integer> blocks) {
            blocks.forEach((block, count) -> {
                for (int left = count; left > 0; left -= 64) {
                    getInventory().add(new ItemStack(block, Math.min(64, left)));
                }
            });
        }

        private int carried(Block block) {
            return getInventory().countItem(block.asItem());
        }
    }

    private static MultiblockDefinition smelter(GameTestHelper helper) {
        return MultiblockDefinitions.forTrigger(helper.getLevel(), ModBlocks.SMELTER_CONTROLLER.get()).orElseThrow();
    }

    private static List<BlockPlacement> missing(GameTestHelper helper, MultiblockDefinition definition, BlockPos controller) {
        return definition.shape().missing(helper.getLevel(), helper.absolutePos(controller), Direction.NORTH);
    }

    private static BuildProgress progress(GameTestHelper helper) {
        MultiblockDefinition smelter = smelter(helper);
        return BuildProgress.of(helper.getLevel(), helper.absolutePos(CONTROLLER), missing(helper, smelter, CONTROLLER), MultiblockPlan.of(smelter));
    }

    private static Outcome place(GameTestHelper helper, Builder player) {
        return GuidedBuild.placeNext(helper.getLevel(), helper.absolutePos(CONTROLLER), player);
    }

    /** A Smelter's controller, and a player beside it outside of the plan. */
    private static Builder atSmelter(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        return new Builder(helper, CONTROLLER.offset(0, -1, -3));
    }

    @GameTest(template = "platform_field", batch = BATCH)
    public static void everyShippedMachineIsBuiltLayerByLayerFromExactlyItsBlocks(GameTestHelper helper) {
        for (MultiblockDefinition definition : MultiblockDefinitions.server()) {
            MultiblockPlan plan = MultiblockPlan.of(definition);
            BlockPos controller = new BlockPos(17, 2 + plan.trigger().getY(), 17);
            BlockPos.betweenClosed(new BlockPos(2, 2, 2), new BlockPos(32, 9, 32)).forEach(pos -> helper.setBlock(pos, Blocks.AIR));
            helper.setBlock(controller, definition.trigger());
            Builder player = new Builder(helper, new BlockPos(17, 2 + plan.height(), 17));
            Map<Block, Integer> blocks = plan.counts();
            blocks.merge(definition.trigger(), -1, Integer::sum);
            player.carry(blocks);
            List<BlockPlacement> planned = missing(helper, definition, controller);

            int lowest = Integer.MIN_VALUE;
            int placed = 0;
            Outcome outcome;
            while ((outcome = GuidedBuild.placeNext(helper.getLevel(), helper.absolutePos(controller), player)) == Outcome.PLACED && placed < plan.blocks().size()) {
                placed++;
                int layer = missing(helper, definition, controller).stream().mapToInt(place -> place.pos().getY()).min().orElse(Integer.MAX_VALUE);
                helper.assertTrue(layer >= lowest, definition.id() + " left a hole under layer " + lowest);
                lowest = layer;
            }

            helper.assertTrue(definition.shape().match(helper.getLevel(), helper.absolutePos(controller)).isPresent(),
                    definition.id() + " does not form after " + placed + " blocks of " + planned.size() + ", last answer " + outcome + " " + player.answers.getLast());
            helper.assertTrue(player.getInventory().isEmpty() && placed == planned.size(), definition.id() + " took " + placed + " blocks for " + planned.size());
            List<BlockPlacement> turned = planned.stream().filter(place -> place.state().getBlock() instanceof PortBlock && !helper.getLevel().getBlockState(place.pos()).equals(place.state())).toList();
            helper.assertTrue(turned.isEmpty(), definition.id() + " has ports turned away from the plan: " + turned);
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void nothingIsPlacedThatThePlayerLacksAndTheMissingBlocksAreNamed(GameTestHelper helper) {
        Builder player = atSmelter(helper);
        int before = missing(helper, smelter(helper), CONTROLLER).size();

        Outcome outcome = place(helper, player);

        String key = player.answers.isEmpty() ? "" : ((TranslatableContents) player.answers.getLast().getContents()).getKey();
        helper.assertTrue(outcome == Outcome.LACKING && missing(helper, smelter(helper), CONTROLLER).size() == before
                && key.equals("chat.arffornia.multiblock.build.lacking"), "Got " + outcome + ", answers " + player.answers);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void eachUseTakesOneBlockFromTheInventory(GameTestHelper helper) {
        Builder player = atSmelter(helper);
        player.carry(Map.of(ModBlocks.MACHINE_CASING.get(), 7, Blocks.BRICKS, 15));

        Outcome outcome = place(helper, player);

        int left = player.carried(ModBlocks.MACHINE_CASING.get()) + player.carried(Blocks.BRICKS);
        helper.assertTrue(outcome == Outcome.PLACED && left == 21 && missing(helper, smelter(helper), CONTROLLER).size() == 25, "Got " + outcome + ", " + left + " blocks left");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aPlayerOutOfReachBuildsNothing(GameTestHelper helper) {
        Builder player = atSmelter(helper);
        player.carry(MultiblockPlan.of(smelter(helper)).counts());
        player.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(CONTROLLER.offset(0, 0, -12))));

        Outcome outcome = place(helper, player);

        helper.assertTrue(outcome == Outcome.TOO_FAR && missing(helper, smelter(helper), CONTROLLER).size() == 26, "Got " + outcome);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBlockInTheWayIsNeverReplacedButGrassIs(GameTestHelper helper) {
        Builder player = atSmelter(helper);
        player.carry(MultiblockPlan.of(smelter(helper)).counts());
        List<BlockPlacement> bottom = progress(helper).next();
        BlockPos stone = bottom.getFirst().pos();
        BlockPos grass = bottom.getLast().pos();
        helper.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlock(grass, Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);

        int placed = 0;
        while (place(helper, player) == Outcome.PLACED) {
            placed++;
        }

        helper.assertTrue(helper.getLevel().getBlockState(stone).is(Blocks.STONE) && helper.getLevel().getBlockState(grass).is(bottom.getLast().state().getBlock()) && placed == 25,
                "Placed " + placed + ", stone is now " + helper.getLevel().getBlockState(stone) + ", grass " + helper.getLevel().getBlockState(grass));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aBlockIsNeverPlacedInsideACreature(GameTestHelper helper) {
        Builder player = atSmelter(helper);
        player.carry(MultiblockPlan.of(smelter(helper)).counts());
        BlockPos taken = progress(helper).next().getFirst().pos();
        var pig = EntityType.PIG.create(helper.getLevel());
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.moveTo(Vec3.atBottomCenterOf(taken));
        helper.getLevel().addFreshEntity(pig);

        Outcome outcome = Outcome.PLACED;
        for (int uses = 0; uses < 30 && outcome == Outcome.PLACED; uses++) {
            outcome = place(helper, player);
        }
        pig.discard();

        helper.assertTrue(outcome == Outcome.IN_THE_WAY && helper.getLevel().getBlockState(taken).isAir(), "Got " + outcome);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = BATCH)
    public static void aSecondUseInTheSameInstantIsIgnored(GameTestHelper helper) {
        Builder player = atSmelter(helper);
        player.carry(MultiblockPlan.of(smelter(helper)).counts());
        BlockPos pos = helper.absolutePos(CONTROLLER);
        // the controllers and bricks of the inventory stay out of the hand, which decides who takes the click
        player.getInventory().selected = 8;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);

        for (int uses = 0; uses < 5; uses++) {
            player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        }

        int left = missing(helper, smelter(helper), CONTROLLER).size();
        helper.assertTrue(left == 25, "Expected one block for five uses at once, " + left + " of 26 left");
        helper.succeed();
    }

    /** The controller stands free; the claim of another team covers the place the plan fills next. */
    @GameTest(template = PLATFORM, batch = "guided_build_claim")
    public static void aPlanNeverBuildsInTheClaimOfAnotherTeam(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModBlocks.SMELTER_CONTROLLER.get());
        BlockPos next = progress(helper).ordered(Direction.NORTH).getFirst().pos();
        WrenchClaimGameTests.Claim claim = WrenchClaimGameTests.Claim.of(helper, "guided_owner", next);
        Outcome forVisitor;
        int keptByVisitor;
        boolean isUntouched;
        Outcome forOwner;
        try {
            FakePlayer visitor = WrenchClaimGameTests.known(helper, "guided_visitor");
            Block wanted = progress(helper).next().stream().filter(place -> place.pos().equals(next)).findFirst().orElseThrow().state().getBlock();
            for (FakePlayer player : List.of(visitor, claim.owner())) {
                player.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(CONTROLLER.offset(0, -1, -3))));
                player.getInventory().setItem(Inventory.INVENTORY_SIZE - 1, new ItemStack(wanted, 64));
            }

            forVisitor = GuidedBuild.placeNext(helper.getLevel(), helper.absolutePos(CONTROLLER), visitor);
            keptByVisitor = visitor.getInventory().countItem(wanted.asItem());
            isUntouched = helper.getLevel().getBlockState(next).isAir();
            forOwner = GuidedBuild.placeNext(helper.getLevel(), helper.absolutePos(CONTROLLER), claim.owner());
        } finally {
            claim.release();
        }

        helper.assertTrue(forVisitor == Outcome.FORBIDDEN && keptByVisitor == 64 && isUntouched,
                "A visitor got " + forVisitor + " and keeps " + keptByVisitor + " blocks, place untouched: " + isUntouched);
        helper.assertTrue(forOwner == Outcome.PLACED, "The owner got " + forOwner);
        helper.succeed();
    }
}
