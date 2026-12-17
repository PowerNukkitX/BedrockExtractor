import { readFileSync, existsSync, readdirSync } from 'node:fs';
import { join } from 'node:path';

export const read = path => JSON.parse(readFileSync(path, 'utf8'));
const root = process.env.PROTOCOL_VERSIONS_DIR;
const numeric = new Intl.Collator('en', { numeric: true });
export const versions = root ? readdirSync(root)
  .filter(tag => /^v\d+\.\d+\.\d+(-preview\.\d+)?$/.test(tag) && existsSync(join(root, tag, 'index.json')))
  .map(tag => {
    const [release, preview] = tag.split('-preview.');
    const dir = join(root, tag);
    return { tag, release, preview: Number(preview ?? Infinity), dir, index: read(join(dir, 'index.json')) };
  })
  .sort((a, b) => numeric.compare(a.release, b.release) || a.preview - b.preview) : [];
const latest = versions.findLast(version => version.preview === Infinity) ?? versions.at(-1);
export const releaseTag = latest?.tag;
const dir = root ? latest?.dir : process.env.PROTOCOL_DIR;
if (!dir || !existsSync(join(dir, 'index.json'))) {
  throw new Error('Set PROTOCOL_DIR or PROTOCOL_VERSIONS_DIR to generated protocol data');
}
export const index = latest?.index ?? read(join(dir, 'index.json'));
if (index.formatVersion !== 2 || versions.some(v => v.index.formatVersion !== 2))
  throw new Error('Expected protocol format version 2');

export const display = name => name.replaceAll('(anonymous namespace)::', '').replaceAll('::', '.');
export const base = import.meta.env.BASE_URL;
export const categories = ['packets', 'structs', 'enums'];
export const hex = id => '0x' + id.toString(16).toUpperCase().padStart(2, '0');
index.packets.sort((a, b) => a.id - b.id);
export const entries = categories.flatMap(category => index[category].map(entry => ({
  ...entry, category, slug: entry.path.slice(0, -5).replaceAll('(anonymous_namespace)__', 'anonymous~'),
  model: read(join(dir, entry.path)), users: new Set()
})));
if (new Set(entries.map(entry => entry.slug)).size !== entries.length) throw new Error('Duplicate definition URL');
export const definitions = new Map(entries.map(entry => [entry.name, entry]));

function recordUses(node, owner) {
  for (const name of [node.type, node.enum, node.payload, node.tagType]) {
    const target = definitions.get(name);
    if (target && target !== owner) target.users.add(owner);
  }
  for (const child of [...node.fields ?? [], ...node.variants ?? [], node.items, node.keys,
    node.type === 'map' && node.values]) {
    if (child) recordUses(child, owner);
  }
}
for (const entry of entries) recordUses(entry.model, entry);
