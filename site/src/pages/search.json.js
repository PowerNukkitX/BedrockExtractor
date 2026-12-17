import { display, entries, hex } from '../protocol';
import { groups } from '../changelog';

export function GET() {
  const results = entries.map(({ name, slug, id }) => [display(name), slug, id == null ? '' : hex(id)]);
  for (const group of groups) {
    for (const pair of group.comparisons) results.push([group.name + ' ' + pair.title, 'changelog/' + pair.slug, '']);
  }
  return Response.json(results);
}
