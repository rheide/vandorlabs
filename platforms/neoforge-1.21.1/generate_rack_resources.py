"""Native Rack uses the authored shared shell/module assets and padded item models."""
import json
import shutil


def generate(root, out):
    assets = out / 'assets/vandorlabs'
    def write(path, value):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(value, indent=2) + '\n')
    source = root / 'src/main/resources/assets/vandorlabs'
    for path in (source / 'models/block/module_rack').glob('*.json'):
        write(assets / 'models/block/module_rack' / path.name, json.loads(path.read_text().replace('minecraft:blocks/emerald_block','minecraft:block/emerald_block')))
    for name in ('module_rack', 'blank_module', 'autopilot_module', 'speed_autopilot_module', 'battery_module', 'navigation_data_module'):
        write(assets / f'models/item/{name}.json', json.loads((source / f'models/item/{name}.json').read_text()))
    write(assets / 'models/block/module_rack/navigation_data_module.json', json.loads((source / 'models/block/module_rack/navigation_data_module.json').read_text()))
    # Navigation Chip artwork is owned unconditionally by credential resources.
    write(assets / 'blockstates/module_rack.json', {'variants': {f'facing={face}': {'model': 'vandorlabs:block/module_rack/shell'} for face in ('down', 'up', 'north', 'south', 'west', 'east')}})
    for recipe_id in ('module_rack', 'blank_module', 'autopilot', 'speed_autopilot_module', 'battery_module'):
        recipe = json.loads((source / f'recipes/{recipe_id}.json').read_text())
        recipe['result']['id'] = recipe['result'].pop('item')
        recipe['neoforge:conditions'] = [{'type': 'neoforge:item_exists', 'item': recipe['result']['id']}]
        write(out / f'data/vandorlabs/recipe/{recipe_id}.json', recipe)
    write(assets / 'models/block/waypoint.json', json.loads((source / 'models/block/waypoint.json').read_text()))
    write(assets / 'models/item/waypoint.json', {'parent': 'vandorlabs:block/waypoint'})
    write(assets / 'blockstates/waypoint.json', {'variants': {'': {'model': 'vandorlabs:block/waypoint'}}})
    waypoint = json.loads((source / 'recipes/waypoint.json').read_text())
    waypoint['result']['id'] = waypoint['result'].pop('item')
    write(out / 'data/vandorlabs/recipe/waypoint.json', waypoint)
    write(out / 'data/vandorlabs/loot_table/blocks/waypoint.json', {
        'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'vandorlabs:waypoint'}],
                                             'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    waypoint_art = assets / 'textures/block/waypoint.png'
    waypoint_art.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(root / 'texture-packs/additional/assets/vandorlabs/textures/block/waypoint.png', waypoint_art)
    textures = root / 'texture-packs/additional/assets/vandorlabs/textures/blocks/module_rack'
    atlas = []
    for path in textures.glob('*.png'):
        target = assets / 'textures/blocks/module_rack' / path.name
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(path, target)
        atlas.append({'type': 'minecraft:single', 'resource': f'vandorlabs:blocks/module_rack/{path.stem}'})
    return atlas
