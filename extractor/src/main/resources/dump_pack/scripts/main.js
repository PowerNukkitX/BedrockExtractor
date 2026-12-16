import { BlockPermutation, BlockStates, BlockTypes, ItemStack, ItemTypes, system, world } from "@minecraft/server";
import { http, HttpHeader, HttpRequest, HttpRequestMethod } from "@minecraft/server-net";
import { DUMP_URL, ERROR_URL } from "./endpoint.js";

const MAX_INT_STATE = 64;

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

        const body = JSON.stringify({ blocks, blockTags, itemTags });
        post(DUMP_URL, "application/json", body).catch(reportError);
    } catch (error) {
        reportError(error);
    }
}

world.afterEvents.worldLoad.subscribe(() => {
    system.run(() => {
        system.runJob(collectAndSend());
    });
});
