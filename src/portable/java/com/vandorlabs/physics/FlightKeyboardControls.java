package com.vandorlabs.physics;

/** Samples the two attitude axes independently, with bounded authority across packet gaps. */
public final class FlightKeyboardControls {
    private final Axis pitch = new Axis();
    private final Axis roll = new Axis();

    public void receive(int forward, int strafe) {
        pitch.receive(forward);
        roll.receive(strafe);
    }

    public void advance(boolean piloting) {
        if (piloting) {
            pitch.advance();
            roll.advance();
        } else {
            clear();
        }
    }

    public int forward() { return pitch.applied; }
    public int strafe() { return roll.applied; }

    public void clear() {
        pitch.clear();
        roll.clear();
    }

    private static final class Axis {
        private static final int STEADY_STEPS = 3;
        private int held, tap, heldSteps, applied;
        private boolean fresh, heldApplied, bridge, gap;

        void receive(int direction) {
            if (direction != held) {
                // Preserve a tap whose press and release arrived before the same simulation step.
                if (held != 0 && !heldApplied) tap = held;
                held = direction;
                heldSteps = 0;
                heldApplied = bridge = false;
            }
            fresh = true;
        }

        void advance() {
            applied = 0;
            if (fresh) {
                if (held == 0) {
                    applied = tap;
                } else {
                    applied = held;
                    heldApplied = true;
                    if (heldSteps < STEADY_STEPS) heldSteps++;
                    bridge = heldSteps == STEADY_STEPS;
                }
            } else if (bridge) {
                // A steady hold can cross one missing sample. A tap never earns an extra step.
                applied = held;
                bridge = false;
            } else if (gap) {
                heldSteps = 0;
            }
            gap = !fresh;
            fresh = false;
            tap = 0;
        }

        void clear() {
            held = tap = heldSteps = applied = 0;
            fresh = heldApplied = bridge = gap = false;
        }
    }
}
