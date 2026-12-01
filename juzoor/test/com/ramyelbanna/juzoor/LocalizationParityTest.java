package com.ramyelbanna.juzoor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

/** 5.2.0 guard: English and Arabic resources must stay in exact parity. */
public class LocalizationParityTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[a-zA-Z]");

    @Test
    public void englishAndArabicHaveTheSameKeysAndPlaceholders() throws Exception {
        Map<String, String> en = read(new File("res/values/strings.xml"));
        Map<String, String> ar = read(new File("res/values-ar/strings.xml"));
        assertEquals("missing Arabic keys: " + difference(en.keySet(), ar.keySet()),
                en.keySet(), ar.keySet());
        for (String key : en.keySet()) {
            assertEquals("placeholder mismatch for " + key,
                    placeholders(en.get(key)), placeholders(ar.get(key)));
        }
        assertTrue("expected a non-trivial resource set", en.size() > 900);
    }

    private static Map<String, String> read(File file) throws Exception {
        assertTrue("missing " + file.getAbsolutePath(), file.isFile());
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
        NodeList nodes = doc.getElementsByTagName("string");
        Map<String, String> out = new HashMap<>();
        Set<String> duplicates = new HashSet<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element element = (Element) nodes.item(i);
            String name = element.getAttribute("name");
            if (out.put(name, element.getTextContent()) != null) duplicates.add(name);
        }
        assertTrue("duplicate string keys in " + file.getName() + ": " + duplicates,
                duplicates.isEmpty());
        return out;
    }

    private static List<String> placeholders(String value) {
        List<String> out = new ArrayList<>();
        Matcher matcher = PLACEHOLDER.matcher(value);
        while (matcher.find()) out.add(matcher.group());
        return out;
    }

    private static Set<String> difference(Set<String> left, Set<String> right) {
        Set<String> out = new HashSet<>(left);
        out.removeAll(right);
        return out;
    }
}
