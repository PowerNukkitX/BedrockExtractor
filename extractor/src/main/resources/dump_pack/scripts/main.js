import {
    BlockPermutation,
    BlockStates,
    BlockTypes,
    EffectTypes,
    EnchantmentTypes,
    ItemStack,
    ItemTypes,
    system,
    world
} from "@minecraft/server";
import { http, HttpHeader, HttpRequest, HttpRequestMethod } from "@minecraft/server-net";
import { DUMP_URL, ERROR_URL } from "./endpoint.js";

const MAX_INT_STATE = 64;
const COLOR_AREA = { x: 0, y: -64, z: 0 };
const COLOR_ROW = 16;

function compareStrings(a, b) {
    return a < b ? -1 : a > b ? 1 : 0;
}

function post(url, contentType, body) {
    const request = new HttpRequest(url)
        .setMethod(HttpRequestMethod.Post)
        .setBody(body)
        .setHeaders([new HttpHeader("Content-Type", contentType)]);
    return http.request(request);
}

function reportError(error) {
    let message;
    if (error instanceof Error) {
        const head = error.name ? `${error.name}: ${error.message}` : (error.message || String(error));
        message = error.stack ? `${head}\n${error.stack}` : head;
    } else {
        message = String(error);
    }
    post(ERROR_URL, "text/plain", message).catch(() => {});
}

// Legacy names like direction on an anvil share bits with a namespaced trait state,
// so setting one moves the other. Keep the namespaced one.
function dropAliases(id, base, states) {
    const defaults = base.getAllStates();
    const names = Object.keys(states);
    for (const name of names) {
        if (name.includes(":")) {
            continue;
        }
        let aliased = false;
        for (const value of states[name]) {
            if (value === defaults[name]) {
                continue;
            }
            const moved = BlockPermutation.resolve(id, { [name]: value }).getAllStates();
            if (names.some((other) => other !== name && other.includes(":") && moved[other] !== defaults[other])) {
                aliased = true;
                break;
            }
        }
        if (aliased) {
            delete states[name];
        }
    }
}

function sameColor(a, b) {
    return a[0] === b[0] && a[1] === b[1] && a[2] === b[2] && a[3] === b[3];
}

// each state gets a fresh spot two blocks apart, swapping block entities in place crashes the server
function colorSpot(index) {
    return {
        x: COLOR_AREA.x + (index % COLOR_ROW) * 2,
        y: COLOR_AREA.y + Math.floor(index / (COLOR_ROW * COLOR_ROW)) * 2,
        z: COLOR_AREA.z + (Math.floor(index / COLOR_ROW) % COLOR_ROW) * 2
    };
}

async function loadColorArea(dimension) {
    const { x, y, z } = COLOR_AREA;
    const far = { x: x + COLOR_ROW * 2 - 1, y, z: z + COLOR_ROW * 2 - 1 };
    dimension.runCommand(`tickingarea add ${x} ${y} ${z} ${far.x} ${far.y} ${far.z} extractor_colors`);
    for (;;) {
        try {
            if (dimension.getBlock(COLOR_AREA) && dimension.getBlock(far)) {
                return;
            }
        } catch {
        }
        await system.waitTicks(1);
    }
}

// map colors only come from a placed block, so every state gets placed.
// a block whose states all share one color is sent as a single entry
async function collectColors(blocks) {
    const colors = {};
    const dimension = world.getDimension("overworld");
    await loadColorArea(dimension);
    let index = 0;
    for (const id of Object.keys(blocks)) {
        const states = blocks[id];
        let combos = [{}];
        for (const name of Object.keys(states)) {
            const next = [];
            for (const combo of combos) {
                for (const value of states[name]) {
                    next.push({ ...combo, [name]: value });
                }
            }
            combos = next;
        }
        const entries = [];
        for (const combo of combos) {
            try {
                const block = dimension.getBlock(colorSpot(index++));
                block.setPermutation(BlockPermutation.resolve(id, combo));
                const color = block.getMapColor();
                entries.push([combo, [color.red, color.green, color.blue, color.alpha].map((c) => Math.round(c * 255))]);
            } catch {
            }
        }
        const uniform = entries.length === combos.length && entries.every((entry) => sameColor(entry[1], entries[0][1]));
        colors[id] = {
            defaults: BlockPermutation.resolve(id).getAllStates(),
            entries: uniform && entries.length > 0 ? [[{}, entries[0][1]]] : entries
        };
        await system.waitTicks(1);
    }
    return colors;
}

async function send(dump) {
    dump.blockColors = await collectColors(dump.blocks);
    await post(DUMP_URL, "application/json", JSON.stringify(dump));
}

function* collectAndSend() {
    try {
        const blocks = {};
        const blockTags = {};
        const itemTags = {};

        const stateValidValues = new Map();
        const blockIds = BlockTypes.getAll().map((type) => type.id).sort(compareStrings);

        for (const id of blockIds) {
            const base = BlockPermutation.resolve(id);
            const states = {};
            for (const stateName of Object.keys(base.getAllStates())) {
                let validValues = stateValidValues.get(stateName);
                if (validValues === undefined) {
                    const stateType = BlockStates.get(stateName);
                    validValues = stateType ? stateType.validValues : [];
                    stateValidValues.set(stateName, validValues);
                }
                const candidates = [];
                // Bedrock returns a native array without Symbol.iterator from validValues
                for (let i = 0; i < validValues.length; i++) {
                    candidates.push(validValues[i]);
                }
                // validValues is global per state, some blocks use a wider or narrower int range
                if (candidates.length > 0 && typeof candidates[0] === "number") {
                    for (let value = 0; value < MAX_INT_STATE; value++) {
                        if (!candidates.includes(value)) {
                            candidates.push(value);
                        }
                    }
                    candidates.sort((a, b) => a - b);
                }
                const accepted = [];
                for (const value of candidates) {
                    try {
                        // resolve clamps some out of range ints instead of throwing, and legacy
                        // states like color on terracotta swap the block type, so check both
                        const resolved = BlockPermutation.resolve(id, { [stateName]: value });
                        if (resolved.type.id === id && resolved.getState(stateName) === value) {
                            accepted.push(value);
                        }
                    } catch {
                    }
                }
                states[stateName] = accepted;
                yield;
            }
            dropAliases(id, base, states);
            blocks[id] = states;
            blockTags[id] = base.getTags();
            yield;
        }

        const itemTypes = ItemTypes.getAll().sort((a, b) => compareStrings(a.id, b.id));
        for (const type of itemTypes) {
            try {
                itemTags[type.id] = new ItemStack(type).getTags();
            } catch {
            }
            yield;
        }

        const enchantments = {};
        for (const type of EnchantmentTypes.getAll().sort((a, b) => compareStrings(a.id, b.id))) {
            enchantments[type.id] = type.maxLevel;
        }
        const effects = EffectTypes.getAll().map((type) => type.getName()).sort(compareStrings);

        send({ blocks, blockTags, itemTags, enchantments, effects }).catch(reportError);
    } catch (error) {
        reportError(error);
    }
}

world.afterEvents.worldLoad.subscribe(() => {
    system.run(() => {
        system.runJob(collectAndSend());
    });
});
