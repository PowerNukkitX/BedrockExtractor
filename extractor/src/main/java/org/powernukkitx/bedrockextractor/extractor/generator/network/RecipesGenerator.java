package org.powernukkitx.bedrockextractor.extractor.generator.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.ContainerMixData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.PotionMixData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.RecipeUnlockingRequirement;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.CraftingRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.MultiRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTransformRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTrimRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.DefaultDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.InvalidDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemTagDescriptor;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes crafting recipes and brewing mixes in packet order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class RecipesGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/recipes.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        CraftingDataPacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().craftingData();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null) {
            throw new IOException("Missing CraftingDataPacket");
        }

        Map<Integer, String> names = new HashMap<>();
        if (!packet.getPotionMixData().isEmpty() || !packet.getContainerMixData().isEmpty()) {
            for (ItemDefinition item : ItemPaletteGenerator.registry(context).getItems()) {
                names.put(item.getRuntimeId(), item.getIdentifier());
            }
        }
        JsonObject root = new JsonObject();
        root.addProperty("version", context.protocol());
        root.add("recipes", recipes(packet));
        root.add("potionMixes", potionMixes(packet, names));
        root.add("containerMixes", containerMixes(packet, names));
        return new OutputFile(path(), JsonWriter.write(root, true));
    }

    private static JsonArray recipes(CraftingDataPacket packet) throws IOException {
        JsonArray entries = new JsonArray();
        // Type numbers follow the order of the lists on the wire.
        addCrafting(entries, 0, packet.getShapedData());
        addCrafting(entries, 1, packet.getShapelessData());
        for (MultiRecipeData recipe : packet.getMultiData()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("type", 2);
            entry.addProperty("uuid", recipe.getUuid().toString());
            entry.addProperty("netId", signedNetId(recipe.getNetId()));
            entries.add(entry);
        }
        addCrafting(entries, 3, packet.getShapelessUserData());
        addCrafting(entries, 4, packet.getShapelessChemistryData());
        addCrafting(entries, 5, packet.getShapedChemistryData());
        for (SmithingTransformRecipeData recipe : packet.getSmithingTransformData()) {
            JsonObject entry = smithing(recipe.getId(), 6, recipe.getNetId(),
                    recipe.getBase(), recipe.getAddition(), recipe.getTemplate());
            entry.add("result", output(recipe.getResult()));
            entry.addProperty("block", recipe.getTag());
            entries.add(entry);
        }
        for (SmithingTrimRecipeData recipe : packet.getSmithingTrimData()) {
            JsonObject entry = smithing(recipe.getId(), 7, recipe.getNetId(),
                    recipe.getBase(), recipe.getAddition(), recipe.getTemplate());
            entry.addProperty("block", recipe.getTag());
            entries.add(entry);
        }
        return entries;
    }

    private static void addCrafting(JsonArray entries, int type, List<? extends CraftingRecipeData> recipes) throws IOException {
        for (CraftingRecipeData recipe : recipes) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", recipe.getId());
            entry.addProperty("type", type);
            JsonArray outputs = new JsonArray();
            for (ItemData item : recipe.getResults()) {
                outputs.add(output(item));
            }
            if (recipe instanceof ShapedRecipeData shaped) {
                JsonObject input = new JsonObject();
                JsonArray shape = shape(shaped, input);
                entry.add("input", input);
                entry.add("output", outputs);
                entry.add("shape", shape);
            } else {
                entry.add("input", descriptors(recipe.getIngredients()));
                entry.add("output", outputs);
            }
            entry.addProperty("block", recipe.getTag());
            entry.addProperty("uuid", recipe.getUuid().toString());
            entry.addProperty("netId", signedNetId(recipe.getNetId()));
            entry.addProperty("priority", recipe.getPriority());
            if (recipe instanceof ShapedRecipeData shaped) {
                entry.addProperty("width", shaped.getWidth());
                entry.addProperty("height", shaped.getHeight());
            }
            RecipeUnlockingRequirement requirement = recipe.getRequirement();
            if (requirement != null && !requirement.isInvalid()) {
                JsonObject unlocking = new JsonObject();
                unlocking.addProperty("context", requirement.getContext().ordinal());
                unlocking.add("items", descriptors(requirement.getIngredients()));
                entry.add("unlockingRequirements", unlocking);
            }
            entries.add(entry);
        }
    }

    private static JsonArray shape(ShapedRecipeData recipe, JsonObject input) throws IOException {
        Map<ItemDescriptorWithCount, String> letters = new HashMap<>();
        JsonArray rows = new JsonArray();
        for (int y = 0; y < recipe.getHeight(); y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < recipe.getWidth(); x++) {
                ItemDescriptorWithCount ingredient = recipe.getIngredients().get(y * recipe.getWidth() + x);
                if (ingredient.getDescriptor() instanceof InvalidDescriptor) {
                    row.append(' ');
                    continue;
                }
                String letter = letters.get(ingredient);
                if (letter == null) {
                    letter = Character.toString('A' + letters.size());
                    letters.put(ingredient, letter);
                    input.add(letter, descriptor(ingredient));
                }
                row.append(letter);
            }
            rows.add(row.toString());
        }
        return rows;
    }

    private static JsonObject smithing(String id, int type, int netId, ItemDescriptorWithCount base,
                                       ItemDescriptorWithCount addition, ItemDescriptorWithCount template) throws IOException {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id);
        entry.addProperty("type", type);
        entry.addProperty("netId", signedNetId(netId));
        entry.add("base", descriptor(base));
        entry.add("addition", descriptor(addition));
        entry.add("template", descriptor(template));
        return entry;
    }

    private static int signedNetId(int netId) {
        return (netId >>> 1) ^ -(netId & 1);
    }

    private static JsonArray descriptors(List<ItemDescriptorWithCount> ingredients) throws IOException {
        JsonArray items = new JsonArray();
        for (ItemDescriptorWithCount ingredient : ingredients) {
            items.add(descriptor(ingredient));
        }
        return items;
    }

    private static JsonObject descriptor(ItemDescriptorWithCount ingredient) throws IOException {
        ItemDescriptor descriptor = ingredient.getDescriptor();
        JsonObject item = new JsonObject();
        item.addProperty("type", descriptor.getType().getSerializeName());
        item.addProperty("count", ingredient.getCount());
        if (descriptor instanceof DefaultDescriptor named) {
            String id = named.getIdentifier() == null ? named.getItemId().getIdentifier() : named.getIdentifier();
            item.addProperty("itemId", stripAux(id));
            // the wire sends the wildcard as 0x7fff, the file spells it -1
            int aux = named.getAuxValue() == Short.MAX_VALUE ? -1 : named.getAuxValue();
            item.addProperty("auxValue", aux);
        } else if (descriptor instanceof ItemTagDescriptor tag) {
            item.addProperty("itemTag", tag.getItemTag());
        } else {
            throw new IOException("Unsupported recipe descriptor " + descriptor.getType());
        }
        return item;
    }

    // the wire spells some ingredient names with the aux appended, like minecraft:stone:0
    static String stripAux(String id) {
        int last = id.lastIndexOf(':');
        if (last <= id.indexOf(':')) {
            return id;
        }
        String suffix = id.substring(last + 1);
        return suffix.matches("-?\\d+") ? id.substring(0, last) : id;
    }

    private static JsonObject output(ItemData item) throws IOException {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", item.getDefinition().getIdentifier());
        entry.addProperty("count", item.getCount());
        if (item.getDamage() != 0) {
            entry.addProperty("damage", item.getDamage());
        }
        NbtMap tag = item.getTag();
        if (tag != null && !tag.isEmpty()) {
            entry.addProperty("nbt_b64", BlockStateBase64.encodeTag(tag));
        }
        return entry;
    }

    private static JsonArray potionMixes(CraftingDataPacket packet, Map<Integer, String> names) throws IOException {
        JsonArray mixes = new JsonArray();
        for (PotionMixData mix : packet.getPotionMixData()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("inputId", itemName(names, mix.getInputId()));
            entry.addProperty("inputMeta", mix.getInputMeta());
            entry.addProperty("reagentId", itemName(names, mix.getReagentId()));
            entry.addProperty("reagentMeta", mix.getReagentMeta());
            entry.addProperty("outputId", itemName(names, mix.getOutputId()));
            entry.addProperty("outputMeta", mix.getOutputMeta());
            mixes.add(entry);
        }
        return mixes;
    }

    private static JsonArray containerMixes(CraftingDataPacket packet, Map<Integer, String> names) throws IOException {
        JsonArray mixes = new JsonArray();
        for (ContainerMixData mix : packet.getContainerMixData()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("inputId", itemName(names, mix.getInputId()));
            entry.addProperty("reagentId", itemName(names, mix.getReagentId()));
            entry.addProperty("outputId", itemName(names, mix.getOutputId()));
            mixes.add(entry);
        }
        return mixes;
    }

    private static String itemName(Map<Integer, String> names, int runtimeId) throws IOException {
        String name = names.get(runtimeId);
        if (name == null) {
            throw new IOException("Unknown item runtime ID " + runtimeId);
        }
        return name;
    }
}
