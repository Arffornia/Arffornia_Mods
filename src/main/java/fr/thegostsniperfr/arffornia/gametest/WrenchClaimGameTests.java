package fr.thegostsniperfr.arffornia.gametest;

import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import fr.thegostsniperfr.arffornia.Arffornia;
import me.desht.pneumaticcraft.common.network.PacketModWrenchBlock;
import mekanism.common.item.ItemConfigurator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;

/**
 * A wrench in another team's FTB Chunks claim needs the claim's break right: sneak-wrenching never hands the visitor
 * the owner's machine, through the block-use event (Mekanism, with the claim open to interaction) or through
 * PneumaticCraft's own wrench packet (default claim). The same wrench still dismantles once the chunk is unclaimed.
 * One batch per test: a claim covers a whole chunk, which tests of the same batch would share.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class WrenchClaimGameTests {
    private static final String MEK_BATCH = "wrench_claim_mekanism";
    private static final String PNC_BATCH = "wrench_claim_pneumaticcraft";
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);

    private WrenchClaimGameTests() {
    }

    @GameTest(template = "platform", batch = MEK_BATCH)
    public static void aVisitorCannotDismantleAMekanismMachineInAClaimOpenToInteraction(GameTestHelper helper) {
        Claim claim = Claim.of(helper, "mek_owner");
        claim.team.setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PUBLIC);
        Block cube = block("mekanism:basic_energy_cube");
        helper.setBlock(MACHINE, cube);
        FakePlayer visitor = visitor(helper, "mek_visitor", stack("mekanism:configurator"));
        ItemStack configurator = visitor.getMainHandItem();
        ((ItemConfigurator) configurator.getItem()).setMode(configurator, visitor, ItemConfigurator.ConfiguratorMode.WRENCH);

        sneakUse(helper, visitor);
        boolean keptInClaim = helper.getBlockState(MACHINE).is(cube);
        claim.release();
        sneakUse(helper, visitor);
        boolean dismantledOutside = !helper.getBlockState(MACHINE).is(cube);

        helper.assertTrue(keptInClaim, "the machine stays in the claim");
        helper.assertTrue(dismantledOutside, "the same wrench dismantles it outside a claim");
        helper.succeed();
    }

    @GameTest(template = "platform", batch = PNC_BATCH)
    public static void aVisitorCannotDismantleAPneumaticCraftMachineInADefaultClaim(GameTestHelper helper) {
        Claim claim = Claim.of(helper, "pnc_owner");
        Block compressor = block("pneumaticcraft:air_compressor");
        helper.setBlock(MACHINE, compressor);
        FakePlayer visitor = visitor(helper, "pnc_visitor", stack("create:wrench"));
        PacketModWrenchBlock packet = PacketModWrenchBlock.forSide(helper.absolutePos(MACHINE), InteractionHand.MAIN_HAND, Direction.UP);

        PacketModWrenchBlock.handle(packet, contextOf(visitor));
        boolean keptInClaim = helper.getBlockState(MACHINE).is(compressor);
        claim.release();
        PacketModWrenchBlock.handle(packet, contextOf(visitor));
        boolean dismantledOutside = !helper.getBlockState(MACHINE).is(compressor);

        helper.assertTrue(keptInClaim, "the machine stays in the claim");
        helper.assertTrue(dismantledOutside, "the same wrench dismantles it outside a claim");
        helper.succeed();
    }

    private record Claim(Team team, ChunkTeamData data, ChunkDimPos chunk, CommandSourceStack source) {
        static Claim of(GameTestHelper helper, String ownerName) {
            FakePlayer owner = known(helper, ownerName);
            Team team = FTBTeamsAPI.api().getManager().getTeamForPlayerID(owner.getUUID()).orElseThrow();
            ChunkTeamData data = FTBChunksAPI.api().getManager().getOrCreateData(team);
            ChunkDimPos chunk = new ChunkDimPos(helper.getLevel().dimension(), new ChunkPos(helper.absolutePos(MACHINE)));
            CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack();
            if (!data.claim(source, chunk, false).isSuccess()) {
                helper.fail("could not claim " + chunk);
            }
            return new Claim(team, data, chunk, source);
        }

        void release() {
            data.unclaim(source, chunk, false);
        }
    }

    /** FTB Teams knows players from their login; fake players never log in. */
    private static FakePlayer known(GameTestHelper helper, String name) {
        FakePlayer player = TutorialEngineGameTests.player(helper, name);
        ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedIn(player, player.getUUID(), name);
        return player;
    }

    private static FakePlayer visitor(GameTestHelper helper, String name, ItemStack wrench) {
        FakePlayer visitor = known(helper, name);
        visitor.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        visitor.setShiftKeyDown(true);
        return visitor;
    }

    private static void sneakUse(GameTestHelper helper, FakePlayer player) {
        BlockPos pos = helper.absolutePos(MACHINE);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static IPayloadContext contextOf(FakePlayer player) {
        return (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[]{IPayloadContext.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("player")) {
                        return player;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
    }

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }
}
