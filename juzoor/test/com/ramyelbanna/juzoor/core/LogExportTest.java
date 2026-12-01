package com.ramyelbanna.juzoor.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class LogExportTest {

    @Test
    public void textKeepsOneLinePerEntry() {
        String out = LogExport.format(LogExport.TXT, Arrays.asList(
                new LogExport.Entry(0L, "INFO", "hello"),
                new LogExport.Entry(1000L, "ERROR", "bad\nthing")));
        assertTrue(out.contains("[INFO   ] hello"));
        assertTrue(out.contains("[ERROR  ] bad\nthing"));
    }

    @Test
    public void jsonEscapesQuotesSlashesAndNewlines() {
        String out = LogExport.format(LogExport.JSON, Collections.singletonList(
                new LogExport.Entry(0L, "WARN", "a \"quote\" \\ and\nnewline")));
        assertTrue(out.startsWith("["));
        assertTrue(out.contains("\\\"quote\\\""));
        assertTrue(out.contains("\\\\ and\\nnewline"));
        assertFalse(out.contains("\"level\":\"WARN\n"));
    }

    @Test
    public void htmlEscapesMarkup() {
        String out = LogExport.format(LogExport.HTML, Collections.singletonList(
                new LogExport.Entry(0L, "SUCCESS", "<script>alert('x') & y</script>")));
        assertTrue(out.contains("<!DOCTYPE html>"));
        assertTrue(out.contains("&lt;script&gt;"));
        assertTrue(out.contains("&#39;x&#39;"));
        assertTrue(out.contains("&amp; y"));
        assertFalse(out.contains("<script>alert"));
    }

    @Test
    public void unknownFormatFallsBackToText() {
        assertTrue(LogExport.format("nope", Collections.singletonList(
                new LogExport.Entry(0L, "DEBUG", "line"))).contains("line"));
        assertTrue(LogExport.mime("nope").startsWith("text/plain"));
        assertTrue(LogExport.extension("nope").equals("txt"));
    }
}
