#!/usr/bin/env python3
"""Exercise assembly, mounted input and parking with a connected Survival player."""
import argparse
from connected_player_fixture import run_connected_player
from native_test_artifacts import retain_artifacts


@retain_artifacts
def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--xvfb', action='store_true')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--taxi-axles', action='store_true', help='Measure a tricycle turn around its main axle')
    mode.add_argument('--emergency', action='store_true', help='Park from the carried Controller as its Creative owner')
    mode.add_argument('--canopies', choices=['closed', 'open'], help='Carry and park a joined Long Canopy')
    mode.add_argument('--autonavigation', action='store_true', help='Follow marked vehicle waypoints in Taxi')
    args = parser.parse_args()
    properties = ['vandorlabs.vehiclePlayerChecks=true']
    if args.taxi_axles:
        properties.append('vandorlabs.vehicleTaxiAxles=true')
    if args.emergency:
        properties.append('vandorlabs.vehicleEmergencyPark=true')
    if args.autonavigation:
        properties.append('vandorlabs.vehicleAutonavigation=true')
    if args.canopies:
        properties.append('vandorlabs.vehicleCanopies=' + args.canopies)
    out = run_connected_player('vehicle', args.xvfb, properties)
    print('Native vehicle player round trip passed: ' + str(out), flush=True)


if __name__ == '__main__':
    main()
