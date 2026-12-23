package fr.thegostsniperfr.arffornia.progression;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MilestoneAnnouncementTest {
    private static final ProgressionModel MODEL = new ProgressionModel(1, "e", Map.of(
            "steam", new ProgressionModel.Rule(1, List.of(), Map.of("en", "Steam power", "fr", "Vapeur"), "", Map.of(), List.of())));

    private static String titleIn(Component message) {
        Object title = ((TranslatableContents) message.getContents()).getArgs()[1];
        return ((Component) title).getString();
    }

    @Test
    void namesTheMilestoneInEachRecipientLanguage() {
        Component french = MilestoneAnnouncement.messageFor(Component.literal("Steve"), MODEL, "steam", "Steam power", "fr_fr");
        Component english = MilestoneAnnouncement.messageFor(Component.literal("Steve"), MODEL, "steam", "Vapeur", "en_us");

        assertEquals(List.of("Vapeur", "Steam power"), List.of(titleIn(french), titleIn(english)));
    }

    @Test
    void fallsBackToEnglishForALanguageTheModelLacks() {
        Component german = MilestoneAnnouncement.messageFor(Component.literal("Steve"), MODEL, "steam", "Vapeur", "de_de");

        assertEquals("Steam power", titleIn(german));
    }

    @Test
    void usesTheFetchedNameForAMilestoneTheModelDoesNotKnow() {
        Component message = MilestoneAnnouncement.messageFor(Component.literal("Steve"), MODEL, "unknown", "Vapeur", "fr_fr");

        assertEquals("Vapeur", titleIn(message));
    }
}
