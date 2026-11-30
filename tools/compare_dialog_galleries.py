#!/usr/bin/env python3
"""Pair real Forge and NeoForge captures and expose unmatched pages for review."""
import argparse
import csv
from collections import defaultdict
from html import escape
from pathlib import Path
import os
import re

from PIL import Image, ImageDraw, ImageOps

# Forge families whose native screen has a different name. Each side can have extra pages.
FAMILIES = {
    'Appliance': 'ChipAppliance', 'Apu': 'APU', 'Armor': 'ProgrammableArmor',
    'BinaryControl': 'MountedButton', 'Buffer': 'StorageStatus', 'Builder': 'SynthesisTower',
    'Canopy': 'LargeCanopy', 'Copifier': 'Duplifier', 'Copy': 'CopyController',
    'Coupler': 'Coupler', 'CredentialReader': 'TokenSlot', 'Cube': 'ProgrammableWall',
    'Trigger': 'ProgrammableTrigger', 'Door': 'SpaceDoor', 'Drive': 'MaxwellDrive', 'Gear': 'ModularGear',
    'Glass': 'ProgrammableGlass', 'Infuser': 'MatterInfuser', 'LegacyLanding': 'LandingGear',
    'Light': 'ProgrammableLight', 'NavigationTable': 'NavigationTable', 'Observer': 'Observer',
    'Plate': 'PressurePlate', 'Port': 'ResourcePort', 'Programmer': 'Programmer',
    'Propulsion': 'Propulsion', 'Rack': 'ModuleRack', 'Ramp': 'RampController',
    'Screen': 'AnimatedScreenSelector', 'Seat': 'ProgrammableChair', 'Segmented': 'SegmentedDoor',
    'Storage': 'ProgrammableWall-programmable_storage', 'Surface': 'ProgrammableSurface', 'Track': 'Track',
    'Trapdoor': 'ProgrammableTrapdoor', 'Turntable': 'Turntable', 'VehicleController': 'VehicleController',
    'Waypoint': 'Autopilot-waypoint', 'Wireless': 'WirelessRedstone', 'Transmitter': 'TransmitterItem',
}


def read(path):
    families = defaultdict(list)
    with (path / 'pages.tsv').open() as file:
        for family, label, filename in csv.reader(file, delimiter='\t'):
            if family == 'ERROR':
                raise ValueError(f'Incomplete capture {path}: {label}: {filename}')
            image = path / filename
            if not image.is_file():
                raise FileNotFoundError(image)
            families[family].append((label, image))
    return families


def key(label):
    # Older Forge manifests prefixed tab captions with widget IDs. Preserve numeric
    # state labels such as 0, 1-5 and 11-15, which are distinct activation pages.
    normalized = re.sub(r'[^a-z0-9]+', '-', label.lower()).strip('-')
    return re.sub(r'(?:^|(?<=-))\d+-(?=[a-z])', '', normalized)


