package fr.thegostsniperfr.arffornia.gametest;

import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.hollingsworth.arsnouveau.common.entity.AmethystGolem;
import com.hollingsworth.arsnouveau.common.entity.goal.amethyst_golem.HarvestClusterGoal;
import com.simibubi.create.content.fluids.OpenEndedPipe;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.gametest.WrenchClaimGameTests.Claim;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Open pipes, rituals and golems follow the claim rule for machines. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class FluidAndRitualClaimGameTests {
    private FluidAndRitualClaimGameTests() {
    }

    @GameTest(template = "platform", batch = "open_pipe_claim", timeoutTicks = 3000)
    public static void anOpenPipePoursOnItsOwnLandButNotIntoAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        WrenchClaimGameTests.onceLoaded(helper, border, () -> {
            Claim claim = Claim.of(helper, "pipe_neighbour", border);
            try {
                helper.assertFalse(CreatePipe.pours(helper, border.west(), Direction.EAST), "poured into the claim");
                helper.assertTrue(CreatePipe.pours(helper, border, Direction.EAST), "a pipe inside the claim pours there");
                helper.assertTrue(CreatePipe.pours(helper, border.west(4), Direction.EAST), "a pipe on free land pours there");
            } finally {
                claim.release();
            }
        }).thenSucceed();
    }

    @GameTest(template = "platform", batch = "ritual_claim", timeoutTicks = 3000)
    public static void aHarvestRitualLeavesTheCropsOfAnotherTeamsClaim(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos border = WrenchClaimGameTests.border(helper);
        BlockPos brazier = border.west(3);
        BlockPos free = border.west(6);
        ripeWheat(level, border);
        ripeWheat(level, free);
        Claim claim = Claim.of(helper, "ritual_neighbour", border);
        light(level, brazier, "harvest");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(age(level, free) < CropBlock.MAX_AGE, "the wheat on free land is harvested"))
                .thenExecute(() -> {
                    claim.release();
                    level.removeBlock(brazier, false);
                    level.removeBlock(brazier.north(), false);
                    helper.assertTrue(age(level, border) == CropBlock.MAX_AGE, "the wheat in the claim still stands ripe");
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = "ritual_island_claim", timeoutTicks = 3000)
    public static void anIslandRitualBuildsOnFreeLandButNotInAnotherTeamsClaim(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos border = WrenchClaimGameTests.border(helper).above(40);
        BlockPos brazier = border.west(3);
        Claim claim = Claim.of(helper, "island_visitor", border);
        light(level, brazier, "conjure_island_plains");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(level.getBlockEntity(brazier).saveWithoutMetadata(level.registryAccess()).getString("ritualID").isEmpty(), "the ritual ends"))
                .thenExecute(() -> {
                    claim.release();
                    int free = 0;
                    int claimed = 0;
                    for (BlockPos pos : BlockPos.betweenClosed(brazier.offset(-8, -8, -8), brazier.offset(8, -1, 8))) {
                        if (!level.getBlockState(pos).isAir()) {
                            boolean isClaimed = new ChunkPos(pos).equals(new ChunkPos(border));
                            free += isClaimed ? 0 : 1;
                            claimed += isClaimed ? 1 : 0;
                            level.removeBlock(pos.immutable(), false);
                        }
                    }
                    level.removeBlock(brazier, false);
                    level.removeBlock(brazier.north(), false);
                    helper.assertTrue(free > 0 && claimed == 0, "blocks on free land " + free + ", in the claim " + claimed);
                })
                .thenSucceed();
    }

    @GameTest(template = "platform", batch = "golem_claim", timeoutTicks = 3000)
    public static void anAmethystGolemHarvestsOnItsOwnLandButNotInAnotherTeamsClaim(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos border = WrenchClaimGameTests.border(helper);
        BlockPos inside = border.offset(4, 0, 0);
        BlockPos outside = border.west(3);
        WrenchClaimGameTests.onceLoaded(helper, border, () -> {
            Claim claim = Claim.of(helper, "golem_owner", border);
            try {
                String own = ArsGolem.harvest(level, inside, inside);
                String foreign = ArsGolem.harvest(level, outside, border);
                String free = ArsGolem.harvest(level, outside, outside);
                helper.assertTrue(own.equals("cluster taken, shards dropped"), "at home in the claim: " + own);
                helper.assertTrue(foreign.equals("cluster left, nothing dropped"), "from outside the claim: " + foreign);
                helper.assertTrue(free.equals("cluster taken, shards dropped"), "on free land: " + free);
            } finally {
                claim.release();
            }
        }).thenSucceed();
    }

    private static void light(ServerLevel level, BlockPos brazier, String ritual) {
        level.setBlockAndUpdate(brazier.north(), arsBlock("creative_source_jar"));
        level.setBlockAndUpdate(brazier, arsBlock("ritual_brazier"));
        ArsBrazier.light(level, brazier, ResourceLocation.fromNamespaceAndPath("ars_nouveau", "ritual_" + ritual));
    }

    private static BlockState arsBlock(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("ars_nouveau", name)).defaultBlockState();
    }

    private static void ripeWheat(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlock(pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE), 2);
    }

    private static int age(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getOptionalValue(CropBlock.AGE).orElse(0);
    }

    /** Apart: runs without Create read every test class. */
    private static final class CreatePipe {
        static boolean pours(GameTestHelper helper, BlockPos pipe, Direction towards) {
            ServerLevel level = helper.getLevel();
            BlockPos open = pipe.relative(towards);
            level.removeBlock(open, false);
            OpenEndedPipe end = new OpenEndedPipe(new BlockFace(pipe, towards));
            end.manageSource(level, null);
            while (end.provideHandler().getCapability().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.SIMULATE) > 0) {
                end.provideHandler().getCapability().fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
            }
            boolean poured = level.getFluidState(open).isSource();
            level.removeBlock(open, false);
            return poured;
        }
    }

    /** Apart, as {@link CreatePipe}, for runs without Ars Nouveau. */
    private static final class ArsBrazier {
        static void light(ServerLevel level, BlockPos brazier, ResourceLocation ritual) {
            RitualBrazierTile tile = (RitualBrazierTile) level.getBlockEntity(brazier);
            tile.setRitual(ritual);
            tile.startRitual(null);
        }
    }

    /** Apart, as {@link CreatePipe}, for runs without Ars Nouveau. */
    private static final class ArsGolem {
        static String harvest(ServerLevel level, BlockPos home, BlockPos budding) {
            BlockPos cluster = budding.above();
            AABB around = new AABB(cluster).inflate(3);
            level.setBlockAndUpdate(budding, Blocks.BUDDING_AMETHYST.defaultBlockState());
            level.setBlockAndUpdate(cluster, Blocks.AMETHYST_CLUSTER.defaultBlockState());
            AmethystGolem golem = (AmethystGolem) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("ars_nouveau", "amethyst_golem")).create(level);
            golem.setPos(Vec3.atCenterOf(home));
            golem.setHome(home);
            new HarvestClusterGoal(golem, () -> true).harvest(budding);

            List<ItemEntity> shards = level.getEntitiesOfClass(ItemEntity.class, around, item -> item.getItem().is(Items.AMETHYST_SHARD));
            String result = (level.getBlockState(cluster).isAir() ? "cluster taken, " : "cluster left, ") + (shards.isEmpty() ? "nothing dropped" : "shards dropped");
            shards.forEach(ItemEntity::discard);
            level.removeBlock(cluster, false);
            level.removeBlock(budding, false);
            return result;
        }
    }
}
