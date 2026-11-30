package com.vandorlabs.physics;

import java.util.Locale;

public final class FlightKeyboardControlsTest {
    private static final double RESPONSE = 2;
    private static final int RELEASE_AT = 8;

    public static void main(String[] args) {
        checkInputOrdering();
        float delayedBefore = oldTap(RELEASE_AT);
        float single = delayedTap(1);
        float doubleSample = delayedTap(2);
        require(delayedBefore > 50 && close(single, 1.35F) && close(doubleSample, 4.05F),
                "a short press must apply one roll step per fresh sample, with no late-release roll");

        float oldHeld = 0, newHeld = 0, oldRate = 0, newRate = 0;
        FlightKeyboardControls keyboard = new FlightKeyboardControls();
        for (int step = 0; step < 55; step++) {
            keyboard.receive(0, 1);
            keyboard.advance(true);
            oldRate = oldRate(oldRate, 1);
            newRate = AircraftAttitude.rollRate(newRate, keyboard.strafe(), RESPONSE);
            oldHeld += oldRate;
            newHeld += newRate;
        }
        require(close(oldHeld, newHeld) && newHeld > 360, "fresh sustained control retains full rolling authority");
        float stableBank = newHeld;
        float oldExtra = 0;
        for (int step = 0; step < RELEASE_AT; step++) {
            keyboard.advance(true);
            oldRate = oldRate(oldRate, 1);
            newRate = AircraftAttitude.rollRate(newRate, keyboard.strafe(), RESPONSE);
            oldExtra += oldRate;
            newHeld += newRate;
        }
        keyboard.receive(0, 0);
        for (int step = 0; step < 8; step++) {
            keyboard.advance(true);
            oldRate = oldRate(oldRate, 0);
            newRate = AircraftAttitude.rollRate(newRate, keyboard.strafe(), RESPONSE);
            oldExtra += oldRate;
            require(newRate == 0, "accepted neutral immediately removes residual roll velocity");
        }
        require(close(newHeld - stableBank, (float)(FlightTuning.ROLL_RATE
                * (FlightTuning.ROLL_SHARE + FlightTuning.ROLL_SHARE_PER_RESPONSE * RESPONSE))),
                "a delayed release after a steady hold crosses at most one missing sample");
        System.out.printf(Locale.ROOT, "Flight keyboard PASS delayed release across 8 server ticks: one sample %.2f -> %.2f deg, "
                + "two samples %.2f -> %.2f deg, 55 sustained steps %.2f -> %.2f deg, extra roll after held input %.2f -> %.2f deg%n",
                delayedBefore, single, delayedBefore, doubleSample, oldHeld, stableBank, oldExtra, newHeld - stableBank);
    }

    private static void checkInputOrdering() {
        FlightKeyboardControls keyboard = new FlightKeyboardControls();
        keyboard.receive(1, -1);
        keyboard.receive(0, 0);
        keyboard.receive(0, 0);
        keyboard.advance(true);
        require(keyboard.forward() == 1 && keyboard.strafe() == -1, "batched press survives multiple neutral samples");
        keyboard.advance(true);
        require(keyboard.forward() == 0 && keyboard.strafe() == 0, "a batched tap is consumed exactly once");

        keyboard.receive(1, 1);
        keyboard.advance(true);
        keyboard.receive(1, -1);
        keyboard.receive(1, 0);
        keyboard.advance(true);
        require(keyboard.forward() == 1 && keyboard.strafe() == -1, "reversing roll does not cancel sustained pitch");
        keyboard.receive(1, 0);
        keyboard.advance(false);
        require(keyboard.forward() == 0 && keyboard.strafe() == 0, "flight handover clears all attitude input");
        keyboard.advance(true);
        require(keyboard.forward() == 0 && keyboard.strafe() == 0, "flight handover does not replay a pending press");

        for (int step = 0; step < 3; step++) {
            keyboard.receive(0, -1);
            keyboard.advance(true);
            require(keyboard.strafe() == -1, "steady input is applied at each delivered sample");
            keyboard.advance(true);
            require(keyboard.strafe() == (step == 2 ? -1 : 0), "only a confirmed hold bridges a missing sample");
        }
        keyboard.receive(0, 0);
        keyboard.advance(true);
        require(keyboard.strafe() == 0, "an explicit release always takes precedence over the steady-hold bridge");
    }

    private static float delayedTap(int pressSamples) {
        FlightKeyboardControls keyboard = new FlightKeyboardControls();
        float total = 0, rate = 0;
        for (int step = 0; step < RELEASE_AT + 8; step++) {
            if (step < pressSamples) keyboard.receive(0, 1);
            if (step == RELEASE_AT) keyboard.receive(0, 0);
            keyboard.advance(true);
            rate = AircraftAttitude.rollRate(rate, keyboard.strafe(), RESPONSE);
            total += rate;
        }
        return total;
    }

    private static float oldTap(int heldTicks) {
        float total = 0, rate = 0;
        for (int step = 0; step < heldTicks + 8; step++) {
            rate = oldRate(rate, step < heldTicks ? 1 : 0);
            total += rate;
        }
        return total;
    }

    private static float oldRate(float current, int steer) {
        float target = FlightTuning.ROLL_RATE * steer
                * (float)(FlightTuning.ROLL_SHARE + FlightTuning.ROLL_SHARE_PER_RESPONSE * RESPONSE);
        float step = steer == 0 ? 2.25F : 1.35F;
        return current + Math.max(-step, Math.min(step, target - current));
    }

    private static boolean close(float a, float b) { return Math.abs(a - b) < .01F; }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private FlightKeyboardControlsTest() {}
}
