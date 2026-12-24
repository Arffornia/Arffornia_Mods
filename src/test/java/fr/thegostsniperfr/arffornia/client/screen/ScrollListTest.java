package fr.thegostsniperfr.arffornia.client.screen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScrollListTest {
    private static ScrollList dragged() {
        ScrollList list = new ScrollList();
        list.place(0, 0, 100, 3, 10, 30);
        assertTrue(list.pressed(99, 15));
        return list;
    }

    @Test
    void followsTheMouseWhileItsBarIsHeld() {
        ScrollList list = dragged();

        assertTrue(list.dragged(30));

        assertEquals(27, list.first());
    }

    @Test
    void letsGoOfItsBarWhenTheListEmptiesUnderTheMouse() {
        ScrollList list = dragged();
        list.place(0, 0, 100, 1, 18, 0);

        assertFalse(list.dragged(5));

        assertEquals(0, list.first());
    }
}
