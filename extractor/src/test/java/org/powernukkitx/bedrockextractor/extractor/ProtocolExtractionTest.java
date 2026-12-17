package org.powernukkitx.bedrockextractor.extractor;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the protocol models and independent comparison through the CLI.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
class ProtocolExtractionTest {
    @TempDir
    Path work;
    private Path schemas;
    private Path runtime;
    private Path output;
    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();

    @BeforeEach
    void setUp() throws IOException {
        schemas = Files.createDirectory(work.resolve("schemas"));
        runtime = Files.createDirectory(work.resolve("runtime"));
        output = work.resolve("output");
        schema("EventPacket", """
                "$ref": "./EventPayload.json",
                "$metaProperties": {"[cereal:packet]": 27, "[cereal:packet_details]": "An event"}
                """);
        schema("EventPayload", """
                "type": "object",
                "properties": {
                  "Event": {"$ref": "./EventType.json", "x-underlying-type": "uint8", "x-ordinal-index": 1},
                  "Tick": {"type": "integer", "x-underlying-type": "uint64",
                           "x-serialization-options": ["Compression"], "x-ordinal-index": 0}
                },
                "required": ["Tick"]
                """);
        schema("EventType", """
                "type": "string", "x-underlying-type": "uint8",
                "enum": ["START", "STOP"], "x-enum-binary-value": [1, 9]
                """);
        write(runtime, "packets/EventPacket.json", """
                {"name":"EventPacket","id":27,"fields":[
                  {"name":"Tick","type":"uvarint64"},
                  {"name":"Event","type":"uint8","enum":"EventType","optional":true}
                ]}
                """);
        write(runtime, "types/EventPayload.json", """
                {"name":"EventPayload","fields":[
                  {"name":"Tick","type":"uvarint64"},
                  {"name":"Event","type":"uint8","enum":"EventType","optional":true}
                ]}
                """);
        write(runtime, "enums/EventType.json", """
                {"name":"EventType","values":[{"name":"STOP","value":9},{"name":"START","value":1}]}
                """);
    }

    @Test
    void writesStableJsonInWireOrder() throws IOException {
        assertEquals(0, run(true, "2259"), stderr.toString());
        String expected = """
                {
                  "name": "EventPacket",
                  "id": 27,
                  "notes": "An event",
                  "payload": "EventPayload",
                  "fields": [
                    {
                      "name": "Tick",
                      "type": "uvarint64"
                    },
                    {
                      "name": "Event",
                      "type": "uint8",
                      "enum": "EventType",
                      "optional": true
                    }
                  ]
                }
                """;
        Path packets = output.resolve("packets/EventPacket.json");
        assertEquals(expected, Files.readString(packets));
        assertEquals("""
                {
                  "name": "EventType",
                  "type": "uint8",
                  "values": [
                    {
                      "name": "START",
                      "value": 1
                    },
                    {
                      "name": "STOP",
                      "value": 9
                    }
                  ]
                }
                """, Files.readString(output.resolve("enums/EventType.json")));
        assertEquals("""
                {
                  "formatVersion": 2,
                  "schemaVersion": "1.26.71",
                  "protocol": 2259,
                  "packets": [
                    {
                      "name": "EventPacket",
                      "id": 27,
                      "path": "packets/EventPacket.json"
                    }
                  ],
                  "structs": [
                    {
                      "name": "EventPayload",
                      "path": "structs/EventPayload.json"
                    }
                  ],
                  "enums": [
                    {
                      "name": "EventType",
                      "path": "enums/EventType.json"
                    }
                  ],
                  "verification": "verification.json"
                }
                """, Files.readString(output.resolve("index.json")));
        assertFalse(Files.exists(output.resolve("packets.json")));
        assertFalse(Files.exists(output.resolve("structs.json")));
        assertFalse(Files.exists(output.resolve("enums.json")));
        assertTrue(Files.readString(output.resolve("verification.json")).contains("\"status\": \"matched\""));
        byte[] first = Files.readAllBytes(packets);
        assertEquals(0, run(true, "2259"), stderr.toString());
        assertArrayEquals(first, Files.readAllBytes(packets));
    }

