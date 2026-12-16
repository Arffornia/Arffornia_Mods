package fr.thegostsniperfr.arffornia.client.screen.diagram;

/** How a step of a machine diagram is drawn: waiting, running now, finished this cycle, or stuck. */
public enum StepState {
    IDLE, ACTIVE, DONE, BLOCKED
}
