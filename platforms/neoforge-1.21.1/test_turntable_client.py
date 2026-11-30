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
    parser.add_argument('--item-riders', action='store_true', help='move a dropped item and reopen its saved entity chunk')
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
    out = run_connected_player('turntable', options.xvfb, ('vandorlabs.turntablePlayerChecks=true',))
    print('Native Turntable player PASS: ' + str(out), flush=True)


if __name__ == '__main__':
    main()