    @Test
    void preservesArraysMapsVariantsAndConstraints() throws IOException {
        schema("Collections", """
                "type": "object",
                "properties": {
                  "Entries": {
                    "type": "array", "minItems": 2, "maxItems": 2, "x-ordinal-index": 0,
                    "items": {"type":"integer","x-underlying-type":"uint16"}
                  },
                  "Names": {
                    "type": "object", "x-ordinal-index": 1,
                    "propertyNames": {"type": "string", "maxLength": 8},
                    "additionalProperties": {"$ref": "./EventPayload.json"}
                  },
                  "Data": {
                    "x-ordinal-index": 2, "x-control-value-type": "uint32",
                    "oneOf": [{"type":"null"},{"$ref":"./EventPayload.json"}]
                  }
                },
                "required": ["Entries","Names","Data"]
                """);
        assertEquals(0, Main.run(new String[] {"protocol", "--schemas=" + schemas, "--output=" + output},
                new PrintStream(stdout), new PrintStream(stderr)));
        var model = JsonParser.parseString(Files.readString(output.resolve("structs/Collections.json"))).getAsJsonObject();
        var fields = model.getAsJsonArray("fields");
        assertEquals(JsonParser.parseString("""
                [
                  {"name":"Entries","type":"array","items":{"type":"uint16"},"length":2,
                   "constraints":{"minItems":2,"maxItems":2}},
                  {"name":"Names","type":"map","keys":{"type":"string","constraints":{"maxLength":8}},
                   "values":{"type":"EventPayload"}},
                  {"name":"Data","type":"variant","tagType":"uint32",
                   "variants":[{"type":"null"},{"type":"EventPayload"}]}
                ]
                """), fields);
        assertFalse(Files.exists(output.resolve("verification.json")));
    }

    @Test
    void reportsIndependentDifferencesAndStrictExit() throws IOException {
        write(runtime, "packets/EventPacket.json", """
                {"name":"EventPacket","id":29,"fields":[{"name":"Tick","type":"int64"}]}
                """);
        write(runtime, "enums/EventType.json", """
                {"name":"EventType","values":[{"name":"START","value":1},{"name":"STOP","value":8}]}
                """);
        assertEquals(0, run(false, "2259"));
        assertEquals(1, run(true, "2259"));
        String report = Files.readString(output.resolve("verification.json"));
        assertTrue(report.contains("\"path\": \"id\""));
        assertTrue(report.contains("\"path\": \"fieldOrder\""));
        assertTrue(report.contains("\"path\": \"fields.Tick.type\""));
        assertTrue(report.contains("\"path\": \"values.STOP\""));
        assertTrue(Files.readString(output.resolve("packets/EventPacket.json")).contains("\"id\": 27"));
    }

    @Test
    void replacesOldGeneratedDocsAndRemovesStaleFiles() throws IOException {
        write(output, "index.json", """
                {"formatVersion":1,"schemaVersion":"1.26.70","protocol":2259,"packets":"packets.json"}
                """);
        write(output, "packets.json", "{}");
        assertEquals(0, run(true, "2259"));
        assertFalse(Files.exists(output.resolve("packets.json")));

        schema("Temporary", """
                "type":"object"
                """);
        String[] args = {"protocol", "--schemas=" + schemas, "--output=" + output};
        assertEquals(0, Main.run(args, new PrintStream(stdout), new PrintStream(stderr)));
        assertFalse(Files.exists(output.resolve("verification.json")));
        assertTrue(Files.isRegularFile(output.resolve("structs/Temporary.json")));
        Files.delete(schemas.resolve("Temporary.json"));
        assertEquals(0, Main.run(args, new PrintStream(stdout), new PrintStream(stderr)));
        assertFalse(Files.exists(output.resolve("structs/Temporary.json")));
    }

    @Test
    void doesNotReplaceUnrelatedOutput() throws IOException {
        write(output, "notes.txt", "keep");
        assertEquals(2, run(true, "2259"));
        assertEquals("keep", Files.readString(output.resolve("notes.txt")));
        assertFalse(Files.exists(output.resolve("index.json")));
    }

    @Test
    void rejectsWrongProtocolBeforeWriting() {
        assertEquals(2, run(true, "2260"));
        assertTrue(stderr.toString().contains("Schema protocol 2259 does not match runtime protocol 2260"));
        assertFalse(Files.exists(output));
    }

    @Test
    void rejectsMissingPacketPayloadBeforeWriting() throws IOException {
        Files.delete(schemas.resolve("EventPayload.json"));
        assertEquals(1, run(false, "2259"));
        assertTrue(stderr.toString().contains("Missing or cyclic packet payload reference"));
        assertFalse(Files.exists(output));
    }

    private int run(boolean strict, String protocol) {
        var args = new java.util.ArrayList<>(java.util.List.of("protocol", "--schemas=" + schemas,
                "--runtime=" + runtime, "--runtime-build=1.26.71.1", "--runtime-protocol=" + protocol,
                "--output=" + output));
        if (strict) {
            args.add("--strict");
        }
        return Main.run(args.toArray(String[]::new), new PrintStream(stdout), new PrintStream(stderr));
    }

    private void schema(String name, String properties) throws IOException {
        write(schemas, name + ".json", """
                {"title":"%s","x-minecraft-version":"1.26.71","x-protocol-version":2259,%s}
                """.formatted(name, properties));
    }

    private static void write(Path root, String name, String contents) throws IOException {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, contents);
    }
}
