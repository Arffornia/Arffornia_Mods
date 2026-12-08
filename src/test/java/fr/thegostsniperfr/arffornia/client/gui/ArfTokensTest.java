package fr.thegostsniperfr.arffornia.client.gui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArfTokensTest {
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^}]*)}");
    private static final Pattern VAR = Pattern.compile("--arf-([a-z0-9-]+)\\s*:\\s*([^;]+);");

    private static String css(String name) throws IOException {
        try (InputStream in = ArfTokensTest.class.getResourceAsStream("/tokens/" + name)) {
            assertTrue(in != null, "missing src/test/resources/tokens/" + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Map<String, Object> expected() throws IOException {
        String css = css("tokens.css").replaceAll("(?s)/\\*.*?\\*/", "");
        Map<String, Object> out = new LinkedHashMap<>();
        Matcher rule = RULE.matcher(css);
        while (rule.find()) {
            if (rule.group(1).contains("data-theme=\"light\"")) {
                continue;
            }
            Matcher var = VAR.matcher(rule.group(2));
            while (var.find()) {
                out.put(javaName(var.group(1)), javaValue(var.group(2).trim()));
            }
        }
        return out;
    }

    private static String javaName(String token) {
        for (String prefix : new String[] {"color-", "size-"}) {
            if (token.startsWith(prefix)) {
                token = token.substring(prefix.length());
            }
        }
        return token.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "_");
    }

    private static Object javaValue(String value) {
        if (value.matches("#[0-9a-fA-F]{6}")) {
            return 0xFF000000 | Integer.parseInt(value.substring(1), 16);
        }
        Matcher size = Pattern.compile("(\\d+)(px|ms)").matcher(value);
        return size.matches() ? (Object) Integer.parseInt(size.group(1)) : value;
    }

    private static Map<String, Object> actual() throws IllegalAccessException {
        Map<String, Object> out = new TreeMap<>();
        for (Field field : ArfTokens.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && Modifier.isPublic(field.getModifiers())) {
                out.put(field.getName(), field.get(null));
            }
        }
        return out;
    }

    @Test
    void javaTokens_matchTheCopiedWebsiteTokens() throws Exception {
        assertEquals(new TreeMap<>(expected()), actual(),
                "ArfTokens drifted from src/test/resources/tokens/tokens.css: run tools/tokens/gen_arf_tokens.py");
    }

    @Test
    void copiedTokens_nameTheirWebsiteCommit() throws Exception {
        assertTrue(css("tokens.source").matches("Arffornia/Arffornia_Website public/css/tokens.css [0-9a-f]{40}\\s*"),
                "tokens.source must name the website commit the copy comes from");
    }
}
