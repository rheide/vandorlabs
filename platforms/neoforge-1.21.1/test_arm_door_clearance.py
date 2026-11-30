#!/usr/bin/env python3
"""Exercise a joined Arm built through an open Large Door with a connected player."""
import argparse
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--wide-surface', action='store_true', help='carry a complete 3x3 programmable Surface')
    mode.add_argument('--seated', action='store_true', help='place a hatch across a retracted Extender and reopen the saved world')
    args = parser.parse_args()
    if args.seated:
        prepared = run_connected_player('seated-door-arm', args.xvfb, ['vandorlabs.seatedDoorArm=prepare'])
        reopened = run_connected_player('seated-door-arm', args.xvfb, ['vandorlabs.seatedDoorArm=reopen'],
                                       saved_world=prepared / 'server/world')
        print(f'Native seated Large Door and 3x3 Surface passed: setup {prepared}, reopened {reopened}', flush=True)
        return
    properties = ['vandorlabs.verticalDoorArmChecks=true']
    if args.wide_surface:
        properties.append('vandorlabs.verticalDoorArmWideSurface=true')
    out = run_connected_player('vertical-door-arm', args.xvfb, properties)
    print(f'Native vertical Large Door and Arm clearance passed: {out}', flush=True)


if __name__ == '__main__':
    main()
