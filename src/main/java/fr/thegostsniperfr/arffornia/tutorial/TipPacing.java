package fr.thegostsniperfr.arffornia.tutorial;

/** When a field guide tip may show (spec 023): high-priority tips at once, normal ones 2 minutes after the previous tip. */
public final class TipPacing {
    public static final long NORMAL_GAP_MS = 2 * 60 * 1000L;

    private TipPacing() {
    }

    public static boolean mayShow(TutorialStep.Priority priority, long lastTipAt, long now) {
        return priority == TutorialStep.Priority.HIGH || now - lastTipAt >= NORMAL_GAP_MS;
    }
}
