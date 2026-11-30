#!/usr/bin/env python3
"""Exercise default Turntable placement bindings, menus, and actual client restore."""
import argparse
import os

from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--xvfb', action='store_true')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--vanilla-glass', action='store_true', help='turn and restore all three vanilla glass material families')
    mode.add_argument('--item-riders', action='store_true', help='move a dropped item and reopen its saved entity chunk')
    mode.add_argument('--captured-use', action='store_true', help='use a rotating barrel and edit a captured sign')
    options = parser.parse_args()
    if options.xvfb and os.name == 'nt':
        parser.error('--xvfb requires Linux')
    if options.item_riders:
        base = ('vandorlabs.turntablePlayerChecks=true',)
        warm = run_connected_player('turntable', options.xvfb, (*base, 'vandorlabs.turntableItemRiders=turn'))
        cold = run_connected_player('turntable', options.xvfb, (*base, 'vandorlabs.turntableItemRiders=reopen'),
                                   saved_world=warm / 'server/world')
        print(f'Native Turntable item riders passed: {warm}, reopened {cold}', flush=True)
        return
    properties = ['vandorlabs.turntablePlayerChecks=true']
    if options.vanilla_glass:
        properties.append('vandorlabs.turntableVanillaGlass=true')
    if options.captured_use:
        properties.append('vandorlabs.turntableCapturedUse=true')
    out = run_connected_player('turntable', options.xvfb, properties)
    print('Native Turntable player PASS: ' + str(out), flush=True)


if __name__ == '__main__':
    main()
