package com.ramyelbanna.juzoor.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Regression tests for the 5.7.2 false-positive security screen. */
public class InstrumentationCheckTest {

    @Test
    public void detectsFridaMappedIntoTheProcess() {
        String maps = "7f00-7f01 r-xp 00000000 fd:00 42 /data/local/tmp/libfrida-gadget.so\n";
        assertEquals("frida", InstrumentationCheck.reason(maps));
        assertEquals("frida", InstrumentationCheck.reason(
                "7f02-7f03 r-xp 00000000 fd:00 43 /data/local/tmp/frida-agent-64.so\n"));
    }

    @Test
    public void detectsXposedMappedIntoTheProcess() {
        assertEquals("xposed", InstrumentationCheck.reason(
                "7f04-7f05 r-xp 00000000 fd:00 44 /system/framework/libxposed.so\n"));
        assertEquals("xposed", InstrumentationCheck.reason(
                "7f06-7f07 r-xp 00000000 fd:00 45 /data/adb/modules/lsposed/lib/liblsposed.so\n"));
    }

    @Test
    public void ordinaryLibrariesAreNotInstrumentation() {
        // 5.7.2: the old "gum" substring matched libgumbo.so and several
        // other normal system libraries, which closed the app on a clean
        // device. Only actual hooking libraries may match.
        String maps = "7f00-7f01 r--p 00000000 fd:00 10 /system/lib64/libgumbo.so\n"
                + "7f02-7f03 r-xp 00000000 fd:00 11 /system/lib64/libgui.so\n"
                + "7f04-7f05 r-xp 00000000 fd:00 12 /system/lib64/libgadget_support.so\n"
                + "7f06-7f07 r--p 00000000 fd:00 13 /data/app/~~a==/com.ramyelbanna.juzoor-1/base.apk\n";
        assertNull(InstrumentationCheck.reason(maps));
    }

    @Test
    public void emptyMapsAreClean() {
        assertNull(InstrumentationCheck.reason(null));
        assertNull(InstrumentationCheck.reason(""));
    }
}
