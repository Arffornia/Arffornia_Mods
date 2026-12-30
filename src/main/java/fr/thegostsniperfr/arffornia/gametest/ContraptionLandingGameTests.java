package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Trains and carts land by the claim of the machine that takes them apart, and never lose what their chests hold. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ContraptionLandingGameTests {
    private ContraptionLandingGameTests() {
    }

    @GameTest(template = "platform", batch = "cart_lands_at_home", timeoutTicks = 3000)
    public static void aCartBuiltOutsideLandsWithItsChestOnItsOwnersLand(GameTestHelper helper) {
        ContraptionLandingScenes.aCartBuiltOutsideLandsWithItsChestOnItsOwnersLand(helper);
    }

    @GameTest(template = "platform", batch = "cart_stays_whole", timeoutTicks = 3000)
    public static void aCartStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(GameTestHelper helper) {
        ContraptionLandingScenes.aCartStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(helper);
    }

    @GameTest(template = "platform", batch = "cart_drops_contents", timeoutTicks = 3000)
    public static void aCartTakenApartInAnotherTeamsClaimDropsWhatItsBlocksHold(GameTestHelper helper) {
        ContraptionLandingScenes.aCartTakenApartInAnotherTeamsClaimDropsWhatItsBlocksHold(helper);
    }

    @GameTest(template = "platform", batch = "train_lands_at_station", timeoutTicks = 3000)
    public static void aTrainAcrossTheBorderOfItsStationsClaimLandsWithItsChest(GameTestHelper helper) {
        ContraptionLandingScenes.aTrainAcrossTheBorderOfItsStationsClaimLandsWithItsChest(helper);
    }

    @GameTest(template = "platform", batch = "train_other_claim", timeoutTicks = 3000)
    public static void aStationDoesNotBuildATrainFromBlocksInAnotherTeamsClaim(GameTestHelper helper) {
        ContraptionLandingScenes.aStationDoesNotBuildATrainFromBlocksInAnotherTeamsClaim(helper);
    }

    @GameTest(template = "platform", batch = "train_stays_whole", timeoutTicks = 3000)
    public static void aTrainStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(GameTestHelper helper) {
        ContraptionLandingScenes.aTrainStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(helper);
    }

    @GameTest(template = "platform", batch = "piston_poles", timeoutTicks = 3000)
    public static void aPistonDoesNotTakeItsPolesFromAnotherTeamsClaim(GameTestHelper helper) {
        ContraptionLandingScenes.aPistonDoesNotTakeItsPolesFromAnotherTeamsClaim(helper);
    }
}
