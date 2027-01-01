"""Check the standalone catalogue. Set OIKOS_SOURCE to compare with the pinned tree."""
import json
import os
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'src/main/resources'
ART = RES / 'assets/oikos'
IDS = {p.stem for p in (ART / 'blockstates').glob('*.json')}
REFERENCE = os.environ.get('OIKOS_SOURCE')


def load(path):
    return json.loads(path.read_bytes())


def files(root):
    return {path.relative_to(root) for path in root.rglob('*') if path.is_file()}


def models(node):
    if isinstance(node, dict):
        for key, value in node.items():
            if key in ('model', 'parent') and isinstance(value, str) and value.startswith('oikos:'):
                yield value.removeprefix('oikos:')
            yield from models(value)
    elif isinstance(node, list):
        for value in node:
            yield from models(value)


class Catalogue(unittest.TestCase):
    def test_block_and_item_models(self):
        self.assertEqual(386, len(IDS))
        self.assertEqual(IDS, {p.stem for p in (ART / 'models/item').glob('*.json')})
        for folder in ('blockstates', 'models'):
            for path in (ART / folder).rglob('*.json'):
                record = load(path)
                for element in record.get('elements', []):
                    for side, face in element['faces'].items():
                        normal = {'north': 2, 'south': 2, 'east': 0, 'west': 0, 'up': 1, 'down': 1}[side]
                        projection = [point[axis] for point in (element['from'], element['to'])
                                      for axis in range(3) if axis != normal]
                        uv = face.get('uv', projection)
                        self.assertEqual(4, len(uv), (path, side))
                        self.assertTrue(all(0 <= n <= 16 for n in uv), (path, side, uv))
                for parent in models(record):
                    self.assertTrue((ART / 'models' / (parent + '.json')).is_file(), (path.name, parent))
                for texture in record.get('textures', {}).values():
                    if isinstance(texture, str) and texture.startswith('oikos:'):
                        png = texture.removeprefix('oikos:') + '.png'
                        self.assertTrue((ART / 'textures' / png).is_file(), (path.name, png))
        for path in (ART / 'lang').glob('*.json'):
            self.assertFalse({'block.oikos.' + name for name in IDS} - load(path).keys(), path.name)

    def test_data_paths_and_ids(self):
        data = RES / 'data'
        drops = data / 'oikos/loot_table/blocks'
        self.assertEqual(IDS, {p.stem for p in drops.glob('*.json')})
        for pattern in ('*/tags/blocks', '*/tags/items', '*/loot_tables'):
            self.assertFalse(list(data.glob(pattern)))
        tagged = set()
        for path in data.glob('*/tags/*/**/*.json'):
            for value in load(path)['values']:
                if value.startswith('oikos:'):
                    tagged.add(value.removeprefix('oikos:'))
        self.assertEqual(IDS, tagged)
        for path in drops.glob('*.json'):
            table = load(path)
            self.assertEqual('minecraft:block', table['type'])
            entries = [entry for pool in table['pools'] for entry in pool['entries']]
            self.assertIn('oikos:' + path.stem, [entry.get('name') for entry in entries], path)

    def test_generated_item_definitions(self):
        build = Path(os.environ.get('OIKOS_BUILD_DIR', ROOT / 'build'))
        definitions = build / 'resources/main/assets/oikos/items'
        self.assertTrue(definitions.is_dir(), 'Run the Gradle processResources task first')
        self.assertEqual(IDS, {p.stem for p in definitions.glob('*.json')})
        for path in definitions.glob('*.json'):
            self.assertEqual({'type': 'minecraft:model', 'model': 'oikos:item/' + path.stem},
                             load(path)['model'], path)

    def assert_tiled_silhouette(self, original, actual):
        """Reconstruct the source cuboids from each chain of vertical texture spans."""
        source = original.pop('elements')
        spans = iter(actual.pop('elements'))
        self.assertEqual(original, actual)
        for element in source:
            x, bottom, z = element['from']
            right, top, back = element['to']
            if 0 <= bottom and top <= 16:
                self.assertEqual(element, next(spans))
                continue
            y = bottom
            while y < top:
                part = next(spans)
                end = min(top, (y // 16 + 1) * 16)
                self.assertEqual([x, y, z], part['from'])
                self.assertEqual([right, end, back], part['to'])
                faces = dict(element['faces'])
                if bottom != y:
                    faces.pop('down', None)
                if end != top:
                    faces.pop('up', None)
                self.assertEqual(set(faces), set(part['faces']))
                for side, face in part['faces'].items():
                    base = dict(face)
                    if side not in ('up', 'down'):
                        # Vanilla's U direction, and the same V phase modulo one tile.
                        u0, v0, u1, v1 = base.pop('uv')
                        lo, hi = (x, right) if side in ('north', 'south') else (z, back)
                        if side in ('north', 'east'):
                            lo, hi = 16-hi, 16-lo
                        self.assertEqual((lo, hi), (u0, u1))
                        self.assertEqual(end-y, v1-v0)
                        self.assertEqual(0, (v0+end) % 16)
                    self.assertEqual(faces[side], base)
                self.assertEqual({**element, 'from': [x, y, z], 'to': [right, end, back],
                                  'faces': part['faces']}, part)
                y = end
        self.assertEqual([], list(spans))

    @unittest.skipUnless(REFERENCE, 'Set OIKOS_SOURCE to the pinned 1.20.1 checkout')
    def test_original_art_meshes_models_and_tags(self):
        source = Path(REFERENCE) / 'src/main/resources'
        original = source / 'assets/oikos'
        self.assertEqual(files(original), files(ART))
        for name in files(original):
            if name.as_posix() == 'lithotheca.json':
                # This manifest names the build and target alongside its catalogue.
                properties = dict(line.split('=', 1) for line in (ROOT / 'gradle.properties').read_text().splitlines()
                                  if '=' in line and not line.startswith('#'))
                expected = load(original / name)
                expected.update(modVersion=properties['mod_version'], minecraftVersion=properties['minecraft_version'])
                self.assertEqual(expected, load(ART / name))
            elif name.parent == Path('models/block') and (
                    name.stem.endswith(('_modern_sofa', '_gothic_sofa'))
                    or '_polished_stairs_shallow_bottom' in name.stem):
                self.assert_tiled_silhouette(load(original / name), load(ART / name))
            else:
                self.assertEqual((original / name).read_bytes(), (ART / name).read_bytes(), str(name))
        for path in source.glob('data/*/tags/*/**/*.json'):
            dest = path.relative_to(source).as_posix().replace('/tags/blocks/', '/tags/block/')
            dest = dest.replace('/tags/items/', '/tags/item/')
            self.assertEqual(load(path), load(RES / dest), dest)


if __name__ == '__main__':
    unittest.main()
