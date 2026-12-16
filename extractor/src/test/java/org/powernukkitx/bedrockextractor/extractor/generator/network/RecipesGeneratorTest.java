package org.powernukkitx.bedrockextractor.extractor.generator.network;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleBlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemVersion;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.ContainerMixData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.CraftingDataType;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.MaterialReducer;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.PotionMixData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.RecipeUnlockingRequirement;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.RecipeUnlockingRequirement.UnlockingContext;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.MultiRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapelessRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTransformRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTrimRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.DefaultDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.InvalidDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemTagDescriptor;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.generator.Generators;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks recipe type numbering, ZigZag net ids, descriptors, mixes, exact layout and error paths.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class RecipesGeneratorTest {
    private static final String OUTPUT_PATH = "gamedata/recipes.json";
    private static final int PROTOCOL = Bedrock_v2225.CODEC.getProtocolVersion();

    private final RecipesGenerator generator = new RecipesGenerator();

    @Test
    void registeredInGeneratorsWithExactPath() {
        assertEquals(OUTPUT_PATH, generator.path());

        List<Generator> matches = Generators.all().stream()
                .filter(RecipesGenerator.class::isInstance)
                .toList();
        assertEquals(1, matches.size());
        assertEquals(OUTPUT_PATH, matches.getFirst().path());
    }

    @Test
    void reproducesAllVerbatimSamplesByteForByte() throws Exception {
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        SimpleItemDefinition stick = registerItem(itemRegistry, "minecraft:stick", 320);
        SimpleItemDefinition barrel = registerItem(itemRegistry, "minecraft:barrel", -203);
        SimpleItemDefinition milkBucket = registerItem(itemRegistry, "minecraft:milk_bucket", 361);
        SimpleItemDefinition sugar = registerItem(itemRegistry, "minecraft:sugar", 412);
        SimpleItemDefinition wheat = registerItem(itemRegistry, "minecraft:wheat", 336);
        SimpleItemDefinition cake = registerItem(itemRegistry, "minecraft:cake", 418);
        SimpleItemDefinition bucket = registerItem(itemRegistry, "minecraft:bucket", 360);
        SimpleItemDefinition chest = registerItem(itemRegistry, "minecraft:chest", 54);
        SimpleItemDefinition gunpowder = registerItem(itemRegistry, "minecraft:gunpowder", 329);
        SimpleItemDefinition limeDye = registerItem(itemRegistry, "minecraft:lime_dye", 405);
        SimpleItemDefinition fireworkStar = registerItem(itemRegistry, "minecraft:firework_star", 520);
        SimpleItemDefinition deepslateBricks = registerItem(itemRegistry, "minecraft:deepslate_bricks", -391);
        SimpleItemDefinition crackedDeepslateBricks = registerItem(itemRegistry, "minecraft:cracked_deepslate_bricks", -410);
        SimpleItemDefinition bundle = registerItem(itemRegistry, "minecraft:bundle", 267);
        SimpleItemDefinition inkSac = registerItem(itemRegistry, "minecraft:ink_sac", 415);
        SimpleItemDefinition blackBundle = registerItem(itemRegistry, "minecraft:black_bundle", 268);
        SimpleItemDefinition diamondAxe = registerItem(itemRegistry, "minecraft:diamond_axe", 319);
        SimpleItemDefinition netheriteIngot = registerItem(itemRegistry, "minecraft:netherite_ingot", 609);
        SimpleItemDefinition netheriteTemplate = registerItem(itemRegistry, "minecraft:netherite_upgrade_smithing_template", 700);
        SimpleItemDefinition netheriteAxe = registerItem(itemRegistry, "minecraft:netherite_axe", 607);
        SimpleItemDefinition potion = registerItem(itemRegistry, "minecraft:potion", 426);
        SimpleItemDefinition splashPotion = registerItem(itemRegistry, "minecraft:splash_potion", 561);
        SimpleItemDefinition lingeringPotion = registerItem(itemRegistry, "minecraft:lingering_potion", 562);
        SimpleItemDefinition breezeRod = registerItem(itemRegistry, "minecraft:breeze_rod", 279);
        SimpleItemDefinition dragonBreath = registerItem(itemRegistry, "minecraft:dragon_breath", 560);

        CraftingDataPacket crafting = new CraftingDataPacket();

        ItemDescriptorWithCount stickWild = named(stick, -1);
        ItemDescriptorWithCount woodenSlabs = tagged("minecraft:wooden_slabs");
        crafting.getShapedData().add(ShapedRecipeData.shaped(
                "minecraft:barrel",
                3, 3,
                List.of(
                        stickWild, woodenSlabs, stickWild,
                        stickWild, emptySlot(), stickWild,
                        stickWild, woodenSlabs, stickWild),
                List.of(outputItem(barrel, 1)),
                UUID.fromString("7d7a4d88-ee3a-48e3-b546-ee8e2efb42d7"),
                "deprecated",
                -1,
                3998,
                false,
                RecipeUnlockingRequirement.INVALID));

        ItemDescriptorWithCount milkZero = named(milkBucket, 0);
        ItemDescriptorWithCount sugarWild = named(sugar, -1);
        ItemDescriptorWithCount eggTag = tagged("minecraft:egg");
        ItemDescriptorWithCount wheatWild = named(wheat, -1);
        crafting.getShapedData().add(ShapedRecipeData.shaped(
                "minecraft:cake",
                3, 3,
                List.of(
                        milkZero, milkZero, milkZero,
                        sugarWild, eggTag, sugarWild,
                        wheatWild, wheatWild, wheatWild),
                List.of(outputItem(cake, 1), outputItem(bucket, 3)),
                UUID.fromString("7132c2fa-a365-4690-99d4-f4433b11ecfd"),
                "crafting_table",
                0,
                3415,
                false,
                requirement(UnlockingContext.NONE, eggTag)));

        ItemDescriptorWithCount planksTag = tagged("minecraft:planks");
        crafting.getShapedData().add(ShapedRecipeData.shaped(
                "minecraft:Chest_recipeId",
                3, 3,
                List.of(
                        planksTag, planksTag, planksTag,
                        planksTag, emptySlot(), planksTag,
                        planksTag, planksTag, planksTag),
                List.of(outputItem(chest, 1)),
                UUID.fromString("72631aaf-4091-489c-8780-a74330835fe2"),
                "crafting_table",
                0,
                4065,
                false,
                new RecipeUnlockingRequirement(UnlockingContext.PLAYER_HAS_MANY_ITEMS)));

        NbtMap fireworkTag = NbtMap.builder()
                .putInt("customColor", -8337633)
                .putCompound("FireworksItem", NbtMap.builder()
                        .putByte("FireworkType", (byte) 0)
                        .putByte("FireworkTrail", (byte) 0)
                        .putByte("FireworkFlicker", (byte) 0)
                        .putByteArray("FireworkFade", new byte[0])
                        .putByteArray("FireworkColor", new byte[]{10})
                        .build())
                .build();
        crafting.getShapelessData().add(ShapelessRecipeData.shapeless(
                "paper_sulphur_dye_10_recipeId",
                List.of(named(gunpowder, -1), named(limeDye, -1)),
                List.of(ItemData.builder()
                        .definition(fireworkStar)
                        .count(1)
                        .damage(10)
                        .tag(fireworkTag)
                        .build()),
                UUID.fromString("62071d21-9db9-440c-820d-dd6791f73562"),
                "crafting_table",
                50,
                2792,
                RecipeUnlockingRequirement.INVALID));

        ItemDescriptorWithCount deepslateDesc = named(deepslateBricks, -1);
        crafting.getShapelessData().add(ShapelessRecipeData.shapeless(
                "minecraft:cracked_deepslate_bricks_furnace",
                List.of(deepslateDesc),
                List.of(outputItem(crackedDeepslateBricks, 1)),
                UUID.fromString("16ad5ef0-d7b6-4777-9899-0334a41b21f3"),
                "furnace",
                310,
                3027,
                requirement(UnlockingContext.NONE, deepslateDesc)));

        crafting.getMultiData().add(MultiRecipeData.of(
                UUID.fromString("442d85ed-8272-4543-a6f1-418f90ded05d"), 2864));
        crafting.getMultiData().add(MultiRecipeData.of(
                UUID.fromString("8b36268c-1829-483c-a0f1-993b7156a8f2"), 2866));
        crafting.getMultiData().add(MultiRecipeData.of(
                UUID.fromString("602234e4-cac1-4353-8bb7-b1ebff70024b"), 2867));

        ItemDescriptorWithCount inkSacDesc = named(inkSac, -1);
        crafting.getShapelessUserData().add(ShapelessRecipeData.of(
                CraftingDataType.SHULKER_BOX,
                "bundle_dye_0",
                List.of(named(bundle, -1), inkSacDesc),
                List.of(outputItem(blackBundle, 1)),
                UUID.fromString("b3840292-a2a7-4762-a814-32e3e7ee7dc0"),
                "crafting_table",
                0,
                994,
                requirement(UnlockingContext.NONE, inkSacDesc)));

        crafting.getSmithingTransformData().add(SmithingTransformRecipeData.of(
                "minecraft:smithing_netherite_axe",
                named(netheriteTemplate, -1),
                named(diamondAxe, -1),
                named(netheriteIngot, -1),
                outputItem(netheriteAxe, 1),
                "smithing_table",
                4431));

        crafting.getSmithingTrimData().add(SmithingTrimRecipeData.of(
                "minecraft:smithing_armor_trim",
                tagged("minecraft:trimmable_armors"),
                tagged("minecraft:trim_materials"),
                tagged("minecraft:trim_templates"),
                "smithing_table",
                4430));

        crafting.getPotionMixData().add(new PotionMixData(
                potion.getRuntimeId(), 4, breezeRod.getRuntimeId(), 0, potion.getRuntimeId(), 43));
        crafting.getPotionMixData().add(new PotionMixData(
                splashPotion.getRuntimeId(), 4, breezeRod.getRuntimeId(), 0, splashPotion.getRuntimeId(), 43));
        crafting.getPotionMixData().add(new PotionMixData(
                lingeringPotion.getRuntimeId(), 4, breezeRod.getRuntimeId(), 0, lingeringPotion.getRuntimeId(), 43));

        crafting.getContainerMixData().add(new ContainerMixData(
                potion.getRuntimeId(), gunpowder.getRuntimeId(), splashPotion.getRuntimeId()));
        crafting.getContainerMixData().add(new ContainerMixData(
                splashPotion.getRuntimeId(), dragonBreath.getRuntimeId(), lingeringPotion.getRuntimeId()));

        OutputFile file = generator.generate(context(captureWith(itemRegistry, crafting), new BlockPalette(List.of())));

        String expected = """
                {
                  "version": 2225,
                  "recipes": [
                    {
                      "id": "minecraft:barrel",
                      "type": 0,
                      "input": {
                        "A": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stick",
                          "auxValue": -1
                        },
                        "B": {
                          "type": "item_tag",
                          "count": 1,
                          "itemTag": "minecraft:wooden_slabs"
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:barrel",
                          "count": 1
                        }
                      ],
                      "shape": [
                        "ABA",
                        "A A",
                        "ABA"
                      ],
                      "block": "deprecated",
                      "uuid": "7d7a4d88-ee3a-48e3-b546-ee8e2efb42d7",
                      "netId": 1999,
                      "priority": -1,
                      "width": 3,
                      "height": 3
                    },
                    {
                      "id": "minecraft:cake",
                      "type": 0,
                      "input": {
                        "A": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:milk_bucket",
                          "auxValue": 0
                        },
                        "B": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:sugar",
                          "auxValue": -1
                        },
                        "C": {
                          "type": "item_tag",
                          "count": 1,
                          "itemTag": "minecraft:egg"
                        },
                        "D": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:wheat",
                          "auxValue": -1
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:cake",
                          "count": 1
                        },
                        {
                          "id": "minecraft:bucket",
                          "count": 3
                        }
                      ],
                      "shape": [
                        "AAA",
                        "BCB",
                        "DDD"
                      ],
                      "block": "crafting_table",
                      "uuid": "7132c2fa-a365-4690-99d4-f4433b11ecfd",
                      "netId": -1708,
                      "priority": 0,
                      "width": 3,
                      "height": 3,
                      "unlockingRequirements": {
                        "context": 0,
                        "items": [
                          {
                            "type": "item_tag",
                            "count": 1,
                            "itemTag": "minecraft:egg"
                          }
                        ]
                      }
                    },
                    {
                      "id": "minecraft:Chest_recipeId",
                      "type": 0,
                      "input": {
                        "A": {
                          "type": "item_tag",
                          "count": 1,
                          "itemTag": "minecraft:planks"
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:chest",
                          "count": 1
                        }
                      ],
                      "shape": [
                        "AAA",
                        "A A",
                        "AAA"
                      ],
                      "block": "crafting_table",
                      "uuid": "72631aaf-4091-489c-8780-a74330835fe2",
                      "netId": -2033,
                      "priority": 0,
                      "width": 3,
                      "height": 3,
                      "unlockingRequirements": {
                        "context": 3,
                        "items": []
                      }
                    },
                    {
                      "id": "paper_sulphur_dye_10_recipeId",
                      "type": 1,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:gunpowder",
                          "auxValue": -1
                        },
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:lime_dye",
                          "auxValue": -1
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:firework_star",
                          "count": 1,
                          "damage": 10,
                          "nbt_b64": "CgAACg0ARmlyZXdvcmtzSXRlbQcNAEZpcmV3b3JrQ29sb3IBAAAACgcMAEZpcmV3b3JrRmFkZQAAAAABDwBGaXJld29ya0ZsaWNrZXIAAQ0ARmlyZXdvcmtUcmFpbAABDABGaXJld29ya1R5cGUAAAMLAGN1c3RvbUNvbG9yH8eA/wA="
                        }
                      ],
                      "block": "crafting_table",
                      "uuid": "62071d21-9db9-440c-820d-dd6791f73562",
                      "netId": 1396,
                      "priority": 50
                    },
                    {
                      "id": "minecraft:cracked_deepslate_bricks_furnace",
                      "type": 1,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:deepslate_bricks",
                          "auxValue": -1
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:cracked_deepslate_bricks",
                          "count": 1
                        }
                      ],
                      "block": "furnace",
                      "uuid": "16ad5ef0-d7b6-4777-9899-0334a41b21f3",
                      "netId": -1514,
                      "priority": 310,
                      "unlockingRequirements": {
                        "context": 0,
                        "items": [
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "minecraft:deepslate_bricks",
                            "auxValue": -1
                          }
                        ]
                      }
                    },
                    {
                      "type": 2,
                      "uuid": "442d85ed-8272-4543-a6f1-418f90ded05d",
                      "netId": 1432
                    },
                    {
                      "type": 2,
                      "uuid": "8b36268c-1829-483c-a0f1-993b7156a8f2",
                      "netId": 1433
                    },
                    {
                      "type": 2,
                      "uuid": "602234e4-cac1-4353-8bb7-b1ebff70024b",
                      "netId": -1434
                    },
                    {
                      "id": "bundle_dye_0",
                      "type": 3,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:bundle",
                          "auxValue": -1
                        },
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:ink_sac",
                          "auxValue": -1
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:black_bundle",
                          "count": 1
                        }
                      ],
                      "block": "crafting_table",
                      "uuid": "b3840292-a2a7-4762-a814-32e3e7ee7dc0",
                      "netId": 497,
                      "priority": 0,
                      "unlockingRequirements": {
                        "context": 0,
                        "items": [
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "minecraft:ink_sac",
                            "auxValue": -1
                          }
                        ]
                      }
                    },
                    {
                      "id": "minecraft:smithing_netherite_axe",
                      "type": 6,
                      "netId": -2216,
                      "base": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:diamond_axe",
                        "auxValue": -1
                      },
                      "addition": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:netherite_ingot",
                        "auxValue": -1
                      },
                      "template": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:netherite_upgrade_smithing_template",
                        "auxValue": -1
                      },
                      "result": {
                        "id": "minecraft:netherite_axe",
                        "count": 1
                      },
                      "block": "smithing_table"
                    },
                    {
                      "id": "minecraft:smithing_armor_trim",
                      "type": 7,
                      "netId": 2215,
                      "base": {
                        "type": "item_tag",
                        "count": 1,
                        "itemTag": "minecraft:trimmable_armors"
                      },
                      "addition": {
                        "type": "item_tag",
                        "count": 1,
                        "itemTag": "minecraft:trim_materials"
                      },
                      "template": {
                        "type": "item_tag",
                        "count": 1,
                        "itemTag": "minecraft:trim_templates"
                      },
                      "block": "smithing_table"
                    }
                  ],
                  "potionMixes": [
                    {
                      "inputId": "minecraft:potion",
                      "inputMeta": 4,
                      "reagentId": "minecraft:breeze_rod",
                      "reagentMeta": 0,
                      "outputId": "minecraft:potion",
                      "outputMeta": 43
                    },
                    {
                      "inputId": "minecraft:splash_potion",
                      "inputMeta": 4,
                      "reagentId": "minecraft:breeze_rod",
                      "reagentMeta": 0,
                      "outputId": "minecraft:splash_potion",
                      "outputMeta": 43
                    },
                    {
                      "inputId": "minecraft:lingering_potion",
                      "inputMeta": 4,
                      "reagentId": "minecraft:breeze_rod",
                      "reagentMeta": 0,
                      "outputId": "minecraft:lingering_potion",
                      "outputMeta": 43
                    }
                  ],
                  "containerMixes": [
                    {
                      "inputId": "minecraft:potion",
                      "reagentId": "minecraft:gunpowder",
                      "outputId": "minecraft:splash_potion"
                    },
                    {
                      "inputId": "minecraft:splash_potion",
                      "reagentId": "minecraft:dragon_breath",
                      "outputId": "minecraft:lingering_potion"
                    }
                  ]
                }
                """;
        assertEquals(OUTPUT_PATH, file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void assignsAllEightTypesInWireOrderAppliesZigZagAndOmitsExtraPacketFields() throws Exception {
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        SimpleItemDefinition stone = registerItem(itemRegistry, "minecraft:stone", 1);
        SimpleItemDefinition stick = registerItem(itemRegistry, "minecraft:stick", 2);

        CraftingDataPacket crafting = new CraftingDataPacket();
        crafting.setCleanRecipes(true);
        Object2IntOpenHashMap<ItemDefinition> reducerOutputs = new Object2IntOpenHashMap<>();
        reducerOutputs.put(stick, 2);
        crafting.getMaterialReducers().add(new MaterialReducer(stone.getRuntimeId(), reducerOutputs));

        crafting.getShapedData().add(ShapedRecipeData.shaped(
                "z_shaped", 1, 1, List.of(named(stone, -1)), List.of(outputItem(stick, 1)),
                UUID.fromString("00000000-0000-0000-0000-000000000001"), "crafting_table", 0, 1, true,
                RecipeUnlockingRequirement.INVALID));
        crafting.getShapelessData().add(ShapelessRecipeData.shapeless(
                "a_shapeless", List.of(named(stone, 0)), List.of(outputItem(stick, 1)),
                UUID.fromString("00000000-0000-0000-0000-000000000002"), "crafting_table", 0, 2,
                RecipeUnlockingRequirement.INVALID));
        crafting.getMultiData().add(MultiRecipeData.of(
                UUID.fromString("00000000-0000-0000-0000-000000000003"), 3));
        crafting.getShapelessUserData().add(ShapelessRecipeData.shulkerBox(
                "user_data", List.of(named(stone, -1)), List.of(outputItem(stick, 1)),
                UUID.fromString("00000000-0000-0000-0000-000000000004"), "crafting_table", 0, 4));
        crafting.getShapelessChemistryData().add(ShapelessRecipeData.shapelessChemistry(
                "chem_shapeless", List.of(named(stone, -1)), List.of(outputItem(stick, 1)),
                UUID.fromString("00000000-0000-0000-0000-000000000005"), "lab_table", 1, 5));
        crafting.getShapedChemistryData().add(ShapedRecipeData.shapedChemistry(
                "chem_shaped", 1, 1, List.of(named(stone, -1)), List.of(outputItem(stick, 1)),
                UUID.fromString("00000000-0000-0000-0000-000000000006"), "compound_creator", 2, 6, true));
        crafting.getSmithingTransformData().add(SmithingTransformRecipeData.of(
                "transform", named(stick, -1), named(stone, -1), named(stick, 0),
                outputItem(stone, 1), "smithing_table", 7));
        crafting.getSmithingTrimData().add(SmithingTrimRecipeData.of(
                "trim", tagged("minecraft:trimmable_armors"), tagged("minecraft:trim_materials"),
                tagged("minecraft:trim_templates"), "smithing_table", 8));

        OutputFile file = generator.generate(context(captureWith(itemRegistry, crafting), new BlockPalette(List.of())));

        String expected = """
                {
                  "version": 2225,
                  "recipes": [
                    {
                      "id": "z_shaped",
                      "type": 0,
                      "input": {
                        "A": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": -1
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:stick",
                          "count": 1
                        }
                      ],
                      "shape": [
                        "A"
                      ],
                      "block": "crafting_table",
                      "uuid": "00000000-0000-0000-0000-000000000001",
                      "netId": -1,
                      "priority": 0,
                      "width": 1,
                      "height": 1
                    },
                    {
                      "id": "a_shapeless",
                      "type": 1,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": 0
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:stick",
                          "count": 1
                        }
                      ],
                      "block": "crafting_table",
                      "uuid": "00000000-0000-0000-0000-000000000002",
                      "netId": 1,
                      "priority": 0
                    },
                    {
                      "type": 2,
                      "uuid": "00000000-0000-0000-0000-000000000003",
                      "netId": -2
                    },
                    {
                      "id": "user_data",
                      "type": 3,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": -1
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:stick",
                          "count": 1
                        }
                      ],
                      "block": "crafting_table",
                      "uuid": "00000000-0000-0000-0000-000000000004",
                      "netId": 2,
                      "priority": 0
                    },
                    {
                      "id": "chem_shapeless",
                      "type": 4,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": -1
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:stick",
                          "count": 1
                        }
                      ],
                      "block": "lab_table",
                      "uuid": "00000000-0000-0000-0000-000000000005",
                      "netId": -3,
                      "priority": 1
                    },
                    {
                      "id": "chem_shaped",
                      "type": 5,
                      "input": {
                        "A": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": -1
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:stick",
                          "count": 1
                        }
                      ],
                      "shape": [
                        "A"
                      ],
                      "block": "compound_creator",
                      "uuid": "00000000-0000-0000-0000-000000000006",
                      "netId": 3,
                      "priority": 2,
                      "width": 1,
                      "height": 1
                    },
                    {
                      "id": "transform",
                      "type": 6,
                      "netId": -4,
                      "base": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:stone",
                        "auxValue": -1
                      },
                      "addition": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:stick",
                        "auxValue": 0
                      },
                      "template": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:stick",
                        "auxValue": -1
                      },
                      "result": {
                        "id": "minecraft:stone",
                        "count": 1
                      },
                      "block": "smithing_table"
                    },
                    {
                      "id": "trim",
                      "type": 7,
                      "netId": 4,
                      "base": {
                        "type": "item_tag",
                        "count": 1,
                        "itemTag": "minecraft:trimmable_armors"
                      },
                      "addition": {
                        "type": "item_tag",
                        "count": 1,
                        "itemTag": "minecraft:trim_materials"
                      },
                      "template": {
                        "type": "item_tag",
                        "count": 1,
                        "itemTag": "minecraft:trim_templates"
                      },
                      "block": "smithing_table"
                    }
                  ],
                  "potionMixes": [],
                  "containerMixes": []
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void preservesSpacesDeduplicatesShapedInputsKeepsShapelessDuplicatesAndOmitsBlockStateB64() throws Exception {
        BlockState oakPlanksState = new BlockState("minecraft:oak_planks", NbtMap.EMPTY, 18168865);
        BlockPalette palette = new BlockPalette(List.of(oakPlanksState));
        int oakPlanksRuntimeId = StateHash.of(oakPlanksState);

        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        SimpleItemDefinition dye = registerItem(itemRegistry, "minecraft:dye", 400);
        SimpleItemDefinition beetroot = registerItem(itemRegistry, "minecraft:beetroot", 457);
        SimpleItemDefinition oakPlanksItem = registerItem(itemRegistry, "minecraft:oak_planks", 5);

        CraftingDataPacket crafting = new CraftingDataPacket();

        ItemDescriptorWithCount dyeWild = named(dye, -1);
        ItemDescriptorWithCount dyeFour = named(dye, 4);
        ItemData blockOutput = ItemData.builder()
                .definition(oakPlanksItem)
                .count(4)
                .damage(0)
                .tag(NbtMap.EMPTY)
                .blockDefinition(new SimpleBlockDefinition("minecraft:oak_planks", oakPlanksRuntimeId, NbtMap.EMPTY))
                .build();
        crafting.getShapedData().add(ShapedRecipeData.shaped(
                "padded_shape",
                3, 3,
                List.of(
                        emptySlot(), emptySlot(), emptySlot(),
                        emptySlot(), dyeWild, emptySlot(),
                        dyeFour, emptySlot(), dyeWild),
                List.of(blockOutput),
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                "crafting_table",
                0,
                10,
                false,
                new RecipeUnlockingRequirement(UnlockingContext.ALWAYS_UNLOCKED)));

        ItemDescriptorWithCount beetrootDesc = named(beetroot, -1);
        crafting.getShapelessData().add(ShapelessRecipeData.shapeless(
                "duplicate_ingredients",
                List.of(beetrootDesc, beetrootDesc, beetrootDesc),
                List.of(outputItem(oakPlanksItem, 1)),
                UUID.fromString("22222222-2222-2222-2222-222222222222"),
                "crafting_table",
                0,
                11,
                new RecipeUnlockingRequirement(UnlockingContext.PLAYER_IN_WATER)));

        crafting.getShapelessData().add(ShapelessRecipeData.shapeless(
                "null_requirement",
                List.of(beetrootDesc),
                List.of(outputItem(oakPlanksItem, 1)),
                UUID.fromString("33333333-3333-3333-3333-333333333333"),
                "crafting_table",
                0,
                12,
                null));

        OutputFile file = generator.generate(context(captureWith(itemRegistry, crafting), palette));

        String expected = """
                {
                  "version": 2225,
                  "recipes": [
                    {
                      "id": "padded_shape",
                      "type": 0,
                      "input": {
                        "A": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:dye",
                          "auxValue": -1
                        },
                        "B": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:dye",
                          "auxValue": 4
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:oak_planks",
                          "count": 4
                        }
                      ],
                      "shape": [
                        "   ",
                        " A ",
                        "B A"
                      ],
                      "block": "crafting_table",
                      "uuid": "11111111-1111-1111-1111-111111111111",
                      "netId": 5,
                      "priority": 0,
                      "width": 3,
                      "height": 3,
                      "unlockingRequirements": {
                        "context": 1,
                        "items": []
                      }
                    },
                    {
                      "id": "duplicate_ingredients",
                      "type": 1,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:beetroot",
                          "auxValue": -1
                        },
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:beetroot",
                          "auxValue": -1
                        },
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:beetroot",
                          "auxValue": -1
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:oak_planks",
                          "count": 1
                        }
                      ],
                      "block": "crafting_table",
                      "uuid": "22222222-2222-2222-2222-222222222222",
                      "netId": -6,
                      "priority": 0,
                      "unlockingRequirements": {
                        "context": 2,
                        "items": []
                      }
                    },
                    {
                      "id": "null_requirement",
                      "type": 1,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:beetroot",
                          "auxValue": -1
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:oak_planks",
                          "count": 1
                        }
                      ],
                      "block": "crafting_table",
                      "uuid": "33333333-3333-3333-3333-333333333333",
                      "netId": 6,
                      "priority": 0
                    }
                  ],
                  "potionMixes": [],
                  "containerMixes": []
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void writesEmptyArraysWhenCraftingDataHasNoEntries() throws Exception {
        OutputFile file = generator.generate(context(
                captureWith(new ItemComponentPacket(), new CraftingDataPacket()),
                new BlockPalette(List.of())));

        String expected = """
                {
                  "version": 2225,
                  "recipes": [],
                  "potionMixes": [],
                  "containerMixes": []
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionWhenCaptureOrRequiredPacketsAreMissing() throws Exception {
        assertThrows(IOException.class, () -> generator.generate(context(null, new BlockPalette(List.of()))));

        PacketCapture onlyItems = PacketCapture.fromFixture(encodeFixture(
                PROTOCOL, Bedrock_v2225.CODEC, List.of(new ItemComponentPacket())));
        assertThrows(IOException.class, () -> generator.generate(context(onlyItems, new BlockPalette(List.of()))));

        CraftingDataPacket craftingWithMix = new CraftingDataPacket();
        craftingWithMix.getContainerMixData().add(new ContainerMixData(1, 2, 3));
        PacketCapture onlyCrafting = PacketCapture.fromFixture(encodeFixture(
                PROTOCOL, Bedrock_v2225.CODEC, List.of(craftingWithMix)));
        assertThrows(IOException.class, () -> generator.generate(context(onlyCrafting, new BlockPalette(List.of()))));
    }

    @Test
    void throwsIoExceptionWhenMixReferencesUnknownItemRuntimeId() {
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        SimpleItemDefinition potion = registerItem(itemRegistry, "minecraft:potion", 426);

        CraftingDataPacket badPotion = new CraftingDataPacket();
        badPotion.getPotionMixData().add(new PotionMixData(
                potion.getRuntimeId(), 0, 9999, 0, potion.getRuntimeId(), 1));
        IOException potionError = assertThrows(IOException.class, () -> generator.generate(
                context(captureWith(itemRegistry, badPotion), new BlockPalette(List.of()))));
        assertNotNull(potionError.getMessage());
        assertTrue(potionError.getMessage().contains("9999"), potionError::getMessage);

        CraftingDataPacket badContainer = new CraftingDataPacket();
        badContainer.getContainerMixData().add(new ContainerMixData(
                potion.getRuntimeId(), potion.getRuntimeId(), -7777));
        IOException containerError = assertThrows(IOException.class, () -> generator.generate(
                context(captureWith(itemRegistry, badContainer), new BlockPalette(List.of()))));
        assertNotNull(containerError.getMessage());
        assertTrue(containerError.getMessage().contains("-7777"), containerError::getMessage);
    }

    @Test
    void rewritesWildcardAuxValueFromShortMaxToMinusOne() throws Exception {
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        SimpleItemDefinition stick = registerItem(itemRegistry, "minecraft:stick", 320);
        SimpleItemDefinition stone = registerItem(itemRegistry, "minecraft:stone", 1);

        CraftingDataPacket crafting = new CraftingDataPacket();
        ItemDescriptorWithCount wireWildcard = named(stick, Short.MAX_VALUE);
        ItemDescriptorWithCount nonWildcard = named(stone, Short.MAX_VALUE - 1);

        crafting.getShapedData().add(ShapedRecipeData.shaped(
                "shaped_wildcard",
                2, 1,
                List.of(wireWildcard, nonWildcard),
                List.of(outputItem(stone, 1)),
                UUID.fromString("44444444-4444-4444-4444-444444444444"),
                "crafting_table",
                0,
                2,
                false,
                requirement(UnlockingContext.NONE, wireWildcard)));

        crafting.getShapelessData().add(ShapelessRecipeData.shapeless(
                "shapeless_wildcard",
                List.of(wireWildcard, named(stone, 0)),
                List.of(outputItem(stick, 1)),
                UUID.fromString("55555555-5555-5555-5555-555555555555"),
                "crafting_table",
                0,
                4,
                RecipeUnlockingRequirement.INVALID));

        crafting.getSmithingTransformData().add(SmithingTransformRecipeData.of(
                "smithing_wildcard",
                wireWildcard,
                wireWildcard,
                nonWildcard,
                outputItem(stone, 1),
                "smithing_table",
                6));

        OutputFile file = generator.generate(context(captureWith(itemRegistry, crafting), new BlockPalette(List.of())));

        String expected = """
                {
                  "version": 2225,
                  "recipes": [
                    {
                      "id": "shaped_wildcard",
                      "type": 0,
                      "input": {
                        "A": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stick",
                          "auxValue": -1
                        },
                        "B": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": 32766
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:stone",
                          "count": 1
                        }
                      ],
                      "shape": [
                        "AB"
                      ],
                      "block": "crafting_table",
                      "uuid": "44444444-4444-4444-4444-444444444444",
                      "netId": 1,
                      "priority": 0,
                      "width": 2,
                      "height": 1,
                      "unlockingRequirements": {
                        "context": 0,
                        "items": [
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "minecraft:stick",
                            "auxValue": -1
                          }
                        ]
                      }
                    },
                    {
                      "id": "shapeless_wildcard",
                      "type": 1,
                      "input": [
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stick",
                          "auxValue": -1
                        },
                        {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": 0
                        }
                      ],
                      "output": [
                        {
                          "id": "minecraft:stick",
                          "count": 1
                        }
                      ],
                      "block": "crafting_table",
                      "uuid": "55555555-5555-5555-5555-555555555555",
                      "netId": 2,
                      "priority": 0
                    },
                    {
                      "id": "smithing_wildcard",
                      "type": 6,
                      "netId": 3,
                      "base": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:stick",
                        "auxValue": -1
                      },
                      "addition": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:stone",
                        "auxValue": 32766
                      },
                      "template": {
                        "type": "name",
                        "count": 1,
                        "itemId": "minecraft:stick",
                        "auxValue": -1
                      },
                      "result": {
                        "id": "minecraft:stone",
                        "count": 1
                      },
                      "block": "smithing_table"
                    }
                  ],
                  "potionMixes": [],
                  "containerMixes": []
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void stripsNumericAuxSuffixFromDescriptorIdentifiers() throws Exception {
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        SimpleItemDefinition acaciaPlanks = registerItem(itemRegistry, "minecraft:acacia_planks", 5);
        SimpleItemDefinition potion = registerItem(itemRegistry, "minecraft:potion", 426);
        SimpleItemDefinition stick = registerItem(itemRegistry, "minecraft:stick", 320);
        SimpleItemDefinition stone = registerItem(itemRegistry, "minecraft:stone", 1);
        SimpleItemDefinition customPart = registerItem(itemRegistry, "custom:thing:part", 900);

        CraftingDataPacket crafting = new CraftingDataPacket();
        ItemDescriptorWithCount acaciaZero = named(acaciaPlanks, 0, "minecraft:acacia_planks:0");
        ItemDescriptorWithCount potion28 = named(potion, 28, "minecraft:potion:28");
        ItemDescriptorWithCount stickWild = named(stick, -1, "minecraft:stick:-1");
        ItemDescriptorWithCount stonePlain = named(stone, 0, "minecraft:stone");
        ItemDescriptorWithCount customNamed = named(customPart, 0, "custom:thing:part");

        crafting.getShapedData().add(ShapedRecipeData.shaped(
                "shaped_aux_suffixes",
                3, 2,
                List.of(
                        acaciaZero, potion28, stickWild,
                        stonePlain, customNamed, emptySlot()),
                List.of(outputItem(stone, 1)),
                UUID.fromString("66666666-6666-6666-6666-666666666666"),
                "crafting_table",
                0,
                14,
                false,
                requirement(UnlockingContext.NONE, acaciaZero, potion28, stickWild, stonePlain, customNamed)));

        OutputFile file = generator.generate(context(captureWith(itemRegistry, crafting), new BlockPalette(List.of())));

        String expected = """
                {
                  "version": 2225,
                  "recipes": [
                    {
                      "id": "shaped_aux_suffixes",
                      "type": 0,
                      "input": {
                        "A": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:acacia_planks",
                          "auxValue": 0
                        },
                        "B": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:potion",
                          "auxValue": 28
                        },
                        "C": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stick",
                          "auxValue": -1
                        },
                        "D": {
                          "type": "name",
                          "count": 1,
                          "itemId": "minecraft:stone",
                          "auxValue": 0
                        },
                        "E": {
                          "type": "name",
                          "count": 1,
                          "itemId": "custom:thing:part",
                          "auxValue": 0
                        }
                      },
                      "output": [
                        {
                          "id": "minecraft:stone",
                          "count": 1
                        }
                      ],
                      "shape": [
                        "ABC",
                        "DE "
                      ],
                      "block": "crafting_table",
                      "uuid": "66666666-6666-6666-6666-666666666666",
                      "netId": 7,
                      "priority": 0,
                      "width": 3,
                      "height": 2,
                      "unlockingRequirements": {
                        "context": 0,
                        "items": [
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "minecraft:acacia_planks",
                            "auxValue": 0
                          },
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "minecraft:potion",
                            "auxValue": 28
                          },
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "minecraft:stick",
                            "auxValue": -1
                          },
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "minecraft:stone",
                            "auxValue": 0
                          },
                          {
                            "type": "name",
                            "count": 1,
                            "itemId": "custom:thing:part",
                            "auxValue": 0
                          }
                        ]
                      }
                    }
                  ],
                  "potionMixes": [],
                  "containerMixes": []
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void stripAuxHandlesSuffixesAndPreservesPlainOrNonNumericNames() {
        assertEquals("minecraft:acacia_planks", RecipesGenerator.stripAux("minecraft:acacia_planks:0"));
        assertEquals("minecraft:potion", RecipesGenerator.stripAux("minecraft:potion:28"));
        assertEquals("minecraft:stick", RecipesGenerator.stripAux("minecraft:stick:-1"));
        assertEquals("minecraft:stone", RecipesGenerator.stripAux("minecraft:stone"));
        assertEquals("plain_item", RecipesGenerator.stripAux("plain_item"));
        assertEquals("minecraft:123", RecipesGenerator.stripAux("minecraft:123"));
        assertEquals("custom:thing:part", RecipesGenerator.stripAux("custom:thing:part"));
        assertEquals("custom:thing:", RecipesGenerator.stripAux("custom:thing:"));
        assertEquals("custom:thing:-", RecipesGenerator.stripAux("custom:thing:-"));
        assertEquals("custom:thing:1a", RecipesGenerator.stripAux("custom:thing:1a"));
    }

    @Test
    void captureFixtureHasNoItemIdWithMoreThanOneColon() throws Exception {
        PacketCapture capture;
        try (InputStream in = RecipesGeneratorTest.class.getResourceAsStream("/network/capture.bin")) {
            assertNotNull(in);
            capture = PacketCapture.fromFixture(in.readAllBytes());
        }

        OutputFile file = generator.generate(context(capture.protocolVersion(), capture, new BlockPalette(List.of())));
        JsonObject root = JsonParser.parseString(new String(file.content(), UTF_8)).getAsJsonObject();

        List<String> itemIds = new ArrayList<>();
        collectItemIds(root, itemIds);
        assertTrue(!itemIds.isEmpty(), "Expected at least one itemId in capture fixture recipes");
        for (String itemId : itemIds) {
            long colons = itemId.chars().filter(ch -> ch == ':').count();
            assertTrue(colons <= 1, () -> "Unexpected extra colon in itemId " + itemId);
        }
    }

    private static void collectItemIds(JsonElement element, List<String> itemIds) {
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("itemId") && obj.get("itemId").isJsonPrimitive()) {
                itemIds.add(obj.get("itemId").getAsString());
            }
            for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                collectItemIds(entry.getValue(), itemIds);
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                collectItemIds(child, itemIds);
            }
        }
    }

    private static SimpleItemDefinition registerItem(ItemComponentPacket packet, String id, int runtimeId) {
        SimpleItemDefinition def = new SimpleItemDefinition(id, runtimeId, ItemVersion.NONE, false, NbtMap.EMPTY);
        packet.getItems().add(def);
        return def;
    }

    private static ItemDescriptorWithCount named(ItemDefinition def, int auxValue) {
        return named(def, auxValue, def.getIdentifier());
    }

    private static ItemDescriptorWithCount named(ItemDefinition def, int auxValue, String identifier) {
        return new ItemDescriptorWithCount(new DefaultDescriptor(def, auxValue, identifier), 1);
    }

    private static ItemDescriptorWithCount tagged(String tag) {
        return new ItemDescriptorWithCount(new ItemTagDescriptor(tag), 1);
    }

    private static ItemDescriptorWithCount emptySlot() {
        return new ItemDescriptorWithCount(InvalidDescriptor.INSTANCE, 0);
    }

    private static ItemData outputItem(ItemDefinition def, int count) {
        return ItemData.builder().definition(def).count(count).build();
    }

    private static RecipeUnlockingRequirement requirement(
            UnlockingContext context,
            ItemDescriptorWithCount... items) {
        RecipeUnlockingRequirement requirement = new RecipeUnlockingRequirement(context);
        requirement.getIngredients().addAll(List.of(items));
        return requirement;
    }

    private static PacketCapture captureWith(ItemComponentPacket itemRegistry, CraftingDataPacket crafting) {
        return PacketCapture.builder(PROTOCOL)
                .accept(new StartGamePacket())
                .accept(itemRegistry)
                .accept(new CreativeContentPacket())
                .accept(crafting)
                .accept(new BiomeDefinitionListPacket())
                .accept(new AvailableEntityIdentifiersPacket())
                .accept(new TrimDataPacket())
                .accept(new VoxelShapesPacket())
                .accept(new JigsawStructureDataPacket())
                .accept(new AvailableCommandsPacket())
                .build();
    }

    private static GeneratorContext context(PacketCapture capture, BlockPalette palette) {
        return context(PROTOCOL, capture, palette);
    }

    private static GeneratorContext context(int protocol, PacketCapture capture, BlockPalette palette) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                protocol, null, List.of(), List.of(), List.of(), null, capture, palette);
    }

    private static byte[] encodeFixture(int protocolVersion, BedrockCodec codec, List<BedrockPacket> packets) throws IOException {
        BedrockCodecHelper helper = codec.createHelper();
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeInt(protocolVersion);
            out.writeInt(packets.size());
            for (BedrockPacket packet : packets) {
                int packetId = codec.getPacketDefinition(packet.getClass()).getId();
                ByteBuf buffer = Unpooled.buffer();
                try {
                    codec.tryEncode(helper, buffer, packet);
                    byte[] payload = new byte[buffer.readableBytes()];
                    buffer.readBytes(payload);
                    out.writeInt(packetId);
                    out.writeInt(payload.length);
                    out.write(payload);
                } finally {
                    buffer.release();
                }
            }
        }
        return raw.toByteArray();
    }
}
