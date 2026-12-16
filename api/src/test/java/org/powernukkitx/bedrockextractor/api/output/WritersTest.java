package org.powernukkitx.bedrockextractor.api.output;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.nbt.NbtUtils;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks the JSON layout and compressed NBT encoding of output files.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class WritersTest {
    private static final String COMPACT = "{\"z\":\"<雪='é'>\",\"a\":{\"count\":5,\"ratio\":0.35},\"flags\":[true,false]}"; // no sir that's not me writing Chinese, I'm using English keyboard

    @Test
    void writesPrettyJson() {
        assertJsonRoundTrip(true, """
                {
                  "z": "<雪='é'>",
                  "a": {
                    "count": 5,
                    "ratio": 0.35
                  },
                  "flags": [
                    true,
                    false
                  ]
                }
                """);
    }

    @Test
    void writesCompactJson() {
        assertJsonRoundTrip(false, COMPACT);
    }

    @Test
    void roundTripsNestedNbt() throws IOException {
        NbtMap values = NbtMap.builder()
                .putByte("byte", (byte) -7)
                .putShort("short", (short) 0x1234)
                .putInt("int", 0x12345678)
                .putLong("long", 0x123456789abcdefL)
                .putFloat("float", -1.25f)
                .putDouble("double", 0.35)
                .putString("string", "雪")
                .putByteArray("bytes", new byte[]{-1, 0, 1})
                .putIntArray("ints", new int[]{-1, 256, 42})
                .putLongArray("longs", new long[]{Long.MIN_VALUE, 1L, Long.MAX_VALUE})
                .build();
        assertNbtRoundTrip(NbtMap.builder()
                .putCompound("values", values)
                .putList("numbers", NbtType.INT, 42, -5, 0)
                .putList("compounds", NbtType.COMPOUND, NbtMap.EMPTY, values)
                .build());
    }

    @Test
    void roundTripsEmptyCompound() throws IOException {
        assertNbtRoundTrip(NbtMap.EMPTY);
    }

    private static void assertJsonRoundTrip(boolean pretty, String expected) {
        JsonElement input = JsonParser.parseString(COMPACT);
        byte[] bytes = JsonWriter.write(input, pretty);
        assertArrayEquals(expected.getBytes(UTF_8), bytes);
        assertEquals(input, JsonParser.parseString(new String(bytes, UTF_8)));
    }

    private static void assertNbtRoundTrip(NbtMap root) throws IOException {
        try (var reader = NbtUtils.createGZIPReader(new ByteArrayInputStream(NbtWriter.writeGzip(root)))) {
            assertEquals(root, reader.readTag());
        }
    }
}
