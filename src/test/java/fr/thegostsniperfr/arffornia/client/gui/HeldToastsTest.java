package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.client.gui.components.toasts.Toast;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeldToastsTest {
    private static Toast toast() {
        return (graphics, component, shownFor) -> Toast.Visibility.HIDE;
    }

    @Test
    void waitWhileTheLaunchPostIsOpenThenComeOnceInOrder() {
        Toast first = toast(), second = toast();
        assertTrue(HeldToasts.hold(first, true));
        assertTrue(HeldToasts.hold(second, true));

        assertEquals(List.of(), HeldToasts.release(true));
        assertEquals(List.of(first, second), HeldToasts.release(false));
        assertEquals(List.of(), HeldToasts.release(false));
    }

    @Test
    void areLeftToTheGameWithNoLaunchPostOpen() {
        assertFalse(HeldToasts.hold(toast(), false));
    }

    @Test
    void knowOurScreensFromTheGamesAndOtherMods() {
        assertTrue(HeldToasts.isOurs(fr.thegostsniperfr.arffornia.client.gui.ArfKit.class));
        assertFalse(HeldToasts.isOurs(net.minecraft.client.gui.screens.ChatScreen.class));
    }
}
