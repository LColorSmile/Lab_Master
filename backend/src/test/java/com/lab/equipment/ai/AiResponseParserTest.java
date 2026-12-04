package com.lab.equipment.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class AiResponseParserTest {
    private final AiResponseParser parser = new AiResponseParser(new ObjectMapper());

    @ParameterizedTest
    @ValueSource(strings = {"{\"id\":42}", "  {\"id\":42}  ", "```json\n{\"id\":42}\n```", "```\n{\"id\":42}\n```"})
    void acceptsPlainAndMarkdownJson(String response) throws Exception {
        assertEquals(42, parser.parseObject(response).get("id"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"不是 JSON", "```json\n{broken}\n```", "[]"})
    void invalidObjectsReachBusinessFallback(String response) {
        assertThrows(JsonProcessingException.class, () -> parser.parseObject(response));
    }
}
