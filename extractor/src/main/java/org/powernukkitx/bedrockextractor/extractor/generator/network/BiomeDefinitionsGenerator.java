package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.ExpressionOp;
import org.cloudburstmc.protocol.bedrock.data.biome.*;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.common.util.SequencedHashSet;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Writes biome definitions and their shared string table.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BiomeDefinitionsGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/biome_definitions.nbt";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        BiomeDefinitionListPacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().biomeDefinitions();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null || packet.getBiomes() == null) {
            throw new IOException("Missing BiomeDefinitionListPacket data");
        }

        NbtMap root = new Encoder().encode(packet.getBiomes().getDefinitions());
        return new OutputFile(path(), NbtWriter.writeGzip(root));
    }

    /**
     * Assigns string indices in first use order for one packet.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private static final class Encoder {
        private final SequencedHashSet<String> strings = new SequencedHashSet<>();

        private short index(String value) {
            return (short) strings.addAndGetIndex(value);
        }

        private NbtMap encode(Map<String, BiomeDefinitionData> definitions) throws IOException {
            List<NbtMap> biomes = new ArrayList<>(definitions.size());
            definitions.forEach((name, data) -> biomes.add(NbtMap.builder()
                    .putShort("index", index(name))
                    .putCompound("data", biome(data))
                    .build()));
            if (strings.size() > 65536) {
                throw new IOException("Too many biome strings for unsigned short indices");
            }
            biomes.sort(Comparator.comparingInt(entry -> Short.toUnsignedInt(entry.getShort("index"))));
            return NbtMap.builder()
                    .putList("biomeStringList", NbtType.STRING, strings)
                    .putList("biomeData", NbtType.COMPOUND, biomes)
                    .build();
        }

        private NbtMap biome(BiomeDefinitionData data) {
            NbtMapBuilder result = NbtMap.builder()
                    .putShort("id", data.getId() == null ? (short) -1 : data.getId().shortValue())
                    .putFloat("temperature", data.getTemperature())
                    .putFloat("downfall", data.getDownfall())
                    .putFloat("foliageSnow", data.getFoliageSnow())
                    .putFloat("depth", data.getDepth())
                    .putFloat("scale", data.getScale())
                    .putInt("mapWaterColorARGB", data.getMapWaterColor().getRGB())
                    .putBoolean("rain", data.isRain());
            if (data.getTags() != null) {
                result.putCompound("tags", NbtMap.builder()
                        .putList("tags", NbtType.SHORT, data.getTags().stream().map(this::index).toList())
                        .build());
            }
            if (data.getChunkGenData() != null) {
                result.putCompound("chunkGenData", chunkGen(data.getChunkGenData()));
            }
            return result.build();
        }

        private NbtMap chunkGen(BiomeDefinitionChunkGenData data) {
            NbtMapBuilder result = NbtMap.builder();
            BiomeClimateData climate = data.getClimate();
            if (climate != null) {
                result.putCompound("climate", NbtMap.builder()
                        .putFloat("temperature", climate.getTemperature())
                        .putFloat("downfall", climate.getDownfall())
                        .putFloat("snowAccumulationMin", climate.getSnowAccumulationMin())
                        .putFloat("snowAccumulationMax", climate.getSnowAccumulationMax())
                        .build());
            }
            if (data.getConsolidatedFeatures() != null) {
                result.putCompound("consolidatedFeatures", NbtMap.builder()
                        .putList("features", NbtType.COMPOUND, data.getConsolidatedFeatures().stream().map(this::feature).toList())
                        .build());
            }
            BiomeMountainParamsData mountain = data.getMountainParams();
            if (mountain != null) {
                result.putCompound("mountainParams", NbtMap.builder()
                        .putInt("steepBlock", blockId(mountain.getSteepBlock()))
                        .putBoolean("northSlopes", mountain.isNorthSlopes())
                        .putBoolean("southSlopes", mountain.isSouthSlopes())
                        .putBoolean("westSlopes", mountain.isWestSlopes())
                        .putBoolean("eastSlopes", mountain.isEastSlopes())
                        .putBoolean("topSlideEnabled", mountain.isTopSlideEnabled())
                        .build());
            }
            if (data.getSurfaceMaterialAdjustment() != null) {
                List<BiomeElementData> elements = data.getSurfaceMaterialAdjustment().getBiomeElements();
                result.putCompound("surfaceMaterialAdjustments", NbtMap.builder()
                        .putList("adjustments", NbtType.COMPOUND, elements.stream().map(this::adjustment).toList())
                        .build());
            }
            if (data.getSurfaceBuilderData() != null) {
                result.putCompound("surfaceBuilderData", surface(data.getSurfaceBuilderData()));
            }
            if (data.getSubsurfaceBuilderData() != null) {
                result.putCompound("subSurfaceBuilderData", surface(data.getSubsurfaceBuilderData()));
            }
            if (data.getOverworldGenRules() != null) {
                result.putCompound("overworldGenRules", overworld(data.getOverworldGenRules()));
            }
            BiomeMultinoiseGenRulesData multinoise = data.getMultinoiseGenRules();
            if (multinoise != null) {
                result.putCompound("multinoiseGenRules", NbtMap.builder()
                        .putFloat("temperature", multinoise.getTemperature())
                        .putFloat("humidity", multinoise.getHumidity())
                        .putFloat("altitude", multinoise.getAltitude())
                        .putFloat("weirdness", multinoise.getWeirdness())
                        .putFloat("weight", multinoise.getWeight())
                        .build());
            }
            if (data.getLegacyWorldGenRules() != null) {
                result.putCompound("legacyWorldGenRules", NbtMap.builder()
                        .putList("legacyPreHills", NbtType.COMPOUND, conditions(data.getLegacyWorldGenRules().getLegacyPreHills()))
                        .build());
            }
            if (data.getVillageType() != null) {
                result.putInt("villageType", data.getVillageType().ordinal());
            }
            return result.build();
        }

        private NbtMap feature(BiomeConsolidatedFeatureData data) {
            return NbtMap.builder()
                    .putCompound("scatter", scatter(data.getScatter()))
                    .putShort("feature", index(data.getFeature()))
                    .putShort("identifier", index(data.getIdentifier()))
                    .putShort("pass", index(data.getPass()))
                    .putBoolean("canUseInternalFeature", data.isInternalUse())
                    .build();
        }

        private NbtMap scatter(BiomeScatterParamData data) {
            NbtMapBuilder result = NbtMap.builder()
                    .putList("coordinates", NbtType.COMPOUND, data.getCoordinates().stream().map(this::coordinate).toList())
                    .putInt("evalOrder", data.getEvalOrder().ordinal());
            expression(result, "chancePercent", data.getChancePercentType(), data.getChancePercent());
            result.putInt("chanceNumerator", data.getChanceNumerator())
                    .putInt("chanceDenominator", data.getChangeDenominator());
            expression(result, "iterations", data.getIterationsType(), data.getIterations());
            return result.build();
        }

        private NbtMap coordinate(BiomeCoordinateData data) {
            NbtMapBuilder result = NbtMap.builder();
            expression(result, "minValue", data.getMinValueType(), data.getMinValue());
            expression(result, "maxValue", data.getMaxValueType(), data.getMaxValue());
            return result.putLong("gridOffset", data.getGridOffset())
                    .putLong("gridStepSize", data.getGridStepSize())
                    .putInt("distribution", data.getDistribution().ordinal())
                    .build();
        }

        private NbtMap adjustment(BiomeElementData data) {
            NbtMapBuilder result = NbtMap.builder()
                    .putFloat("noiseFrequencyScale", data.getNoiseFrequencyScale())
                    .putFloat("noiseLowerBound", data.getNoiseLowerBound())
                    .putFloat("noiseUpperBound", data.getNoiseUpperBound());
            expression(result, "heightMin", data.getHeightMinType(), data.getHeightMin());
            expression(result, "heightMax", data.getHeightMaxType(), data.getHeightMax());
            return result.putCompound("adjustedMaterials", materials(data.getAdjustedMaterials())).build();
        }

        private void expression(NbtMapBuilder result, String key, ExpressionOp type, String value) {
            if (type != null) {
                result.putInt(key + "Type", type.ordinal());
            }
            result.putShort(key, index(value));
        }

        private NbtMap overworld(BiomeOverworldGenRulesData data) {
            return NbtMap.builder()
                    .putList("hillsTransformations", NbtType.COMPOUND, weighted(data.getHillsTransformations()))
                    .putList("mutateTransformations", NbtType.COMPOUND, weighted(data.getMutateTransformations()))
                    .putList("riverTransformations", NbtType.COMPOUND, weighted(data.getRiverTransformations()))
                    .putList("shoreTransformations", NbtType.COMPOUND, weighted(data.getShoreTransformations()))
                    .putList("preHillsEdge", NbtType.COMPOUND, conditions(data.getPreHillsEdgeTransformations()))
                    .putList("postShoreEdge", NbtType.COMPOUND, conditions(data.getPostShoreTransformations()))
                    .putList("climate", NbtType.COMPOUND, data.getClimateTransformations().stream()
                            .map(entry -> NbtMap.builder()
                                    .putInt("temperature", entry.getTemperature().ordinal())
                                    .putLong("weight", entry.getWeight())
                                    .build())
                            .toList())
                    .build();
        }

        private List<NbtMap> weighted(List<BiomeWeightedData> biomes) {
            return biomes.stream().map(entry -> NbtMap.builder()
                    .putShort("biomeIdentifier", index(entry.getBiome()))
                    .putInt("weight", entry.getWeight())
                    .build()).toList();
        }

        private List<NbtMap> conditions(List<BiomeConditionalTransformationData> transformations) {
            return transformations.stream().map(entry -> NbtMap.builder()
                    .putList("transformsInto", NbtType.COMPOUND, weighted(entry.getWeightedBiomes()))
                    .putShort("conditionJson", index(entry.getConditionJson()))
                    .putLong("minPassingNeighbors", entry.getMinPassingNeighbors())
                    .build()).toList();
        }
    }

    private static int blockId(BlockDefinition block) {
        return block == null ? -1 : block.getRuntimeId();
    }

    private static NbtMap materials(BiomeSurfaceMaterialData data) {
        return NbtMap.builder()
                .putInt("topBlock", blockId(data.getTopBlock()))
                .putInt("midBlock", blockId(data.getMidBlock()))
                .putInt("seaFloorBlock", blockId(data.getSeaFloorBlock()))
                .putInt("foundationBlock", blockId(data.getFoundationBlock()))
                .putInt("seaBlock", blockId(data.getSeaBlock()))
                .putInt("seaFloorDepth", data.getSeaFloorDepth())
                .build();
    }

    private static NbtMap surface(BiomeSurfaceBuilderData data) {
        NbtMapBuilder result = NbtMap.builder();
        if (data.getSurfaceMaterials() != null) {
            result.putCompound("surfaceMaterials", materials(data.getSurfaceMaterials()));
        }
        result.putBoolean("hasDefaultOverworldSurface", data.isHasDefaultOverworldSurface())
                .putBoolean("hasSwampSurface", data.isHasSwampSurface())
                .putBoolean("hasFrozenOceanSurface", data.isHasFrozenOceanSurface())
                .putBoolean("hasTheEndSurface", data.isHasTheEndSurface());
        BiomeMesaSurfaceData mesa = data.getMesaSurface();
        if (mesa != null) {
            result.putCompound("mesaSurface", NbtMap.builder()
                    .putInt("clayMaterial", blockId(mesa.getClayMaterial()))
                    .putInt("hardClayMaterial", blockId(mesa.getHardClayMaterial()))
                    .putBoolean("brycePillars", mesa.isBrycePillars())
                    .putBoolean("hasForest", mesa.isHasForest())
                    .build());
        }
        BiomeCappedSurfaceData capped = data.getCappedSurface();
        if (capped != null) {
            result.putCompound("cappedSurface", NbtMap.builder()
                    .putList("floorBlocks", NbtType.INT, blockIds(capped.getFloorBlocks()))
                    .putList("ceilingBlocks", NbtType.INT, blockIds(capped.getCeilingBlocks()))
                    .putInt("seaBlock", blockId(capped.getSeaBlock()))
                    .putInt("foundationBlock", blockId(capped.getFoundationBlock()))
                    .putInt("beachBlock", blockId(capped.getBeachBlock()))
                    .build());
        }
        if (data.getNoiseGradientSurface() != null) {
            result.putCompound("noiseGradientSurface", gradient(data.getNoiseGradientSurface()));
        }
        return result.build();
    }

    private static List<Integer> blockIds(List<BlockDefinition> blocks) {
        return blocks.stream().map(BiomeDefinitionsGenerator::blockId).toList();
    }

    private static NbtMap gradient(BiomeNoiseGradientSurfaceData data) {
        return NbtMap.builder()
                .putList("nonReplaceableBlocks", NbtType.INT, data.getNonReplaceableBlocks())
                .putList("gradientBlocks", NbtType.COMPOUND, data.getGradientBlocks().stream()
                        .map(BiomeDefinitionsGenerator::gradientBlock).toList())
                .putCompound("noise", NbtMap.builder()
                        .putString("name", data.getNoise())
                        .putInt("firstOctave", data.getFirstOctave())
                        .putList("amplitudes", NbtType.FLOAT, data.getAmplitudes())
                        .build())
                .build();
    }

    private static NbtMap gradientBlock(NoiseBlockSpecifier data) {
        return NbtMap.builder()
                .putString("noise", data.getNoise())
                .putFloat("threshold", data.getThreshold())
                .putCompound("range", NbtMap.builder()
                        .putFloat("min", data.getRangeMin())
                        .putFloat("max", data.getRangeMax())
                        .build())
                .putInt("block", data.getBlock())
                .build();
    }
}
