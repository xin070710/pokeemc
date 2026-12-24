package com.pokeemc.exchange;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LearningModeHintsTest {

    @Test
    void learningEmptyCatalogUsesSellFirstHint() {
        assertEquals(LearningModeHints.EMPTY, LearningModeHints.emptyCatalogKey("LEARNING"));
        assertEquals("poketrade.exchange.search.none", LearningModeHints.emptyCatalogKey("FULL"));
        assertEquals(LearningModeHints.TIP, LearningModeHints.tipKey("LEARNING"));
        assertEquals(LearningModeHints.FULL_TIP, LearningModeHints.tipKey("FULL"));
    }

    @Test
    void emptyCatalogHintWrapsInsideCatalogWidth() throws Exception {
        Path path = Path.of("src/main/resources/assets/poketrade/lang/zh_cn.json");
        String text = JsonParser.parseString(Files.readString(path)).getAsJsonObject()
                .get(LearningModeHints.EMPTY).getAsString();
        int catalogWidth = 9 * 18 - 4;
        var lines = LearningModeHints.wrap(text, catalogWidth, com.pokeemc.trade.client.TradeFontWidth::width);
        assertTrue(lines.size() >= 2, "learning hint should wrap instead of clipping");
        for (String line : lines) {
            assertTrue(com.pokeemc.trade.client.TradeFontWidth.fits(line, catalogWidth), line);
        }
        assertEquals(text, String.join("", lines));
    }

    @Test
    void chineseAndEnglishContainLearningHints() throws Exception {
        assertLangHas("zh_cn", LearningModeHints.MODE, LearningModeHints.TIP, LearningModeHints.EMPTY);
        assertLangHas("en_us", LearningModeHints.MODE, LearningModeHints.TIP, LearningModeHints.EMPTY);
    }

    private static void assertLangHas(String lang, String... keys) throws Exception {
        Path path = Path.of("src/main/resources/assets/poketrade/lang/" + lang + ".json");
        JsonObject json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        for (String key : keys) {
            assertTrue(json.has(key), lang + " missing " + key);
            assertTrue(!json.get(key).getAsString().isBlank(), lang + " blank " + key);
        }
    }
}
