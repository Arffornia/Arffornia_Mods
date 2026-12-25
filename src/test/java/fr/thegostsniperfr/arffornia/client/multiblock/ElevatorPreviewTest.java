package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What the action bar tells a player who aims the Space Elevator kit at the ground. */
class ElevatorPreviewTest {
    private static final int BASE_CELLS = 10;

    @ParameterizedTest
    @CsvSource({"0, place", "1, blocked_one", "2, blocked", "200, blocked", "201, no_room", "2500, no_room"})
    void thePlayerIsToldToClearAFewBlocksButToLookElsewhereWhenThereAreHundreds(int inTheWay, String told) {
        List<BlockPos> blocked = Collections.nCopies(inTheWay, BlockPos.ZERO);
        ElevatorSite.Spot spot = new ElevatorSite.Spot(BlockPos.ZERO, 0, new ElevatorSite.Check(blocked, List.of(), List.of(), BASE_CELLS));

        String key = ((TranslatableContents) ElevatorPreview.verdict(spot, true).getContents()).getKey();

        assertEquals("hud.arffornia.elevator_site." + told, key);
    }
}
