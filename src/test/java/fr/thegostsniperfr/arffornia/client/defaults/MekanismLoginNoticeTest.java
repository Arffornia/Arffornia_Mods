package fr.thegostsniperfr.arffornia.client.defaults;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MekanismLoginNoticeTest {
    private static final Component MOD = Component.translatable("constants.mekanism.mod_name");

    private static Component logLine(Component text) {
        return Component.translatable("constants.mekanism.log_format", MOD, text).withStyle(ChatFormatting.RED);
    }

    @Test
    void theLineMekanismSendsAtLoginIsRecognised() {
        Component notice = Component.translatable("constants.mekanism.alpha_warning", Component.translatable("constants.mekanism.alpha_warning.here"));

        assertTrue(MekanismLoginNotice.isNotice(logLine(notice.copy().withStyle(ChatFormatting.GRAY))));
    }

    @Test
    void anyOtherLineOfMekanismStays() {
        assertFalse(MekanismLoginNotice.isNotice(logLine(Component.translatable("commands.mekanism.radiation.add"))));
    }

    @Test
    void aPlayerWhoWritesTheSameWordsIsHeard() {
        assertFalse(MekanismLoginNotice.isNotice(Component.literal("Warning: Mekanism is currently in alpha")));
    }
}
