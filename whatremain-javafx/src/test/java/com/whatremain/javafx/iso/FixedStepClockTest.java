package com.whatremain.javafx.iso;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixedStepClockTest {

    @Test
    void accumulatesSubStepAlphaAndClampsSpiralOfDeath() {
        FixedStepClock clock = new FixedStepClock();

        // Initial pulse primes clock without advancing logic
        FixedStepClock.StepResult init = clock.onPulse(1_000_000_000L);
        assertTrue(init.initialPulse());
        assertEquals(0, init.stepsToExecute());

        // Half of a 60Hz frame (~8.333ms) -> 0 steps, alpha = 0.5
        long halfFrameNanos = Math.round((FixedStepClock.FIXED_DT * 0.5) * 1e9);
        FixedStepClock.StepResult half = clock.onPulse(1_000_000_000L + halfFrameNanos);
        assertFalse(half.initialPulse());
        assertEquals(0, half.stepsToExecute());
        assertEquals(0.5, half.interpolationAlpha(), 1e-4);

        // Another full 60Hz frame (16.667ms) -> total 1.5 steps -> 1 step executed, alpha = 0.5
        long oneFrameNanos = Math.round(FixedStepClock.FIXED_DT * 1e9);
        FixedStepClock.StepResult next = clock.onPulse(1_000_000_000L + halfFrameNanos + oneFrameNanos);
        assertEquals(1, next.stepsToExecute());
        assertEquals(0.5, next.interpolationAlpha(), 1e-4);
        assertFalse(next.spiralClamped());

        // Huge OS stall (2.5 seconds) -> clamped to MAX_STEPS_PER_FRAME and accumulator drained
        FixedStepClock.StepResult stall = clock.onPulse(1_000_000_000L + halfFrameNanos + oneFrameNanos + 2_500_000_000L);
        assertEquals(FixedStepClock.MAX_STEPS_PER_FRAME, stall.stepsToExecute());
        assertTrue(stall.spiralClamped());
        assertEquals(0.0, stall.interpolationAlpha(), 1e-6);
    }
}
