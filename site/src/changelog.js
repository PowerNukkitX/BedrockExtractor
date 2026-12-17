import { join } from 'node:path';
import { categories, definitions, display, read, versions } from './protocol';

const protocols = new Map(versions.map(v => [v.index.protocol, v]));
export const groups = [
  ['Stable', versions.filter(v => v.preview === Infinity)],
  ['Preview', versions.filter(v => v.preview !== Infinity)],
  ['Protocol', [...protocols.values()].sort((a, b) => a.index.protocol - b.index.protocol)]
].map(([name, list]) => {
  const label = v => name === 'Protocol' ? v.index.protocol : v.tag;
  const comparisons = list.slice(1).map((to, i) => {
    const from = list[i];
    const title = label(from) + ' → ' + label(to);
    const slug = name.toLowerCase() + '/' + label(from) + '-to-' + label(to);
    return { from, to, name, title, slug };
  });
  return { name, comparisons: comparisons.reverse() };
});

const byName = items => new Map(items.map(item => [item.name, item]));
const names = (a, b) => new Set([...a.keys(), ...b.keys()]);
function format(value) {
  if (Array.isArray(value)) return '[' + value.map(format).join(', ') + ']';
  if (value && typeof value === 'object') {
    return Object.entries(value).filter(([key]) => key !== 'description')
      .map(([key, item]) => key + ' ' + format(item)).join(', ');
  }
  return value === undefined ? 'none' : String(value);
}

function changes(before, after) {
  const lines = [];
  function properties(a, b, prefix = '') {
    for (const key of new Set([...Object.keys(a), ...Object.keys(b)])) {
      if (['fields', 'description', 'notes', 'valueDescriptions'].includes(key)) continue;
      if (key === 'values' && (Array.isArray(a.values) || Array.isArray(b.values))) continue;
      const label = key === 'id' ? 'Packet ID' : key;
      const show = value => key === 'optional' ? (value ? 'optional' : 'required') : format(value);
      if (show(a[key]) !== show(b[key])) {
        lines.push(prefix + (key === 'optional' ? '' : label + ' ') + show(a[key]) + ' → ' + show(b[key]));
      }
    }
  }
  properties(before, after);
  for (const key of ['fields', 'values']) {
    const a = byName(Array.isArray(before[key]) ? before[key] : []);
    const b = byName(Array.isArray(after[key]) ? after[key] : []);
    const field = key === 'fields';
    for (const name of names(a, b)) {
      const old = a.get(name);
      const next = b.get(name);
      if (!old || !next) {
        const item = old ?? next;
        const { name: ignored, optional, ...type } = item;
        const detail = field ? format(type) + (optional ? ', optional' : ', required') : item.value;
        lines.push((old ? 'Removed ' : 'Added ') + (field ? 'field ' : 'value ') + name + ' (' + detail + ')');
      } else {
        properties(old, next, name + ' · ');
      }
    }
    if (field) {
      const common = (x, y) => [...x.keys()].filter(name => y.has(name)).join(', ');
      if (common(a, b) !== common(b, a)) lines.push('Field order ' + common(a, b) + ' → ' + common(b, a));
    }
  }
  return lines.map(display);
}

export function compare({ from, to }) {
  return categories.map(category => {
    const a = byName(from.index[category]);
    const b = byName(to.index[category]);
    const rows = [];
    for (const name of names(a, b)) {
      const status = !a.has(name) ? 'Added' : !b.has(name) ? 'Removed' : 'Changed';
      const lines = status === 'Changed' ? changes(
        read(join(from.dir, a.get(name).path)), read(join(to.dir, b.get(name).path))
      ) : [];
      if (status === 'Changed' && !lines.length) continue;
      const target = definitions.get(name);
      rows.push({ name: display(name), status, lines, slug: target?.category === category && target.slug });
    }
    return { category, rows };
  }).filter(group => group.rows.length);
}
