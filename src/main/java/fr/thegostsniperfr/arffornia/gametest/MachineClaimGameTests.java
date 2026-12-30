package fr.thegostsniperfr.arffornia.gametest;

import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import fr.thegostsniperfr.arffornia.gametest.WrenchClaimGameTests.Claim;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Machines follow the claim rule FTB Chunks has for pistons. Its own batch: a claim covers a whole chunk. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class MachineClaimGameTests {
    private MachineClaimGameTests() {
    }

    @GameTest(template = "platform", batch = "machine_claim_rules")
    public static void aMachineReachesItsOwnTeamsLandPublicLandAndItsOwnersClaims(GameTestHelper helper) {
        BlockPos target = border(helper);
        BlockPos machine = target.west();
        Claim claim = Claim.of(helper, "rules_owner", target);
        UUID owner = claim.owner().getUUID();
        try {
            helper.assertFalse(MachineClaims.mayReach(helper.getLevel(), machine, target), "another team's machine stays out");
            helper.assertFalse(MachineClaims.mayReach(helper.getLevel(), at(helper, machine), UUID.randomUUID(), target, target), "whoever owns it");
            helper.assertFalse(MachineClaims.mayReach(helper.getLevel(), at(helper, machine), null, machine, target), "one claimed chunk of the box is enough");
            helper.assertFalse(MachineClaims.mayExplode(helper.getLevel(), machine, 2), "no blast beside the claim");
            helper.assertTrue(MachineClaims.mayReach(helper.getLevel(), at(helper, machine), owner, target, target), "the owner's machine reaches it from outside");
            helper.assertFalse(MachineClaims.mayReach(helper.getLevel(), GlobalPos.of(Level.NETHER, target), target), "the same place in another dimension is not the claim");
            helper.assertTrue(MachineClaims.mayReach(helper.getLevel(), target, target.east()), "a machine inside the claim works in it");
            helper.assertTrue(MachineClaims.mayReach(helper.getLevel(), target, machine), "and reaches unclaimed land");
            claim.team().setProperty(FTBChunksProperties.BLOCK_EDIT_MODE, PrivacyMode.PUBLIC);
            helper.assertTrue(MachineClaims.mayReach(helper.getLevel(), machine, target), "a claim open to editing is open to machines");
        } finally {
            claim.release();
        }
        helper.assertTrue(MachineClaims.mayExplode(helper.getLevel(), machine, 2), "the blast is back without the claim");
        helper.succeed();
    }

    private static GlobalPos at(GameTestHelper helper, BlockPos pos) {
        return GlobalPos.of(helper.getLevel().dimension(), pos);
    }

    /** The first block of the chunk east of the platform. */
    private static BlockPos border(GameTestHelper helper) {
        BlockPos platform = helper.absolutePos(BlockPos.ZERO);
        return new BlockPos(((platform.getX() >> 4) + 1) << 4, platform.getY(), platform.getZ());
    }
}
