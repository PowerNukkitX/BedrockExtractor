package org.powernukkitx.bedrockextractor.api.output;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks custom indentation levels, argument validation and backwards compatibility of JSON output.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class JsonWriterIndentTest {
    private static final String SAMPLE = "{\"z\":\"<tag='é'&v=1>\",\"nested\":{\"count\":5,\"items\":[1,{\"flag\":true}]},\"flags\":[true,false]}";

    @Test
    void writesFourSpaceIndentForNestedObjectAndArray() {
        JsonElement input = JsonParser.parseString(SAMPLE);
        String expected = """
                {
                    "z": "<tag='é'&v=1>",
                    "nested": {
                        "count": 5,
                        "items": [
                            1,
                            {
                                "flag": true
                            }
                        ]
                    },
                    "flags": [
                        true,
                        false
                    ]
                }
                """;

        byte[] bytes = JsonWriter.writeIndented(input, 4);

        assertArrayEquals(expected.getBytes(UTF_8), bytes);
        assertEquals(input, JsonParser.parseString(new String(bytes, UTF_8)));
    }

    @Test
    void writesOneSpaceIndentForNestedObjectAndArray() {
        JsonElement input = JsonParser.parseString(SAMPLE);
        String expected = """
                {
                 "z": "<tag='é'&v=1>",
                 "nested": {
                  "count": 5,
                  "items": [
                   1,
                   {
                    "flag": true
                   }
                  ]
                 },
                 "flags": [
                  true,
                  false
                 ]
                }
                """;

        byte[] bytes = JsonWriter.writeIndented(input, 1);

        assertArrayEquals(expected.getBytes(UTF_8), bytes);
        assertEquals(input, JsonParser.parseString(new String(bytes, UTF_8)));
    }

    @Test
    void rejectsNonPositiveIndent() {
        JsonElement input = JsonParser.parseString("{}");

        assertThrows(IllegalArgumentException.class, () -> JsonWriter.writeIndented(input, 0));
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.writeIndented(input, -1));
        assertThrows(IllegalArgumentException.class, () -> JsonWriter.writeIndented(input, Integer.MIN_VALUE));
    }

    @Test
    void writePrettyRemainsByteIdenticalToTwoSpaceOutput() {
        JsonElement input = JsonParser.parseString(SAMPLE);
        String expected = """
                {
                  "z": "<tag='é'&v=1>",
                  "nested": {
                    "count": 5,
                    "items": [
                      1,
                      {
                        "flag": true
                      }
                    ]
                  },
                  "flags": [
                    true,
                    false
                  ]
                }
                """;

        byte[] prettyBytes = JsonWriter.write(input, true);

        assertArrayEquals(expected.getBytes(UTF_8), prettyBytes);
        assertArrayEquals(prettyBytes, JsonWriter.writeIndented(input, 2));
    }
}
