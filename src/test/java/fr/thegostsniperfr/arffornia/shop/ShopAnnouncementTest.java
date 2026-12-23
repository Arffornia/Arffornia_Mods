package fr.thegostsniperfr.arffornia.shop;

import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShopAnnouncementTest {

    @ParameterizedTest
    @CsvSource({
            "shop, chat.arffornia.shop.purchase",
            "path_level, chat.arffornia.rewards.kit_earned",
            "tutorial, chat.arffornia.rewards.kit_earned"
    })
    void saysHowTheRewardWasObtained(String source, String expectedKey) {
        PendingReward reward = new PendingReward(1, source, List.of(), true, Map.of("en", "Tinkerer"));

        TranslatableContents message = (TranslatableContents) ShopAnnouncement.messageFor("Steve", reward, "en_us").getContents();

        assertEquals(List.of(expectedKey, "Steve", "Tinkerer"), List.of(message.getKey(), message.getArgs()[0], message.getArgs()[1]));
    }
}
