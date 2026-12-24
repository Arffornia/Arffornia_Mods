package fr.thegostsniperfr.arffornia.earlywindow;

/**
 * Work that holds the window's GL context on the paint thread, until Minecraft takes the window. FML cancels its paint
 * task, but one that had started and not yet reached FML's own lock would take the context back: BadAccess, and the
 * driver crashes. Here the last paint ends first and no other starts.
 */
final class PaintTurn {
    private boolean over;

    synchronized void run(Runnable work) {
        if (!over) work.run();
    }

    synchronized void end() {
        over = true;
    }

    synchronized boolean isOver() {
        return over;
    }
}
