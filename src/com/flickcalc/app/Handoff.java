package com.flickcalc.app;

/**
 * Decides who passes a background result to the screen, so that exactly one side does: the screen
 * thread if it is still waiting when the work ends, otherwise the worker. No Android dependencies.
 */
public final class Handoff {
    private boolean waiting, finished;

    public Handoff(boolean screenWaits) { waiting = screenWaits; }

    /** Worker, when the work is done: true if the worker must send the result over. */
    public synchronized boolean workerMustPost() {
        finished = true;
        return !waiting;
    }

    /**
     * Screen thread, when it has waited long enough: true if it can leave the result to the
     * worker, false if the work has just ended and the screen thread still has to deliver it.
     */
    public synchronized boolean giveUp() {
        if (finished) return false;
        waiting = false;
        return true;
    }
}
