package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CodeThemeTest {

    @Test
    public void unknownValuesFallBackToDracula() {
        assertEquals(CodeTheme.DRACULA, CodeTheme.id(null));
        assertEquals(CodeTheme.DRACULA, CodeTheme.id("unknown"));
        assertEquals(CodeTheme.MIDNIGHT, CodeTheme.id("midnight"));
        assertEquals(CodeTheme.palette(CodeTheme.DRACULA).text,
                CodeTheme.palette("unknown").text);
    }

    @Test
    public void everyPaletteHasReadableDistinctColours() {
        for (String id : CodeTheme.IDS) {
            CodeTheme.Palette p = CodeTheme.palette(id);
            assertTrue(p.background != p.text);
            assertTrue(p.keyword != p.background);
            assertTrue(p.string != p.background);
            assertTrue(p.comment != p.background);
        }
        assertNotEquals(CodeTheme.palette(CodeTheme.DRACULA).background,
                CodeTheme.palette(CodeTheme.MONOKAI).background);
        assertNotEquals(CodeTheme.palette(CodeTheme.MONOKAI).background,
                CodeTheme.palette(CodeTheme.SOLARIZED).background);
        assertNotEquals(CodeTheme.palette(CodeTheme.SOLARIZED).background,
                CodeTheme.palette(CodeTheme.MIDNIGHT).background);
    }
}
