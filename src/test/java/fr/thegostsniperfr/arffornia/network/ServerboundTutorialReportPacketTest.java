package fr.thegostsniperfr.arffornia.network;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServerboundTutorialReportPacketTest {
    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({
            "screen_opened, viewer, true",
            "cinematic_done, '', true",
            "confirm, '', true",
            "milestone_delivered, '', false",
            "item_crafted, '', false",
            "unknown, '', false",
            "screen_opened, ../../etc, false",
            "screen_opened, Viewer, false"
    })
    void clientReport_isAcceptedOnlyForClientTriggersAndPlainScreenIds(String trigger, String screen, boolean accepted) {
        assertEquals(accepted, ServerboundTutorialReportPacket.valid(trigger, screen));
    }
}
