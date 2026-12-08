package fr.thegostsniperfr.arffornia.client.defaults;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModSettingDefaultsTest {
    private final List<String> ran = new ArrayList<>();

    private ModSettingDefaults.Default recorded(String id, String modId) {
        return new ModSettingDefaults.Default(id, modId, () -> ran.add(id));
    }

    @Test
    void applyPending_runsAndRecordsDefaultsOfLoadedMods() {
        Set<String> applied = new LinkedHashSet<>();

        ModSettingDefaults.applyPending(List.of(recorded("a.x", "a"), recorded("b.y", "b")), applied, "a"::equals);

        assertEquals(List.of("a.x"), ran);
        assertEquals(Set.of("a.x"), applied);
    }

    @Test
    void applyPending_neverRunsADefaultTwice() {
        Set<String> applied = new LinkedHashSet<>(Set.of("a.x"));

        ModSettingDefaults.applyPending(List.of(recorded("a.x", "a")), applied, mod -> true);

        assertEquals(List.of(), ran);
    }

    @Test
    void applyPending_recordsAFailedDefaultSoItIsNotRetried() {
        Set<String> applied = new LinkedHashSet<>();
        ModSettingDefaults.Default broken = new ModSettingDefaults.Default("a.x", "a", () -> {
            throw new NoSuchMethodError("EmoteConfig.wheelSlot");
        });

        ModSettingDefaults.applyPending(List.of(broken, recorded("a.y", "a")), applied, mod -> true);

        assertEquals(Set.of("a.x", "a.y"), applied);
    }

    @Test
    void parse_readsOneIdPerLineAndSkipsBlanks() {
        Set<String> ids = ModSettingDefaults.parse(List.of("playeremotes.wheel", "", "  ftbchunks.minimap_corner  "));

        assertEquals(Set.of("playeremotes.wheel", "ftbchunks.minimap_corner"), ids);
    }

    @Test
    void emoteWheel_holdsEightDistinctSoloEmotes() {
        List<String> partnerEmotes = List.of("hug", "high_five", "high_five_sport", "fusion_dance");

        assertEquals(8, EmoteWheelDefault.WHEEL.stream().distinct().filter(e -> !partnerEmotes.contains(e)).count());
    }
}
