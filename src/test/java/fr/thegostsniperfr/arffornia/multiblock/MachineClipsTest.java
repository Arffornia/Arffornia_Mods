package fr.thegostsniperfr.arffornia.multiblock;

import org.junit.jupiter.api.Test;
import software.bernie.geckolib.animation.RawAnimation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MachineClipsTest {
    private static final String WORKING = "animation.kiln.working";
    private static final String STOP = "animation.kiln.stop";
    private static final String IDLE = "animation.kiln.idle";

    private final MachineClips clips = new MachineClips("kiln", true);
    private final RawAnimation rest = clips.next(null, null, false, false, false);
    private final RawAnimation run = clips.next(rest, IDLE, true, false, false);

    @Test
    void a_machine_back_at_work_during_its_stop_clip_starts_again_once_it_ends() {
        RawAnimation stopping = clips.next(run, STOP, true, false, false);
        RawAnimation ended = clips.next(stopping, IDLE, true, false, false);

        assertEquals(run, stopping, "the stop clip should end first");
        assertNotEquals(run, ended, "GeckoLib does not replay an animation equal to the current one");
        assertEquals(run, clips.next(ended, IDLE, true, false, false));
    }

    @Test
    void a_craft_that_ends_as_a_loop_begins_stops_without_one_more_loop() {
        RawAnimation late = clips.next(run, WORKING, false, false, false);
        RawAnimation justBegun = clips.next(run, WORKING, false, false, true);

        assertEquals(run, late, "in the middle of a loop, the loop ends first");
        assertNotEquals(run, justBegun);
        assertEquals(justBegun, clips.next(justBegun, STOP, false, false, false));
    }

    @Test
    void a_machine_its_full_output_stops_jams_then_stays_blocked() {
        RawAnimation jam = clips.next(run, STOP, false, true, false);

        assertNotEquals(run, jam);
        assertEquals(jam, clips.next(jam, "animation.kiln.blocked", false, true, false));
        assertEquals(rest, clips.next(jam, "animation.kiln.blocked", false, false, false));
    }
}
