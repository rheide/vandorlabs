#!/usr/bin/env python3
"""Drive a connected articulated vehicle, then verify its joint pose after restart."""
import argparse

from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    args = parser.parse_args()
    drive = run_connected_player('vehicle-articulation', args.xvfb, ['vandorlabs.vehicleArticulationChecks=drive'])
    cold = run_connected_player('vehicle-articulation', args.xvfb, ['vandorlabs.vehicleArticulationChecks=cold'],
                                saved_world=drive / 'server' / 'world')
    print(f'Native articulated vehicle passed connected driving and cold restart: {drive}, {cold}', flush=True)


if __name__ == '__main__':
    main()
