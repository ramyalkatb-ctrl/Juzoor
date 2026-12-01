package com.ramyelbanna.juzoor.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LogManagerTest {

    @Test
    public void trialStaysCappedNoMatterWhichMaximumIsChosen() {
        assertEquals(LogManager.TRIAL_MAX, LogManager.capacityFor(false, 0));
        assertEquals(LogManager.TRIAL_MAX, LogManager.capacityFor(false, 5000));
    }

    @Test
    public void premiumHonoursTheConfiguredMaximum() {
        assertEquals(1000, LogManager.capacityFor(true, 1000));
        assertEquals(5000, LogManager.capacityFor(true, 5000));
        assertEquals(LogManager.MAX, LogManager.capacityFor(true, 0));
    }
}
