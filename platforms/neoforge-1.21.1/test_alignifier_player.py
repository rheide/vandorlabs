#!/usr/bin/env python3
"""Adjust seats and mounted controls with the native Alignifier as a connected player."""
import argparse
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    output = run_connected_player('alignifier', args.xvfb, ['vandorlabs.alignifierPlayer=true'])
    print('Native connected Alignifier passed: ' + str(output), flush=True)


if __name__ == '__main__':
    main()
