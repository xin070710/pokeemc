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
