package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** 5.2.0 regression tests for the Smali string obfuscator transform. */
public class PremiumV520Test {

    @Test
    public void encryptsConstStringAndAddsADecoderCall() throws Exception {
        File smali = File.createTempFile("juzoor-strob", ".smali");
        smali.deleteOnExit();
        String source = ".class public Lcom/example/Demo;\n"
                + ".super Ljava/lang/Object;\n\n"
                + ".method public static greet()Ljava/lang/String;\n"
                + "    .locals 1\n"
                + "    const-string v0, \"hello world\"\n"
                + "    return-object v0\n"
                + ".end method\n";
        FileOutputStream out = new FileOutputStream(smali);
        out.write(source.getBytes(StandardCharsets.UTF_8));
        out.close();

        PremiumV520.Transform result = PremiumV520.transform(smali);
        assertEquals(1, result.files);
        assertEquals(1, result.strings);

        String rewritten = ZipUtil.readText(smali);
        assertTrue(rewritten.contains(".locals 1"));
        assertTrue(rewritten.contains("Lcom/juzoor/obf/StringVault;->d"));
        assertTrue(rewritten.contains("move-result-object v0"));
        assertFalse(rewritten.contains("\"hello world\""));
        assertTrue(rewritten.contains(PremiumV520.encrypt("hello world")));
    }

    @Test
    public void rewritesRegisterMethodsWithoutAllocatingARegister() throws Exception {
        File smali = File.createTempFile("juzoor-strob-skip", ".smali");
        smali.deleteOnExit();
        String source = ".class public Lcom/example/Skip;\n"
                + ".super Ljava/lang/Object;\n\n"
                + ".method public static greet(Ljava/lang/String;)V\n"
                + "    .locals 0\n"
                + "    const-string v0, \"safe looking but v0 is the parameter\"\n"
                + "    return-void\n"
                + ".end method\n";
        FileOutputStream out = new FileOutputStream(smali);
        out.write(source.getBytes(StandardCharsets.UTF_8));
        out.close();

        PremiumV520.Transform result = PremiumV520.transform(smali);
        assertEquals(1, result.strings);
        String rewritten = ZipUtil.readText(smali);
        assertFalse(rewritten.contains("\"safe looking but v0 is the parameter\""));
        assertTrue(rewritten.contains("invoke-static {v0}, Lcom/juzoor/obf/StringVault;->d"));
        assertTrue(rewritten.contains(".locals 0"));
    }

    @Test
    public void unescapeHandlesSmaliEscapesAndRejectsUnknownOnes() {
        assertEquals("line\nquote\"slash\\", PremiumV520.unescape("line\\nquote\\\"slash\\\\"));
        assertEquals("\u00e9", PremiumV520.unescape("\\u00e9"));
        assertEquals(null, PremiumV520.unescape("\\q"));
    }
}
