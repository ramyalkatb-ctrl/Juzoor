package com.ramyelbanna.juzoor.core;

import java.util.Locale;

/**
 * Juzoor 5.7.2 - decides whether a hooking framework is loaded into the
 * current process.
 *
 * <p>The guard reads {@code /proc/self/maps}, which lists only the libraries
 * and files mapped by Juzoor itself.  That is the meaningful anti-tamper
 * signal: a Frida agent or an Xposed bridge mapped into this process can read
 * and modify Juzoor's code.  A Frida server, an Xposed manager or a root
 * framework installed elsewhere on the device is not evidence that Juzoor is
 * being instrumented, and on a root-enabled modding phone it is expected.</p>
 *
 * <p>5.7.2 also removed two substring checks that produced false positives:
 * the old marker {@code "gum"} matched ordinary libraries such as
 * {@code libgumbo.so}, and the old {@code /proc/net/tcp} search for the hex
 * digits {@code 69A2} matched any unrelated connection whose address happened
 * to contain those digits (for example 162.105.x.x).  Either one showed the
 * black security screen and killed the app.</p>
 *
 * <p>The helper stays Android-free so the matching rules are covered by a
 * normal JVM unit test.</p>
 */
public final class InstrumentationCheck {

    private InstrumentationCheck() {
    }

    /**
     * Returns {@code "frida"} or {@code "xposed"} when a known instrumentation
     * library appears in a {@code /proc/self/maps} snapshot, otherwise null.
     */
    public static String reason(String maps) {
        if (maps == null || maps.isEmpty()) return null;
        String lower = maps.toLowerCase(Locale.US);
        if (lower.contains("frida") || lower.contains("linjector")) return "frida";
        if (lower.contains("xposed") || lower.contains("lsposed")
                || lower.contains("edxp") || lower.contains("substrate")) {
            return "xposed";
        }
        return null;
    }
}
