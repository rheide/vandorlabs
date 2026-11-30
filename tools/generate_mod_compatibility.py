#!/usr/bin/env python3
"""Update the NeoForge rows in the shared mod compatibility chart."""
import argparse
from html import escape
from pathlib import Path
import sys


CHART = Path(__file__).resolve().parents[1] / 'docs' / 'mod-compatibility.html'
BEGIN = '<!-- NeoForge compatibility rows: begin -->'
END = '<!-- NeoForge compatibility rows: end -->'

# Vehicle, Turntable, doors/hatches, dedicated copy, Tower chip, full-cube restriction,
# transfer, onboard operation. Blank means the feature does not apply to the listed blocks.
ROWS = (
    ('Carpenter’s Blocks Revived', 'The Tower learns pristine Carpenter’s Block and Hatch items. '
     'Configured designs remain native world blocks.', 'no no no no yes no na no'),
    ('Chisel Reborn', 'Static stone, concrete, planks, wool, metal, glass and other stock finishes. '
     'The finish travels with the block.', 'yes yes na no yes no na no'),
    ('FramedBlocks 10.6.3', 'The Tower learns pristine Framed Cube, Slab, Stairs, Panel, Slope, '
     'Trapdoor and Iron Trapdoor items. Configured blocks remain native world blocks.', 'no no no no yes no na no'),
    ('Immersive Engineering', 'Dry tile-free treated wood, concrete, hempcrete, sheet metal, '
     'steel and aluminium scaffolding, fences, and steel and treated trapdoors.', 'yes yes yes no yes no na no'),
    ('Industrial Renewal Neoforged 0.23.0B02', 'Tile-free catwalks, stairs, columns, handrails, '
     'braces, Catwalk Gate and Hatch. Turns preserve rail sides and gate and hatch positions.', 'yes yes yes no yes no no no'),
    ('Macaw’s Doors 1.1.5', 'Standard hinged two-block doors. Keep both matching halves and a sturdy floor. '
     'Japanese, Stable and Garage Doors require separate adapters.', 'yes yes yes no no no na no'),
    ('Macaw’s Trapdoors 1.1.5', 'Dry, tile-free trapdoors. Turns preserve the open state and mounting half.',
     'yes yes yes no yes no na no'),
    ('Material Decorations 2.0.9', 'Dry tile-free doors, trapdoors, stairs, slabs, walls, fences and fence gates. '
     'Tower chips cover single-block items. Moving doors need both halves and a sturdy floor.', 'yes yes yes no yes no na no'),
    ('Mekanism and Mekanism Additions', 'Stock storage blocks, ores, Steel Casing, Salt, coloured plastics and plastic fences. '
     'Vehicles also carry supported standalone Energy Cubes and Fluid Tanks, using configured resource faces.',
     'yes yes na no yes no yes yes'),
    ('Mekanism Generators', 'The Tower learns pristine Reactor Glass. Glass with block-entity data stays in the world.',
     'no no na no yes no na no'),
    ('Pipez 1.21.1-1.2.31', 'One dry, unupgraded Fluid Pipe between two onboard fluid endpoints. '
     'Set the extracting face with the Pipez wrench. Parking preserves extracting and disconnected sides.',
     'yes no na no no no yes yes'),
    ('RFTools Power', 'Standalone, unlinked Dimensional Cells travel on vehicles and transfer power using their configured sides.',
     'yes no na no no no yes yes'),
    ('SCP Foundation Requisites', 'Tile-free stairs, slabs, selected coloured floors, wall panels and signs.',
     'yes yes no no yes no na no'),
    ('SecurityCraft', 'Ordinary Crystal Quartz building blocks and variants. Reinforced blocks with ownership stay in the world.',
     'yes yes na no yes no na no'),
    ('Yuushya Townscape 2.3.0', 'Dry standalone blocks, selected furniture and decorations, and native hinged doors. '
     'Keep both door halves and a sturdy floor. Tower chips learn pristine eligible single-block items.',
     'yes yes yes no yes no na no'),
)

CELL = {
    'yes': '<td class="yes"><span aria-hidden="true">✓</span><span class="sr">Supported</span></td>',
    'no': '<td class="no"><span aria-hidden="true">×</span><span class="sr">No</span></td>',
    'na': '<td><span class="sr">Not applicable</span></td>',
}


def chart_rows():
    rows = []
    for name, summary, features in ROWS:
        cells = features.split()
        if len(cells) != 8:
            raise ValueError(f'{name} must provide all eight compatibility cells')
        rows.append('\n'.join([
            f'<tr><th scope="row">{escape(name)}<span class="families">{escape(summary)}</span></th>',
            '<td class="platform-name">NeoForge 1.21.1</td>',
            *(CELL[cell] for cell in cells),
            '</tr>',
        ]))
    return '\n'.join(rows)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='Check that the chart includes the generated rows')
    args = parser.parse_args()
    current = CHART.read_text(encoding='utf-8')
    before, tail = current.split(BEGIN, 1)
    _, after = tail.split(END, 1)
    updated = f'{before}{BEGIN}\n{chart_rows()}\n{END}{after}'
    if args.check:
        if current != updated:
            sys.exit('Run tools/generate_mod_compatibility.py to update the shared chart.')
    elif current != updated:
        with CHART.open('w', encoding='utf-8', newline='\n') as output:
            output.write(updated)


if __name__ == '__main__':
    main()
