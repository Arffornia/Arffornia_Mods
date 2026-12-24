package fr.thegostsniperfr.arffornia.multiblock;

import fr.thegostsniperfr.arffornia.multiblock.Materials.Craft;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaterialsTest {
    private static final Map<String, Craft<String>> CRAFTS = Map.of(
            "casing", craft(4, "iron", "stone", "iron", "stone", "stone", "iron", "stone", "iron"),
            "port", craft(1, "hopper", "casing"),
            "table", new Craft<>(1, List.of(List.of("oak", "birch"), List.of("oak", "birch"))),
            "egg", craft(1, "hen"),
            "hen", craft(1, "egg"));

    private static Craft<String> craft(int made, String... parts) {
        return new Craft<>(made, List.of(parts).stream().map(List::of).toList());
    }

    private static Map<String, Integer> gather(Map<String, Integer> wanted, Map<String, Integer> stock) {
        return Materials.toGather(wanted, item -> stock.getOrDefault(item, 0), item -> Optional.ofNullable(CRAFTS.get(item)));
    }

    @Test
    void roundsUpToWholeCrafts() {
        assertEquals(Map.of("iron", 8, "stone", 8), gather(Map.of("casing", 5), Map.of()));
    }

    @Test
    void sharesOneRoundingBetweenABlockAndThePartsMadeOfIt() {
        assertEquals(Map.of("iron", 4, "stone", 4, "hopper", 1), gather(Map.of("casing", 3, "port", 1), Map.of()));
    }

    @Test
    void craftsOnlyWhatThePlayerLacks() {
        assertEquals(Map.of("iron", 4, "stone", 4), gather(Map.of("casing", 7), Map.of("casing", 3)));
    }

    @Test
    void usesACarriedPartOnce() {
        assertEquals(Map.of("hopper", 1, "iron", 4, "stone", 4), gather(Map.of("casing", 1, "port", 1), Map.of("casing", 1)));
    }

    @Test
    void asksNothingWhenEveryBlockIsCarried() {
        assertEquals(Map.of(), gather(Map.of("casing", 7, "port", 1), Map.of("casing", 7, "port", 1)));
    }

    @Test
    void countsAMaterialInFullWhateverThePlayerHasOfIt() {
        assertEquals(Map.of("iron", 4, "stone", 4), gather(Map.of("casing", 1), Map.of("iron", 3)));
    }

    @Test
    void takesTheAcceptedItemThePlayerHasMostOf() {
        assertEquals(Map.of("birch", 2), gather(Map.of("table", 1), Map.of("oak", 1, "birch", 5)));
    }

    @Test
    void endsWhenTwoRecipesMakeEachOther() {
        assertEquals(Map.of("egg", 1), gather(Map.of("egg", 1), Collections.emptyMap()));
    }
}
