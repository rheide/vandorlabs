#!/usr/bin/env python3
"""Exercise a joined Arm built through an open Large Door with a connected player."""
import argparse
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    out = run_connected_player('vertical-door-arm', args.xvfb, ['vandorlabs.verticalDoorArmChecks=true'])
    print(f'Native vertical Large Door and Arm clearance passed: {out}', flush=True)


if __name__ == '__main__':
    main()
