package fr.thegostsniperfr.arffornia.client.guide;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LessonNotesTest {
    @Test
    void namesThatWouldTouchAreMovedApart() {
        assertEquals(List.of(10F, 54F), LessonNotes.spread(List.of(10F, 20F), List.of(40F, 40F), 0, 200));
    }

    @Test
    void namesStayInsideTheView() {
        assertEquals(List.of(16F, 60F), LessonNotes.spread(List.of(90F, 95F), List.of(40F, 40F), 0, 100));
    }
}
