package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.CoordinateEvaluationOrder;
import org.cloudburstmc.protocol.bedrock.data.ExpressionOp;
import org.cloudburstmc.protocol.bedrock.data.RandomDistributionType;
import org.cloudburstmc.protocol.bedrock.data.VillageType;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeCappedSurfaceData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeClimateData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeConditionalTransformationData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeConsolidatedFeatureData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeCoordinateData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeDefinitionChunkGenData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeDefinitionData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeDefinitions;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeElementData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeLegacyWorldGenRulesData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeMesaSurfaceData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeMountainParamsData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeMultinoiseGenRulesData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeNoiseGradientSurfaceData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeOverworldGenRulesData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeScatterParamData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeSurfaceBuilderData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeSurfaceMaterialAdjustmentData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeSurfaceMaterialData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeTemperatureCategory;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeWeightedData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeWeightedTemperatureData;
import org.cloudburstmc.protocol.bedrock.data.biome.NoiseBlockSpecifier;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.awt.Color;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.assertNbtExact;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWith;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithEmptyFixture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithNullCapture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.readGzipNbt;

/**
 * Verifies biome definitions NBT structure, key order, null omissions, list types, and float thresholds.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BiomeDefinitionsGeneratorTest {
    private static final String EXPECTED_PATH = "gamedata/biome_definitions.nbt";

    @Test
    void pathMatchesSpecification() {
        assertEquals(EXPECTED_PATH, new BiomeDefinitionsGenerator().path());
    }

    @Test
    void serializesBiomesWithoutChunkGenDataAndHandlesVanillaCustomIdsAndNullTags() throws Exception {
        Map<String, BiomeDefinitionData> definitions = new LinkedHashMap<>();
        definitions.put("minecraft:ice_caves", new BiomeDefinitionData(
                null,
                0.0f, 0.0f,
                0.25f, 0.5f, 0.75f, 1.0f,
                0.125f, 0.1f, 0.2f,
                new Color(0xA662A3FF, true),
                false,
                List.of("frozen", "caves"),
                null
        ));
        definitions.put("custom:sky_island", new BiomeDefinitionData(
                30001,
                0.8f, 0.4f,
                0.0f, 1.5f, 0.5f,
                new Color(0xFF112233, true),
                true,
                (List<String>) null,
                null
        ));

        BiomeDefinitionListPacket packet = new BiomeDefinitionListPacket();
        packet.setBiomes(new BiomeDefinitions(definitions));

        BiomeDefinitionsGenerator generator = new BiomeDefinitionsGenerator();
        OutputFile output = generator.generate(contextWith(packet));
        assertEquals(EXPECTED_PATH, output.path());

        NbtMap actual = readGzipNbt(output.content());
        StringTable strings = readStringTable(actual, Set.of(
                "minecraft:ice_caves", "frozen", "caves", "custom:sky_island"
        ));

        NbtMap expected = NbtMap.builder()
                .putList("biomeStringList", NbtType.STRING, strings.values())
                .putList("biomeData", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putShort("index", strings.indexOf("minecraft:ice_caves"))
                                .putCompound("data", NbtMap.builder()
                                        .putShort("id", (short) -1)
                                        .putFloat("temperature", 0.0f)
                                        .putFloat("downfall", 0.0f)
                                        .putFloat("foliageSnow", 0.125f)
                                        .putFloat("depth", 0.1f)
                                        .putFloat("scale", 0.2f)
                                        .putInt("mapWaterColorARGB", 0xA662A3FF)
                                        .putBoolean("rain", false)
                                        .putCompound("tags", NbtMap.builder()
                                                .putList("tags", NbtType.SHORT,
                                                        strings.indexOf("frozen"),
                                                        strings.indexOf("caves"))
                                                .build())
                                        .build())
                                .build(),
                        NbtMap.builder()
                                .putShort("index", strings.indexOf("custom:sky_island"))
                                .putCompound("data", NbtMap.builder()
                                        .putShort("id", (short) 30001)
                                        .putFloat("temperature", 0.8f)
                                        .putFloat("downfall", 0.4f)
                                        .putFloat("foliageSnow", 0.0f)
                                        .putFloat("depth", 1.5f)
                                        .putFloat("scale", 0.5f)
                                        .putInt("mapWaterColorARGB", 0xFF112233)
                                        .putBoolean("rain", true)
                                        .build())
                                .build()
                ))
                .build();

        assertNbtExact(expected, actual);
    }

    @Test
    void omitsNullExpressionOpKeysInFeaturesAndSurfaceMaterialAdjustments() throws Exception {
        BiomeClimateData climate = new BiomeClimateData(
                2.0f, 0.0f,
                0.3f, 0.4f, 0.5f, 0.6f,
                0.0f, 0.125f
        );

        BiomeScatterParamData scatterOne = new BiomeScatterParamData(
                List.of(
                        new BiomeCoordinateData(
                                ExpressionOp.FLOAT, "0",
                                ExpressionOp.FLOAT, "16",
                                0L, 1L, RandomDistributionType.UNIFORM
                        ),
                        new BiomeCoordinateData(
                                ExpressionOp.FLOAT, "0",
                                null, "128",
                                2L, 4L, RandomDistributionType.SINGLE_VALUED
                        ),
                        new BiomeCoordinateData(
                                null, "0",
                                null, "128",
                                0L, 1L, RandomDistributionType.GAUSSIAN
                        )
                ),
                CoordinateEvaluationOrder.XZY,
                ExpressionOp.FLOAT, "100",
                3, 10,
                ExpressionOp.SEMICOLON, "query.height"
        );
        BiomeScatterParamData scatterTwo = new BiomeScatterParamData(
                List.of(),
                CoordinateEvaluationOrder.XYZ,
                null, "50",
                1, 2,
                null, "1"
        );

        List<BiomeConsolidatedFeatureData> features = List.of(
                new BiomeConsolidatedFeatureData(
                        scatterOne, "minecraft:glowstone_feature", "minecraft:glowstone_id", "surface_pass", true
                ),
                new BiomeConsolidatedFeatureData(
                        scatterTwo, "minecraft:fire_feature", "minecraft:fire_id", "surface_pass", false
                )
        );

        BiomeSurfaceMaterialAdjustmentData adjustments = new BiomeSurfaceMaterialAdjustmentData(List.of(
                new BiomeElementData(
                        0.03125f, -1.0f, -0.4f,
                        ExpressionOp.SEMICOLON, "min_expr",
                        ExpressionOp.SEMICOLON, "max_expr",
                        new BiomeSurfaceMaterialData(block(1529044762), null, block(-1289874924), null, null, 0)
                ),
                new BiomeElementData(
                        0.0625f, 0.4f, 1.0f,
                        null, "min_expr",
                        null, "max_expr",
                        new BiomeSurfaceMaterialData(null, block(77), null, block(88), block(99), 3)
                )
        ));

        BiomeDefinitionChunkGenData chunkGen = new BiomeDefinitionChunkGenData(
                climate, features, null, adjustments,
                null, false, false, false, false, null, null,
                null, null, null, null, null, null, null
        );

        Map<String, BiomeDefinitionData> definitions = new LinkedHashMap<>();
        definitions.put("minecraft:hell", new BiomeDefinitionData(
                null, 2.0f, 0.0f, 0.0f, 0.1f, 0.2f,
                new Color(0xA5905957, true), false, List.of("nether"), chunkGen
        ));

        BiomeDefinitionListPacket packet = new BiomeDefinitionListPacket();
        packet.setBiomes(new BiomeDefinitions(definitions));

        NbtMap actual = readGzipNbt(new BiomeDefinitionsGenerator().generate(contextWith(packet)).content());
        StringTable strings = readStringTable(actual, Set.of(
                "minecraft:hell", "nether",
                "0", "16", "128", "100", "query.height", "50", "1",
                "minecraft:glowstone_feature", "minecraft:glowstone_id", "surface_pass",
                "minecraft:fire_feature", "minecraft:fire_id",
                "min_expr", "max_expr"
        ));

        NbtMap expected = NbtMap.builder()
                .putList("biomeStringList", NbtType.STRING, strings.values())
                .putList("biomeData", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putShort("index", strings.indexOf("minecraft:hell"))
                                .putCompound("data", NbtMap.builder()
                                        .putShort("id", (short) -1)
                                        .putFloat("temperature", 2.0f)
                                        .putFloat("downfall", 0.0f)
                                        .putFloat("foliageSnow", 0.0f)
                                        .putFloat("depth", 0.1f)
                                        .putFloat("scale", 0.2f)
                                        .putInt("mapWaterColorARGB", 0xA5905957)
                                        .putBoolean("rain", false)
                                        .putCompound("tags", NbtMap.builder()
                                                .putList("tags", NbtType.SHORT, strings.indexOf("nether"))
                                                .build())
                                        .putCompound("chunkGenData", NbtMap.builder()
                                                .putCompound("climate", NbtMap.builder()
                                                        .putFloat("temperature", 2.0f)
                                                        .putFloat("downfall", 0.0f)
                                                        .putFloat("snowAccumulationMin", 0.0f)
                                                        .putFloat("snowAccumulationMax", 0.125f)
                                                        .build())
                                                .putCompound("consolidatedFeatures", NbtMap.builder()
                                                        .putList("features", NbtType.COMPOUND, List.of(
                                                                NbtMap.builder()
                                                                        .putCompound("scatter", NbtMap.builder()
                                                                                .putList("coordinates", NbtType.COMPOUND, List.of(
                                                                                        NbtMap.builder()
                                                                                                .putInt("minValueType", ExpressionOp.FLOAT.ordinal())
                                                                                                .putShort("minValue", strings.indexOf("0"))
                                                                                                .putInt("maxValueType", ExpressionOp.FLOAT.ordinal())
                                                                                                .putShort("maxValue", strings.indexOf("16"))
                                                                                                .putLong("gridOffset", 0L)
                                                                                                .putLong("gridStepSize", 1L)
                                                                                                .putInt("distribution", RandomDistributionType.UNIFORM.ordinal())
                                                                                                .build(),
                                                                                        NbtMap.builder()
                                                                                                .putInt("minValueType", ExpressionOp.FLOAT.ordinal())
                                                                                                .putShort("minValue", strings.indexOf("0"))
                                                                                                .putShort("maxValue", strings.indexOf("128"))
                                                                                                .putLong("gridOffset", 2L)
                                                                                                .putLong("gridStepSize", 4L)
                                                                                                .putInt("distribution", RandomDistributionType.SINGLE_VALUED.ordinal())
                                                                                                .build(),
                                                                                        NbtMap.builder()
                                                                                                .putShort("minValue", strings.indexOf("0"))
                                                                                                .putShort("maxValue", strings.indexOf("128"))
                                                                                                .putLong("gridOffset", 0L)
                                                                                                .putLong("gridStepSize", 1L)
                                                                                                .putInt("distribution", RandomDistributionType.GAUSSIAN.ordinal())
                                                                                                .build()
                                                                                ))
                                                                                .putInt("evalOrder", CoordinateEvaluationOrder.XZY.ordinal())
                                                                                .putInt("chancePercentType", ExpressionOp.FLOAT.ordinal())
                                                                                .putShort("chancePercent", strings.indexOf("100"))
                                                                                .putInt("chanceNumerator", 3)
                                                                                .putInt("chanceDenominator", 10)
                                                                                .putInt("iterationsType", ExpressionOp.SEMICOLON.ordinal())
                                                                                .putShort("iterations", strings.indexOf("query.height"))
                                                                                .build())
                                                                        .putShort("feature", strings.indexOf("minecraft:glowstone_feature"))
                                                                        .putShort("identifier", strings.indexOf("minecraft:glowstone_id"))
                                                                        .putShort("pass", strings.indexOf("surface_pass"))
                                                                        .putBoolean("canUseInternalFeature", true)
                                                                        .build(),
                                                                NbtMap.builder()
                                                                        .putCompound("scatter", NbtMap.builder()
                                                                                .putList("coordinates", NbtType.COMPOUND, List.of())
                                                                                .putInt("evalOrder", CoordinateEvaluationOrder.XYZ.ordinal())
                                                                                .putShort("chancePercent", strings.indexOf("50"))
                                                                                .putInt("chanceNumerator", 1)
                                                                                .putInt("chanceDenominator", 2)
                                                                                .putShort("iterations", strings.indexOf("1"))
                                                                                .build())
                                                                        .putShort("feature", strings.indexOf("minecraft:fire_feature"))
                                                                        .putShort("identifier", strings.indexOf("minecraft:fire_id"))
                                                                        .putShort("pass", strings.indexOf("surface_pass"))
                                                                        .putBoolean("canUseInternalFeature", false)
                                                                        .build()
                                                        ))
                                                        .build())
                                                .putCompound("surfaceMaterialAdjustments", NbtMap.builder()
                                                        .putList("adjustments", NbtType.COMPOUND, List.of(
                                                                NbtMap.builder()
                                                                        .putFloat("noiseFrequencyScale", 0.03125f)
                                                                        .putFloat("noiseLowerBound", -1.0f)
                                                                        .putFloat("noiseUpperBound", -0.4f)
                                                                        .putInt("heightMinType", ExpressionOp.SEMICOLON.ordinal())
                                                                        .putShort("heightMin", strings.indexOf("min_expr"))
                                                                        .putInt("heightMaxType", ExpressionOp.SEMICOLON.ordinal())
                                                                        .putShort("heightMax", strings.indexOf("max_expr"))
                                                                        .putCompound("adjustedMaterials", NbtMap.builder()
                                                                                .putInt("topBlock", 1529044762)
                                                                                .putInt("midBlock", -1)
                                                                                .putInt("seaFloorBlock", -1289874924)
                                                                                .putInt("foundationBlock", -1)
                                                                                .putInt("seaBlock", -1)
                                                                                .putInt("seaFloorDepth", 0)
                                                                                .build())
                                                                        .build(),
                                                                NbtMap.builder()
                                                                        .putFloat("noiseFrequencyScale", 0.0625f)
                                                                        .putFloat("noiseLowerBound", 0.4f)
                                                                        .putFloat("noiseUpperBound", 1.0f)
                                                                        .putShort("heightMin", strings.indexOf("min_expr"))
                                                                        .putShort("heightMax", strings.indexOf("max_expr"))
                                                                        .putCompound("adjustedMaterials", NbtMap.builder()
                                                                                .putInt("topBlock", -1)
                                                                                .putInt("midBlock", 77)
                                                                                .putInt("seaFloorBlock", -1)
                                                                                .putInt("foundationBlock", 88)
                                                                                .putInt("seaBlock", 99)
                                                                                .putInt("seaFloorDepth", 3)
                                                                                .build())
                                                                        .build()
                                                        ))
                                                        .build())
                                                .build())
                                        .build())
                                .build()
                ))
                .build();

        assertNbtExact(expected, actual);

        NbtMap actualChunkGen = actual.getList("biomeData", NbtType.COMPOUND).get(0)
                .getCompound("data")
                .getCompound("chunkGenData");
        List<NbtMap> actualFeatures = actualChunkGen.getCompound("consolidatedFeatures").getList("features", NbtType.COMPOUND);
        NbtMap thirdCoord = actualFeatures.get(0).getCompound("scatter").getList("coordinates", NbtType.COMPOUND).get(2);
        assertFalse(thirdCoord.containsKey("minValueType"));
        assertFalse(thirdCoord.containsKey("maxValueType"));
        NbtMap secondScatter = actualFeatures.get(1).getCompound("scatter");
        assertFalse(secondScatter.containsKey("chancePercentType"));
        assertFalse(secondScatter.containsKey("iterationsType"));
        NbtList<?> emptyCoords = assertInstanceOf(NbtList.class, secondScatter.get("coordinates"));
        assertEquals(NbtType.COMPOUND, emptyCoords.getType());
        NbtMap secondAdjustment = actualChunkGen.getCompound("surfaceMaterialAdjustments")
                .getList("adjustments", NbtType.COMPOUND).get(1);
        assertFalse(secondAdjustment.containsKey("heightMinType"));
        assertFalse(secondAdjustment.containsKey("heightMaxType"));
    }

    @Test
    void serializesAllChunkGenSectionsSurfaceBuildersFloatThresholdAndEmptyCompoundLists() throws Exception {
        BiomeSurfaceBuilderData surfaceBuilder = new BiomeSurfaceBuilderData(
                new BiomeSurfaceMaterialData(block(-2144106048), block(200), null, block(300), block(-1529492298), 7),
                true, false, true, false,
                new BiomeMesaSurfaceData(block(100), null, true, false),
                new BiomeCappedSurfaceData(
                        List.of(block(10), block(-20)),
                        List.of(block(30)),
                        block(40),
                        null,
                        null
                ),
                new BiomeNoiseGradientSurfaceData(
                        List.of(111, -222),
                        List.of(
                                new NoiseBlockSpecifier("minecraft:sulfur_noise", 0.375f, -0.5f, 0.75f, -987654321),
                                new NoiseBlockSpecifier("", 0.0f, 0.0f, 1.0f, 42)
                        ),
                        "minecraft:cave_noise",
                        -4,
                        List.of(1.0f, 0.5f, 0.25f)
                )
        );
        BiomeSurfaceBuilderData subSurfaceBuilder = new BiomeSurfaceBuilderData(
                null, false, false, false, true, null, null, null
        );

        BiomeOverworldGenRulesData overworldRules = new BiomeOverworldGenRulesData(
                List.of(new BiomeWeightedData("minecraft:hills_target", 5)),
                List.of(),
                List.of(),
                List.of(new BiomeWeightedData("minecraft:beach_target", 2)),
                List.of(new BiomeConditionalTransformationData(
                        List.of(new BiomeWeightedData("minecraft:edge_target", 7)),
                        "{\"test\":\"edge\"}",
                        3L
                )),
                List.of(),
                List.of(
                        new BiomeWeightedTemperatureData(BiomeTemperatureCategory.WARM, 4L),
                        new BiomeWeightedTemperatureData(BiomeTemperatureCategory.FROZEN, 9L)
                )
        );

        BiomeLegacyWorldGenRulesData legacyRules = new BiomeLegacyWorldGenRulesData(List.of(
                new BiomeConditionalTransformationData(List.of(), "{\"legacy\":true}", 2L)
        ));

        BiomeDefinitionChunkGenData chunkGen = new BiomeDefinitionChunkGenData(
                new BiomeClimateData(0.5f, 0.25f, 0.0f, 0.0f, 0.0f, 0.0f, 0.1f, 0.2f),
                List.of(),
                new BiomeMountainParamsData(block(12345), true, false, true, false, true),
                new BiomeSurfaceMaterialAdjustmentData(List.of()),
                null, false, false, false, false, null, null,
                overworldRules,
                new BiomeMultinoiseGenRulesData(0.2f, -0.3f, 0.4f, -0.5f, 1.0f),
                legacyRules,
                null,
                VillageType.TAIGA,
                surfaceBuilder,
                subSurfaceBuilder
        );

        Map<String, BiomeDefinitionData> definitions = new LinkedHashMap<>();
        definitions.put("minecraft:sulfur_caves", new BiomeDefinitionData(
                null, 0.5f, 0.25f, 0.0f, 0.1f, 0.2f,
                new Color(0xA51787D4, true), true, List.of("caves", "overworld"), chunkGen
        ));

        BiomeDefinitionListPacket packet = new BiomeDefinitionListPacket();
        packet.setBiomes(new BiomeDefinitions(definitions));

        NbtMap actual = readGzipNbt(new BiomeDefinitionsGenerator().generate(contextWith(packet)).content());
        StringTable strings = readStringTable(actual, Set.of(
                "minecraft:sulfur_caves", "caves", "overworld",
                "minecraft:hills_target", "minecraft:beach_target", "minecraft:edge_target",
                "{\"test\":\"edge\"}", "{\"legacy\":true}"
        ));

        NbtMap expected = NbtMap.builder()
                .putList("biomeStringList", NbtType.STRING, strings.values())
                .putList("biomeData", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putShort("index", strings.indexOf("minecraft:sulfur_caves"))
                                .putCompound("data", NbtMap.builder()
                                        .putShort("id", (short) -1)
                                        .putFloat("temperature", 0.5f)
                                        .putFloat("downfall", 0.25f)
                                        .putFloat("foliageSnow", 0.0f)
                                        .putFloat("depth", 0.1f)
                                        .putFloat("scale", 0.2f)
                                        .putInt("mapWaterColorARGB", 0xA51787D4)
                                        .putBoolean("rain", true)
                                        .putCompound("tags", NbtMap.builder()
                                                .putList("tags", NbtType.SHORT,
                                                        strings.indexOf("caves"),
                                                        strings.indexOf("overworld"))
                                                .build())
                                        .putCompound("chunkGenData", NbtMap.builder()
                                                .putCompound("climate", NbtMap.builder()
                                                        .putFloat("temperature", 0.5f)
                                                        .putFloat("downfall", 0.25f)
                                                        .putFloat("snowAccumulationMin", 0.1f)
                                                        .putFloat("snowAccumulationMax", 0.2f)
                                                        .build())
                                                .putCompound("consolidatedFeatures", NbtMap.builder()
                                                        .putList("features", NbtType.COMPOUND, List.of())
                                                        .build())
                                                .putCompound("mountainParams", NbtMap.builder()
                                                        .putInt("steepBlock", 12345)
                                                        .putBoolean("northSlopes", true)
                                                        .putBoolean("southSlopes", false)
                                                        .putBoolean("westSlopes", true)
                                                        .putBoolean("eastSlopes", false)
                                                        .putBoolean("topSlideEnabled", true)
                                                        .build())
                                                .putCompound("surfaceMaterialAdjustments", NbtMap.builder()
                                                        .putList("adjustments", NbtType.COMPOUND, List.of())
                                                        .build())
                                                .putCompound("surfaceBuilderData", NbtMap.builder()
                                                        .putCompound("surfaceMaterials", NbtMap.builder()
                                                                .putInt("topBlock", -2144106048)
                                                                .putInt("midBlock", 200)
                                                                .putInt("seaFloorBlock", -1)
                                                                .putInt("foundationBlock", 300)
                                                                .putInt("seaBlock", -1529492298)
                                                                .putInt("seaFloorDepth", 7)
                                                                .build())
                                                        .putBoolean("hasDefaultOverworldSurface", true)
                                                        .putBoolean("hasSwampSurface", false)
                                                        .putBoolean("hasFrozenOceanSurface", true)
                                                        .putBoolean("hasTheEndSurface", false)
                                                        .putCompound("mesaSurface", NbtMap.builder()
                                                                .putInt("clayMaterial", 100)
                                                                .putInt("hardClayMaterial", -1)
                                                                .putBoolean("brycePillars", true)
                                                                .putBoolean("hasForest", false)
                                                                .build())
                                                        .putCompound("cappedSurface", NbtMap.builder()
                                                                .putList("floorBlocks", NbtType.INT, 10, -20)
                                                                .putList("ceilingBlocks", NbtType.INT, 30)
                                                                .putInt("seaBlock", 40)
                                                                .putInt("foundationBlock", -1)
                                                                .putInt("beachBlock", -1)
                                                                .build())
                                                        .putCompound("noiseGradientSurface", NbtMap.builder()
                                                                .putList("nonReplaceableBlocks", NbtType.INT, 111, -222)
                                                                .putList("gradientBlocks", NbtType.COMPOUND, List.of(
                                                                        NbtMap.builder()
                                                                                .putString("noise", "minecraft:sulfur_noise")
                                                                                .putFloat("threshold", 0.375f)
                                                                                .putCompound("range", NbtMap.builder()
                                                                                        .putFloat("min", -0.5f)
                                                                                        .putFloat("max", 0.75f)
                                                                                        .build())
                                                                                .putInt("block", -987654321)
                                                                                .build(),
                                                                        NbtMap.builder()
                                                                                .putString("noise", "")
                                                                                .putFloat("threshold", 0.0f)
                                                                                .putCompound("range", NbtMap.builder()
                                                                                        .putFloat("min", 0.0f)
                                                                                        .putFloat("max", 1.0f)
                                                                                        .build())
                                                                                .putInt("block", 42)
                                                                                .build()
                                                                ))
                                                                .putCompound("noise", NbtMap.builder()
                                                                        .putString("name", "minecraft:cave_noise")
                                                                        .putInt("firstOctave", -4)
                                                                        .putList("amplitudes", NbtType.FLOAT, 1.0f, 0.5f, 0.25f)
                                                                        .build())
                                                                .build())
                                                        .build())
                                                .putCompound("subSurfaceBuilderData", NbtMap.builder()
                                                        .putBoolean("hasDefaultOverworldSurface", false)
                                                        .putBoolean("hasSwampSurface", false)
                                                        .putBoolean("hasFrozenOceanSurface", false)
                                                        .putBoolean("hasTheEndSurface", true)
                                                        .build())
                                                .putCompound("overworldGenRules", NbtMap.builder()
                                                        .putList("hillsTransformations", NbtType.COMPOUND, List.of(
                                                                weighted(strings.indexOf("minecraft:hills_target"), 5)
                                                        ))
                                                        .putList("mutateTransformations", NbtType.COMPOUND, List.of())
                                                        .putList("riverTransformations", NbtType.COMPOUND, List.of())
                                                        .putList("shoreTransformations", NbtType.COMPOUND, List.of(
                                                                weighted(strings.indexOf("minecraft:beach_target"), 2)
                                                        ))
                                                        .putList("preHillsEdge", NbtType.COMPOUND, List.of(
                                                                NbtMap.builder()
                                                                        .putList("transformsInto", NbtType.COMPOUND, List.of(
                                                                                weighted(strings.indexOf("minecraft:edge_target"), 7)
                                                                        ))
                                                                        .putShort("conditionJson", strings.indexOf("{\"test\":\"edge\"}"))
                                                                        .putLong("minPassingNeighbors", 3L)
                                                                        .build()
                                                        ))
                                                        .putList("postShoreEdge", NbtType.COMPOUND, List.of())
                                                        .putList("climate", NbtType.COMPOUND, List.of(
                                                                NbtMap.builder()
                                                                        .putInt("temperature", BiomeTemperatureCategory.WARM.ordinal())
                                                                        .putLong("weight", 4L)
                                                                        .build(),
                                                                NbtMap.builder()
                                                                        .putInt("temperature", BiomeTemperatureCategory.FROZEN.ordinal())
                                                                        .putLong("weight", 9L)
                                                                        .build()
                                                        ))
                                                        .build())
                                                .putCompound("multinoiseGenRules", NbtMap.builder()
                                                        .putFloat("temperature", 0.2f)
                                                        .putFloat("humidity", -0.3f)
                                                        .putFloat("altitude", 0.4f)
                                                        .putFloat("weirdness", -0.5f)
                                                        .putFloat("weight", 1.0f)
                                                        .build())
                                                .putCompound("legacyWorldGenRules", NbtMap.builder()
                                                        .putList("legacyPreHills", NbtType.COMPOUND, List.of(
                                                                NbtMap.builder()
                                                                        .putList("transformsInto", NbtType.COMPOUND, List.of())
                                                                        .putShort("conditionJson", strings.indexOf("{\"legacy\":true}"))
                                                                        .putLong("minPassingNeighbors", 2L)
                                                                        .build()
                                                        ))
                                                        .build())
                                                .putInt("villageType", VillageType.TAIGA.ordinal())
                                                .build())
                                        .build())
                                .build()
                ))
                .build();

        assertNbtExact(expected, actual);

        NbtMap actualChunkGen = actual.getList("biomeData", NbtType.COMPOUND).get(0)
                .getCompound("data")
                .getCompound("chunkGenData");
        NbtMap firstGradient = actualChunkGen.getCompound("surfaceBuilderData")
                .getCompound("noiseGradientSurface")
                .getList("gradientBlocks", NbtType.COMPOUND)
                .get(0);
        Float threshold = assertInstanceOf(Float.class, firstGradient.get("threshold"));
        assertEquals(0.375f, threshold);

        NbtMap actualOverworld = actualChunkGen.getCompound("overworldGenRules");
        assertEquals(NbtType.COMPOUND, assertInstanceOf(NbtList.class, actualOverworld.get("mutateTransformations")).getType());
        assertEquals(NbtType.COMPOUND, assertInstanceOf(NbtList.class, actualOverworld.get("riverTransformations")).getType());
        assertEquals(NbtType.COMPOUND, assertInstanceOf(NbtList.class, actualOverworld.get("postShoreEdge")).getType());
        assertEquals(NbtType.COMPOUND, assertInstanceOf(NbtList.class, actualChunkGen.getCompound("consolidatedFeatures").get("features")).getType());
        assertEquals(NbtType.COMPOUND, assertInstanceOf(NbtList.class, actualChunkGen.getCompound("surfaceMaterialAdjustments").get("adjustments")).getType());
        NbtMap actualLegacy = actualChunkGen.getCompound("legacyWorldGenRules").getList("legacyPreHills", NbtType.COMPOUND).get(0);
        assertEquals(NbtType.COMPOUND, assertInstanceOf(NbtList.class, actualLegacy.get("transformsInto")).getType());
    }

    @Test
    void handlesNullSteepBlockAndEmptyDefinitionsMap() throws Exception {
        BiomeDefinitionChunkGenData chunkGen = new BiomeDefinitionChunkGenData(
                null, null,
                new BiomeMountainParamsData(null, false, false, false, false, false),
                null,
                null, false, false, false, false, null, null,
                null, null, null, null, null, null, null
        );
        Map<String, BiomeDefinitionData> oneBiome = new LinkedHashMap<>();
        oneBiome.put("minecraft:barren", new BiomeDefinitionData(
                null, 0.5f, 0.5f, 0.0f, 0.0f, 0.0f,
                new Color(0xFF000000, true), false, (List<String>) null, chunkGen
        ));

        BiomeDefinitionListPacket packet = new BiomeDefinitionListPacket();
        packet.setBiomes(new BiomeDefinitions(oneBiome));

        NbtMap actual = readGzipNbt(new BiomeDefinitionsGenerator().generate(contextWith(packet)).content());
        StringTable strings = readStringTable(actual, Set.of("minecraft:barren"));
        NbtMap expected = NbtMap.builder()
                .putList("biomeStringList", NbtType.STRING, strings.values())
                .putList("biomeData", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putShort("index", strings.indexOf("minecraft:barren"))
                                .putCompound("data", NbtMap.builder()
                                        .putShort("id", (short) -1)
                                        .putFloat("temperature", 0.5f)
                                        .putFloat("downfall", 0.5f)
                                        .putFloat("foliageSnow", 0.0f)
                                        .putFloat("depth", 0.0f)
                                        .putFloat("scale", 0.0f)
                                        .putInt("mapWaterColorARGB", 0xFF000000)
                                        .putBoolean("rain", false)
                                        .putCompound("chunkGenData", NbtMap.builder()
                                                .putCompound("mountainParams", NbtMap.builder()
                                                        .putInt("steepBlock", -1)
                                                        .putBoolean("northSlopes", false)
                                                        .putBoolean("southSlopes", false)
                                                        .putBoolean("westSlopes", false)
                                                        .putBoolean("eastSlopes", false)
                                                        .putBoolean("topSlideEnabled", false)
                                                        .build())
                                                .build())
                                        .build())
                                .build()
                ))
                .build();
        assertNbtExact(expected, actual);

        BiomeDefinitionListPacket emptyPacket = new BiomeDefinitionListPacket();
        emptyPacket.setBiomes(new BiomeDefinitions(Map.of()));
        NbtMap emptyActual = readGzipNbt(new BiomeDefinitionsGenerator().generate(contextWith(emptyPacket)).content());
        NbtMap emptyExpected = NbtMap.builder()
                .putList("biomeStringList", NbtType.STRING, List.of())
                .putList("biomeData", NbtType.COMPOUND, List.of())
                .build();
        assertNbtExact(emptyExpected, emptyActual);
    }

    @Test
    void throwsIOExceptionWhenCapturePacketOrBiomesAreNull() throws Exception {
        BiomeDefinitionsGenerator generator = new BiomeDefinitionsGenerator();
        assertThrows(IOException.class, () -> generator.generate(contextWithNullCapture()));

        GeneratorContext missingPacket = contextWithEmptyFixture();
        assertThrows(IOException.class, () -> generator.generate(missingPacket));

        BiomeDefinitionListPacket nullPayload = new BiomeDefinitionListPacket();
        nullPayload.setBiomes(null);
        assertThrows(IOException.class, () -> generator.generate(contextWith(nullPayload)));
    }

    private static BlockDefinition block(int runtimeId) {
        return () -> runtimeId;
    }

    private static NbtMap weighted(short biomeIndex, int weight) {
        return NbtMap.builder()
                .putShort("biomeIdentifier", biomeIndex)
                .putInt("weight", weight)
                .build();
    }

    private static StringTable readStringTable(NbtMap root, Set<String> expectedStrings) {
        NbtList<?> rawList = assertInstanceOf(NbtList.class, root.get("biomeStringList"), "$.biomeStringList");
        assertEquals(NbtType.STRING, rawList.getType(), "$.biomeStringList list element type");
        List<String> values = root.getList("biomeStringList", NbtType.STRING);
        Map<String, Short> indexByValue = new HashMap<>();
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            Short previous = indexByValue.put(value, (short) i);
            assertEquals(null, previous, "Duplicate string in biomeStringList: " + value);
        }
        assertEquals(expectedStrings, indexByValue.keySet(), "biomeStringList contents");
        return new StringTable(values, indexByValue);
    }

    private record StringTable(List<String> values, Map<String, Short> indexByValue) {
        short indexOf(String value) {
            Short index = indexByValue.get(value);
            if (index == null) {
                throw new AssertionError("Missing string in biomeStringList: " + value);
            }
            return index;
        }
    }
}
