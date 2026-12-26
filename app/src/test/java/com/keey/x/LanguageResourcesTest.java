package com.keey.x;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import static org.junit.Assert.*;

public class LanguageResourcesTest {
    private static final Pattern ARGUMENT = Pattern.compile("%(?:[0-9]+\\$)?[-+# 0,(]*[0-9]*(?:\\.[0-9]+)?[a-zA-Z]");

    private Map<String,List<String>> signatures(String folder) throws Exception {
        File[] files = new File("src/main/res",folder).listFiles((dir,name) -> name.endsWith(".xml"));
        assertNotNull(files);
        Map<String,List<String>> result = new TreeMap<>();
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        for (File file : files) {
            NodeList strings = factory.newDocumentBuilder().parse(file).getElementsByTagName("string");
            for (int i=0; i<strings.getLength(); i++) {
                Element entry = (Element) strings.item(i);
                if ("false".equals(entry.getAttribute("translatable"))) continue;
                String name = entry.getAttribute("name");
                List<String> arguments = new ArrayList<>();
                Matcher matcher = ARGUMENT.matcher(entry.getTextContent().replace("%%",""));
                while (matcher.find()) arguments.add(matcher.group());
                if (arguments.stream().allMatch(arg -> arg.contains("$"))) Collections.sort(arguments);
                assertNull(name, result.put(name, arguments));
            }
        }
        assertTrue(result.containsKey("music_mode_summary"));
        return result;
    }

    @Test public void englishAndIndonesianExposeMatchingFormatArguments() throws Exception {
        assertEquals(signatures("values"),signatures("values-id"));
    }
}
