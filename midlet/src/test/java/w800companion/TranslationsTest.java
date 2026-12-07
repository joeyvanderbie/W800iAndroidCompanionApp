package w800companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.After;
import org.junit.Test;

/** Every T.t("...") text in the MIDlet sources must have a Dutch translation. */
public class TranslationsTest {

    /** T.t("a" + "b") or T.t("a"): string literals, possibly concatenated over lines. */
    private static final Pattern CALL = Pattern.compile("T\\.t\\(((?:\\s*\"(?:[^\"\\\\]|\\\\.)*\"\\s*\\+?)+)\\)");
    private static final Pattern LITERAL = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");

    @After
    public void english() {
        T.setLocale(null);
    }

    private static List<String> textsInSources() throws IOException {
        Path src = Paths.get(System.getProperty("midletSources", "src/main/java"));
        List<String> texts = new ArrayList<String>();
        try (Stream<Path> files = Files.walk(src)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java") && !f.getFileName().toString().equals("T.java"))::iterator) {
                String code = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                Matcher call = CALL.matcher(code);
                while (call.find()) {
                    StringBuilder text = new StringBuilder();
                    Matcher lit = LITERAL.matcher(call.group(1));
                    while (lit.find()) {
                        text.append(lit.group(1).replace("\\\"", "\"").replace("\\n", "\n"));
                    }
                    texts.add(text.toString());
                }
            }
        }
        return texts;
    }

    @Test
    public void everyTextHasADutchTranslation() throws IOException {
        List<String> texts = textsInSources();
        assertTrue("expected many translatable texts, found " + texts.size(), texts.size() > 80);
        List<String> missing = new ArrayList<String>();
        for (String t : texts) {
            if (!T.hasDutch(t)) {
                missing.add(t);
            }
        }
        assertEquals("texts without a Dutch translation", new ArrayList<String>(), missing);
    }

    @Test
    public void followsThePhoneLanguage() {
        T.setLocale("nl-NL");
        assertEquals("Beantw.", T.t("Reply"));
        assertEquals("Gemiste oproepen", Inbox.sectionName("CALL"));
        T.setLocale("en-GB");
        assertEquals("Reply", T.t("Reply"));
        T.setLocale("de-DE");
        assertEquals("other languages fall back to English", "Reply", T.t("Reply"));
    }
}
