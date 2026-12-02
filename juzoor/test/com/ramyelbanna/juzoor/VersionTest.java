package com.ramyelbanna.juzoor;

import static org.junit.Assert.assertEquals;

import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.ConversionResult;

import org.junit.Test;

public class VersionTest {

    @Test
    public void releaseVersionIsConsistent() {
        assertEquals("5.4.1", Prefs.VERSION);
        assertEquals("5.4.1", ConversionResult.GENERATOR_VERSION);
    }
}