def pair(source, native):
    pending = list(native)
    for i, (label, path) in enumerate(source):
        j = next((j for j, (other, _) in enumerate(pending) if key(other) == key(label)), None)
        if j is None and i == 0 and label == 'default' and pending:
            j = 0
        if j is None:
            yield label, path, None
        else:
            other, target = pending.pop(j)
            yield f'{label} / {other}', path, target
    for label, path in pending:
        yield label, None, path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ('forge', 'neo', 'output'):
        parser.add_argument(arg, type=Path)
    parser.add_argument('--forge-observer', type=Path, help='Forge observer-power focus screenshots')
    parser.add_argument('--forge-synthesis', type=Path, help='Forge synthesis-tower focus screenshots')
    parser.add_argument('--forge-maxwell', type=Path, help='Forge maxwell-drive focus screenshots')
    parser.add_argument('--cockpit', nargs=2, type=Path, metavar=('FORGE', 'NEO'),
                        help='Directories containing corresponding cockpit-editor-* captures')
    parser.add_argument('--advanced-chair', nargs=2, type=Path, metavar=('FORGE', 'NEO'),
                        help='Directories containing matching advanced-chair-*-editor screenshots')
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    source, native = read(args.forge), read(args.neo)
    grouped = []
    if args.forge_observer:
        source['GuiObserver'] = [
            ('Observer', args.forge_observer / 'observer-powered-dialog.png'),
            ('Redstone', args.forge_observer / 'observer-redstone-page.png'),
        ]
    if args.forge_synthesis:
        source['GuiSynthesisTower'] = [
            ('Production', args.forge_synthesis / 'synthesis-dialog-0.png'),
            ('Redstone', args.forge_synthesis / 'synthesis-dialog-redstone.png'),
        ]
    if args.forge_maxwell:
        source['GuiMaxwellDrive'] = [
            (name, args.forge_maxwell / ('shot_maxwell-' + name.lower() + '-dialog.png'))
            for name in ('Engine', 'Redstone')
        ]
    for family, directories, pattern in (
        ('Cockpit', args.cockpit, 'cockpit-editor-*.png'),
        ('Advanced Pilot Chair', args.advanced_chair, 'advanced-chair-*-editor.png'),
    ):
        if directories:
            left, right = ({p.stem: p for p in directory.glob(pattern)} for directory in directories)
            if not left or not right:
                parser.error(f'{family} requires editor screenshots from both clients')
            paired_pages = [(name, left.get(name), right.get(name)) for name in sorted(left.keys() | right.keys())]
            grouped.append((family, paired_pages))
    for family, forge in FAMILIES.items():
        targets = native.pop(('' if family == 'Transmitter' else 'Native') + family + 'Screen', [])
        grouped.append((forge, list(pair(source.pop('Gui' + forge, []), targets))))
    for name in list(native):
        family, separator, owner = name.partition('-')
        if not separator:
            continue
        if family == 'NativeCubeScreen' or owner == 'programmable_diagonal_glass':
            counterpart = 'GuiProgrammableWall-' + owner
        elif owner in ('programmable_half_input', 'programmable_diagonal_half_screen'):
            counterpart = 'GuiProgrammableInput-' + owner
        elif owner == 'programmable_half_console':
            counterpart = 'GuiProgrammableHalfConsole-' + owner
        elif owner == 'programmable_display_arm':
            counterpart = 'GuiAnimatedScreenSelector-' + owner
        elif owner == 'battery_block':
            counterpart = 'GuiResourcePort-' + owner
        else:
            continue
        grouped.append((owner, list(pair(source.pop(counterpart, []), native.pop(name)))))
    for name, rows in source.items():
        grouped.append((name, list(pair(rows, []))))
    for name, rows in native.items():
        grouped.append((name, list(pair([], rows))))
    all_pages = [entry for _, pages in grouped for entry in pages]
    paired = sum(left is not None and right is not None for _, left, right in all_pages)
    forge_only = sum(right is None for _, left, right in all_pages)
    neo_only = sum(left is None for _, left, right in all_pages)
    coverage = f'{paired} pairs, {forge_only} Forge-only captures, {neo_only} NeoForge-only captures'
    with (args.output / 'index.html').open('w') as page:
        page.write('<!doctype html><meta charset=utf-8><title>Vandor Labs dialog comparison</title>'
                   '<style>body{background:#172027;color:#eee;font:16px system-ui;max-width:1500px;margin:auto}'
                   'article{display:grid;grid-template-columns:1fr 1fr;gap:8px}img{width:100%;image-rendering:pixelated}'
                   'a{color:#afe0ee}summary{cursor:pointer;padding:.4em}figure{margin:0}</style>'
                   '<h1>Dialog comparison</h1><p>Forge 1.12.2 on the left · NeoForge 1.21.1 on the right. '
                   'Select an image for its original resolution. Empty entries identify unmatched captures.</p>')
        page.write(f'<p>{coverage}.</p>')
        sheet_rows = []
        for family, pages in grouped:
            if not pages:
                continue
            page.write(f'<details><summary>{escape(family)} ({len(pages)})</summary>')
            for i, (label, left, right) in enumerate(pages):
                page.write(f'<h3>{escape(label)}</h3><article>')
                for path in (left, right):
                    if path:
                        url = escape(os.path.relpath(path, args.output))
                        page.write(f'<a href="{url}"><img loading="lazy" src="{url}"></a>')
                    else:
                        page.write('<div>Unmatched</div>')
                page.write('</article>')
                if left and right:
                    sheet_rows.append((family + ' · ' + label, left, right))
            page.write('</details>')
        for n in range(0,len(sheet_rows),6):
            chunk=sheet_rows[n:n+6]
            sheet=Image.new('RGB',(680,len(chunk)*212),'#182027')
            draw=ImageDraw.Draw(sheet)
            for r,(label,left,right) in enumerate(chunk):
                draw.text((5,r*212+2),label,fill='white')
                for col,path in enumerate((left,right)):
                    with Image.open(path) as im:
                        thumb=ImageOps.contain(im.convert('RGB'),(337,190))
                        sheet.paste(thumb,(col*340,r*212+19))
            sheet.save(args.output/f'paired-{n//6+1:02}.jpg',quality=89)
    print(f'{coverage}; {args.output / "index.html"}')


if __name__ == '__main__':
    main()
